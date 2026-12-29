package com.thirtylab.system.dto;

import com.thirtylab.system.model.MaintenanceStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record MaintenanceResponse(
        @Schema(description = "維護中：下注 API 回 50301；開獎、結算照常", requiredMode = REQUIRED) boolean enabled,
        @Schema(description = "給玩家看的說明（中文）", requiredMode = NOT_REQUIRED, nullable = true) String messageZh,
        @Schema(description = "英文；空的就顯示中文", requiredMode = NOT_REQUIRED, nullable = true) String messageEn,
        @Schema(description = "最後一次修改的時間；從沒設定過是 null", requiredMode = NOT_REQUIRED, nullable = true) Instant updatedAt) {

    public static MaintenanceResponse from(MaintenanceStatus s) {
        return new MaintenanceResponse(s.isEnabled(), s.getMessageZh(), s.getMessageEn(), s.getUpdatedAt());
    }
}
