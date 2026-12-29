package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.Locale;

public record AdminLoginRequest(
        @Schema(description = "管理員帳號（不分大小寫）", example = "admin")
        @NotBlank
        String username,

        @Schema(description = "密碼", example = "change-me-please")
        @NotEmpty
        String password
) {
    public AdminLoginRequest {
        if (username != null) {
            username = username.strip().toLowerCase(Locale.ROOT);
        }
    }
}
