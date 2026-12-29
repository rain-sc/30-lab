package com.thirtylab.admin.dto;

import com.thirtylab.admin.model.AdminRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public record CreateAdminRequest(
        @Schema(description = "帳號，4–20 個英數字或底線，不分大小寫（存成小寫）", example = "ops_01")
        @NotNull @Pattern(regexp = "^[A-Za-z0-9_]{4,20}$")
        String username,

        @Schema(description = "顯示名稱，去掉頭尾空白後 1–20 個字", example = "營運小王")
        @NotNull @Size(min = 1, max = 20)
        String displayName,

        @Schema(description = "密碼，12–64 個字元", example = "a-long-password-123")
        @NotNull @Size(min = 12, max = 64)
        String password,

        @Schema(description = "角色")
        @NotNull
        AdminRole role
) {
    public CreateAdminRequest {
        if (username != null) {
            username = username.strip().toLowerCase(Locale.ROOT);
        }
        if (displayName != null) {
            displayName = displayName.strip();
        }
    }

    /** 審計日誌的內容（不含密碼） */
    public Map<String, Object> auditDetail() {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("username", username);
        detail.put("displayName", displayName);
        detail.put("role", role == null ? null : role.name());
        return detail;
    }
}
