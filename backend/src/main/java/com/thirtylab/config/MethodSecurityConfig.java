package com.thirtylab.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/**
 * 打開 @PreAuthorize，並設定角色的上下級：SUPER_ADMIN > OPERATOR > VIEWER。
 * 有了 RoleHierarchy，@PreAuthorize("hasRole('OPERATOR')") 也會放行 SUPER_ADMIN，不用每次把高階角色都列出來。
 */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

    // static：讓 Spring Security 在建立方法攔截器之前就拿得到，不用先初始化這個設定類別
    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.withDefaultRolePrefix()
                .role("SUPER_ADMIN").implies("OPERATOR")
                .role("OPERATOR").implies("VIEWER")
                .build();
    }
}
