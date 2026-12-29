package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdminLoginRequest;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.service.AdminAuthService;
import com.thirtylab.common.Result;
import com.thirtylab.config.AdminProperties;
import com.thirtylab.config.AuthProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

@RestController
@RequestMapping("/api/admin/auth")
@RequiredArgsConstructor
@Tag(name = "Admin Auth", description = "後台：管理員登入")
public class AdminAuthController {

    /** cookie 只在後台 API 底下送出；登出時清 cookie 也要用同一個 path，瀏覽器才刪得掉 */
    static final String COOKIE_PATH = "/api/admin";

    private final AdminAuthService adminAuthService;
    private final AdminProperties adminProperties;
    private final AuthProperties authProperties;

    @PostMapping("/login")
    @Audited(action = AuditAction.ADMIN_LOGIN, actor = "#req.username")
    @Operation(summary = "管理員登入（同一個管理員會踢掉之前的登入）")
    public ResponseEntity<Result<AdminResponse>> login(@Valid @RequestBody AdminLoginRequest req) {
        AdminAuthService.LoginResult result = adminAuthService.login(req);
        return withCookie(result.token(), adminProperties.tokenTtl()).body(Result.ok(result.admin()));
    }

    @GetMapping("/me")
    @Operation(summary = "目前登入的管理員")
    public Result<AdminResponse> me(@AuthenticationPrincipal String adminId) {
        return Result.ok(adminAuthService.me(adminId));
    }

    @PostMapping("/logout")
    @Operation(summary = "管理員登出（沒登入也回成功）")
    public ResponseEntity<Result<Void>> logout(@AuthenticationPrincipal String adminId) {
        if (adminId != null) {
            adminAuthService.logout(adminId);
        }
        return withCookie("", Duration.ZERO).body(Result.ok());
    }

    private ResponseEntity.BodyBuilder withCookie(String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(adminProperties.cookieName(), value)
                .httpOnly(true)
                .secure(authProperties.cookieSecure())
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
