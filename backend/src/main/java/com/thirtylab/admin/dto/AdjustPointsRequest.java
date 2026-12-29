package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.LinkedHashMap;
import java.util.Map;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AdjustPointsRequest(
        @Schema(description = "調整的積分：正數是加、負數是扣；不能是 0（40000），絕對值最多 1,000,000", requiredMode = REQUIRED, example = "500")
        @NotNull @Min(-1_000_000) @Max(1_000_000)
        Long amount,

        @Schema(description = "原因（給內部看，玩家看不到），去掉頭尾空白後 1–100 個字", requiredMode = REQUIRED, example = "系統異常補償")
        @NotNull @Size(min = 1, max = 100)
        String reason,

        @Schema(description = "前端每次開啟調整視窗產生的 UUID；同一個 requestId 重送會是 40906，不會調整兩次",
                requiredMode = REQUIRED, example = "3f1c2b8e-8a4d-4c39-9a5e-0f6d1b2c3d4e")
        @NotBlank @Pattern(regexp = "^[0-9a-fA-F-]{36}$")
        String requestId
) {
    public AdjustPointsRequest {
        if (reason != null) {
            reason = reason.strip();
        }
    }

    public Map<String, Object> auditDetail() {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("amount", amount);
        detail.put("reason", reason);
        return detail;
    }
}
