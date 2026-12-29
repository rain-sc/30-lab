package com.thirtylab.admin.dto;

import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.Bonuses;
import com.thirtylab.settings.model.PrizeTable;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 整份設定（三組都要帶），存成新的版本。欄位範圍錯是 40001（field 像 "prizes.second"）；
 * 欄位之間不合理（獎金沒有由高到低、七獎不比一注成本高…）是 40004。
 */
public record UpdateSettingsRequest(
        @Schema(requiredMode = REQUIRED) @NotNull @Valid PrizeTable prizes,
        @Schema(requiredMode = REQUIRED) @NotNull @Valid BettingLimits betting,
        @Schema(requiredMode = REQUIRED) @NotNull @Valid Bonuses bonuses
) {
    /** 審計日誌：存成一般的 Map（不要直接放 record，免得 Mongo 多存型別資訊） */
    public Map<String, Object> auditDetail(Integer version) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("version", version);
        d.put("prizes", Map.of(
                "jackpotFloor", prizes.jackpotFloor(), "jackpotRatePercent", prizes.jackpotRatePercent(),
                "second", prizes.second(), "third", prizes.third(), "fourth", prizes.fourth(),
                "fifth", prizes.fifth(), "sixth", prizes.sixth(), "seventh", prizes.seventh()));
        d.put("betting", Map.of(
                "maxLines", betting.maxLines(), "maxMultipleNumbers", betting.maxMultipleNumbers(),
                "maxBankerLines", betting.maxBankerLines()));
        d.put("bonuses", Map.of("signupBonus", bonuses.signupBonus(), "dailyBonus", bonuses.dailyBonus()));
        return d;
    }
}
