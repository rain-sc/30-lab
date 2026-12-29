package com.thirtylab.admin.dto;

import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AdminRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdminResponse(
        @Schema(requiredMode = REQUIRED, example = "6acf47cac63fcceb21f21085")
        String id,

        @Schema(description = "帳號（小寫）", requiredMode = REQUIRED, example = "admin")
        String username,

        @Schema(description = "顯示名稱", requiredMode = REQUIRED, example = "Admin")
        String displayName,

        @Schema(description = "角色", requiredMode = REQUIRED)
        AdminRole role,

        @Schema(description = "是否啟用；停用的帳號不能登入", requiredMode = REQUIRED)
        boolean enabled,

        @Schema(description = "最近一次登入時間（UTC）；login 回傳的是這次登入的時間；從沒登入過是 null", requiredMode = NOT_REQUIRED, nullable = true)
        Instant lastLoginAt,

        @Schema(description = "建立時間（UTC）", requiredMode = REQUIRED)
        Instant createdAt) {

    public static AdminResponse from(Admin admin) {
        return new AdminResponse(admin.getId(), admin.getUsername(), admin.getDisplayName(),
                admin.getRole(), admin.isEnabled(), admin.getLastLoginAt(), admin.getCreatedAt());
    }
}
