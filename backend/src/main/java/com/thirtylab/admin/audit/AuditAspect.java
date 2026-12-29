package com.thirtylab.admin.audit;

import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.model.AuditLog;
import com.thirtylab.admin.service.AuditLogService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * 攔截有 {@link Audited} 的方法，呼叫完寫一筆 audit_logs。
 *
 * <p>類比 NestJS：像一個 Interceptor，在 handler 前後各做一點事；差別是靠註解決定「攔誰」，不用在每個 Controller 掛。
 *
 * <p>{@code @Order(0)}：比 Spring Security 的 @PreAuthorize（order 500）更外層，所以「角色不夠被擋下」也會被記成失敗（40300）。
 */
@Slf4j
@Aspect
@Component
@Order(0)
@RequiredArgsConstructor
public class AuditAspect {

    private static final int MAX_USER_AGENT = 200;

    private final AuditLogService auditLogService;
    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNames = new DefaultParameterNameDiscoverer();

    @Around("@annotation(audited)")
    public Object around(ProceedingJoinPoint pjp, Audited audited) throws Throwable {
        Object result;
        try {
            result = pjp.proceed();
        } catch (Throwable ex) {
            record(pjp, audited, null, ex);
            throw ex;
        }
        record(pjp, audited, result, null);
        return result;
    }

    /** 審計寫入失敗不能讓原本的操作失敗（操作已經做完了），只記錯誤日誌 */
    private void record(ProceedingJoinPoint pjp, Audited audited, Object result, Throwable ex) {
        try {
            Object data = unwrap(result);
            EvaluationContext ctx = new MethodBasedEvaluationContext(
                    null, ((MethodSignature) pjp.getSignature()).getMethod(), pjp.getArgs(), parameterNames);
            ctx.setVariable("data", data);

            AuditLog entry = new AuditLog();
            entry.setAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
            entry.setAction(audited.action());
            entry.setSuccess(ex == null);
            entry.setErrorCode(ex == null ? null : errorCodeOf(ex));
            // 一般操作：操作者是目前登入的管理員。
            // 有寫 actor 的（登入）：不能看 SecurityContext——瀏覽器可能還帶著另一個管理員的 cookie；
            // 成功時用回應裡的管理員，失敗時沒有 id（只記輸入的帳號）
            String actorId;
            if (audited.actor().isEmpty()) {
                actorId = currentAdminId();
            } else {
                actorId = data instanceof AdminResponse admin ? admin.id() : null;
            }
            entry.setActorId(actorId);
            entry.setActorUsername(evaluate(audited.actor(), ctx, String.class));
            entry.setTargetId(evaluate(audited.target(), ctx, String.class));
            @SuppressWarnings("unchecked")
            Map<String, Object> detail = evaluate(audited.detail(), ctx, Map.class);
            entry.setDetail(detail);
            fillRequestInfo(entry);

            auditLogService.append(entry);
        } catch (RuntimeException e) {
            log.error("寫審計日誌失敗：{}", audited.action(), e);
        }
    }

    private <T> T evaluate(String expression, EvaluationContext ctx, Class<T> type) {
        if (expression.isEmpty()) {
            return null;
        }
        return parser.parseExpression(expression).getValue(ctx, type);
    }

    /** Controller 回傳 ResponseEntity&lt;Result&lt;T&gt;&gt; 或 Result&lt;T&gt;，取出 T */
    private static Object unwrap(Object result) {
        Object body = result instanceof ResponseEntity<?> entity ? entity.getBody() : result;
        return body instanceof Result<?> r ? r.data() : body;
    }

    private static int errorCodeOf(Throwable ex) {
        if (ex instanceof BusinessException be) {
            return be.getErrorCode().getCode();
        }
        if (ex instanceof AccessDeniedException) {
            return ErrorCode.FORBIDDEN.getCode();
        }
        return ErrorCode.INTERNAL_ERROR.getCode();
    }

    private static String currentAdminId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof String id ? id : null;
    }

    private static void fillRequestInfo(AuditLog entry) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return;
        }
        HttpServletRequest request = attrs.getRequest();
        // 上線時在 Render 的 proxy 後面：cloud profile 開了 server.forward-headers-strategy，這裡拿到的是使用者的 IP
        entry.setIp(request.getRemoteAddr());
        String ua = request.getHeader("User-Agent");
        entry.setUserAgent(ua == null || ua.length() <= MAX_USER_AGENT ? ua : ua.substring(0, MAX_USER_AGENT));
    }
}
