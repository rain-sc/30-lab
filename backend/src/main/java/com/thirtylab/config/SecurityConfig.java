package com.thirtylab.config;

import com.thirtylab.account.security.JwtCookieFilter;
import com.thirtylab.account.service.JwtService;
import com.thirtylab.account.service.SessionService;
import com.thirtylab.admin.security.AdminJwtCookieFilter;
import com.thirtylab.admin.service.AdminTokenService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 兩條 filter chain，Spring Security 依 @Order 由小到大找第一條 securityMatcher 符合的來用：
 * 1. 後台 /api/admin/**：只認 tl_admin_token
 * 2. 其他所有請求（玩家）：只認 tl_token
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain adminSecurityFilterChain(
            HttpSecurity http,
            AdminTokenService adminTokenService,
            AdminProperties adminProperties,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
        http
                .securityMatcher("/api/admin/**")
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/admin/auth/login", "/api/admin/auth/logout").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(
                        new AdminJwtCookieFilter(adminTokenService, adminProperties.cookieName()),
                        UsernamePasswordAuthenticationFilter.class);
        return common(http, resolver).build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtService jwtService,
            SessionService sessionService,
            AuthProperties authProperties,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/logout").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/actuator/health", "/error", "/ws").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/draws/**", "/api/jackpot", "/api/leaderboard/**", "/api/game/rules",
                                "/api/system/status", "/api/announcements").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(
                        new JwtCookieFilter(jwtService, sessionService, authProperties.cookieName()),
                        UsernamePasswordAuthenticationFilter.class);
        return common(http, resolver).build();
    }

    /** 兩條 chain 共用：無狀態、不用 CSRF（cookie 是 SameSite=Lax）、錯誤轉成統一的 { code, msg, data } */
    private static HttpSecurity common(HttpSecurity http, HandlerExceptionResolver resolver) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .anonymous(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                resolver.resolveException(req, res, null, new BusinessException(authErrorOf(req))))
                        .accessDeniedHandler((req, res, ex) ->
                                resolver.resolveException(req, res, null, new BusinessException(ErrorCode.FORBIDDEN))));
    }

    private static ErrorCode authErrorOf(HttpServletRequest request) {
        return request.getAttribute(JwtCookieFilter.AUTH_ERROR_ATTR) instanceof ErrorCode code ? code : ErrorCode.UNAUTHORIZED;
    }
}
