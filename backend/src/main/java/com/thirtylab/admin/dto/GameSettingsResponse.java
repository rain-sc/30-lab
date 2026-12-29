package com.thirtylab.admin.dto;

import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.Bonuses;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.model.PrizeTable;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record GameSettingsResponse(
        @Schema(description = "版本號，每次儲存 +1", requiredMode = REQUIRED) int version,
        @Schema(requiredMode = REQUIRED) PrizeTable prizes,
        @Schema(requiredMode = REQUIRED) BettingLimits betting,
        @Schema(requiredMode = REQUIRED) Bonuses bonuses,
        @Schema(description = "開獎權重（index 0 是號碼 1，0～100）；null = 等機率", requiredMode = NOT_REQUIRED, nullable = true)
        List<Integer> drawWeights,
        @Schema(requiredMode = REQUIRED) Instant createdAt,
        @Schema(description = "建立的管理員帳號；version 1（從設定檔建的）是 null", requiredMode = NOT_REQUIRED, nullable = true)
        String createdBy) {

    public static GameSettingsResponse of(GameSettings s, String createdByUsername) {
        return new GameSettingsResponse(s.getVersion(), s.getPrizes(), s.getBetting(), s.getBonuses(), s.getDrawWeights(), s.getCreatedAt(),
                createdByUsername);
    }
}
