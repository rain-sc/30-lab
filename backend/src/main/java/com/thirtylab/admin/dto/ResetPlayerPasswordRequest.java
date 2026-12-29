package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record ResetPlayerPasswordRequest(
        @Schema(description = "新密碼，8–64 個字元（跟玩家註冊的規則一樣）", requiredMode = Schema.RequiredMode.REQUIRED, example = "new-password-123")
        @NotNull @Size(min = 8, max = 64)
        String password
) {
    /** 審計日誌只記「有重設」，不記密碼 */
    public Map<String, Object> auditDetail() {
        return Map.of("passwordReset", true);
    }

    /** 不要讓密碼出現在任何 toString（例如日誌） */
    @Override
    public String toString() {
        return "ResetPlayerPasswordRequest[password=***]";
    }
}
