package com.thirtylab.admin.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.LinkedHashMap;
import java.util.Map;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record UpdateMaintenanceRequest(
        @Schema(description = "true = 開始維護（停止下注）", requiredMode = REQUIRED) @NotNull Boolean enabled,
        @Schema(description = "給玩家看的說明（中文），最多 200 字；空的時候遊戲端顯示預設文字", requiredMode = NOT_REQUIRED, nullable = true)
        @Size(max = 200) String messageZh,
        @Schema(description = "英文，最多 200 字", requiredMode = NOT_REQUIRED, nullable = true) @Size(max = 200) String messageEn
) {
    public Map<String, Object> auditDetail() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("enabled", enabled);
        d.put("messageZh", messageZh);
        return d;
    }
}
