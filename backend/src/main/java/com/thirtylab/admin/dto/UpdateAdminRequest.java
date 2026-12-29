package com.thirtylab.admin.dto;

import com.thirtylab.admin.model.AdminRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PATCH：只改有帶的欄位（null = 不改）。
 * 改角色、停用、重設密碼都會讓對方立刻登出（Redis session 刪掉，下次請求 40100）。
 */
public record UpdateAdminRequest(
        @Schema(description = "顯示名稱，去掉頭尾空白後 1–20 個字", example = "營運小王")
        @Size(min = 1, max = 20)
        String displayName,

        @Schema(description = "角色；不能改自己的")
        AdminRole role,

        @Schema(description = "是否啟用；不能停用自己")
        Boolean enabled,

        @Schema(description = "重設密碼，12–64 個字元；不能用這裡改自己的", example = "a-new-password-456")
        @Size(min = 12, max = 64)
        String password
) {
    public UpdateAdminRequest {
        if (displayName != null) {
            displayName = displayName.strip();
        }
    }

    /** 審計日誌的內容：要求修改的欄位；密碼只記「有重設」 */
    public Map<String, Object> auditDetail() {
        Map<String, Object> detail = new LinkedHashMap<>();
        if (displayName != null) detail.put("displayName", displayName);
        if (role != null) detail.put("role", role.name());
        if (enabled != null) detail.put("enabled", enabled);
        if (password != null) detail.put("passwordReset", true);
        return detail;
    }
}
