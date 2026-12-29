package com.thirtylab.admin.security;

import com.thirtylab.account.security.JwtCookieFilter;
import com.thirtylab.admin.model.AdminRole;
import com.thirtylab.admin.service.AdminTokenService;
import com.thirtylab.common.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.util.List;

/**
 * 只掛在後台的 filter chain（/api/admin/**）。不要加 @Component，否則會被註冊成全域 filter。
 * 認證成功後 principal 是 adminId，authority 是 ROLE_{role}（給 A3 的 @PreAuthorize 用）。
 */
@RequiredArgsConstructor
public class AdminJwtCookieFilter extends OncePerRequestFilter {

    private final AdminTokenService tokenService;
    private final String cookieName;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Cookie cookie = WebUtils.getCookie(request, cookieName);
        if (cookie != null) {
            authenticate(request, cookie.getValue());
        }
        chain.doFilter(request, response);
    }

    private void authenticate(HttpServletRequest request, String token) {
        Claims claims;
        AdminRole role;
        try {
            claims = tokenService.parse(token);
            if (!AdminTokenService.TYPE_ADMIN.equals(claims.get(AdminTokenService.TYPE_CLAIM, String.class))) {
                return;
            }
            role = AdminRole.valueOf(claims.get(AdminTokenService.ROLE_CLAIM, String.class));
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            return;
        }

        String adminId = claims.getSubject();
        String current = tokenService.currentSession(adminId);
        if (current == null) {
            return;
        }
        if (!current.equals(claims.getId())) {
            request.setAttribute(JwtCookieFilter.AUTH_ERROR_ATTR, ErrorCode.SESSION_REPLACED);
            return;
        }

        var auth = new UsernamePasswordAuthenticationToken(
                adminId, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name())));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
