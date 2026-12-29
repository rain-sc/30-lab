package com.thirtylab.admin.dto;

import com.thirtylab.betting.dto.TicketStats.BetTypeStat;
import com.thirtylab.draw.model.TierWinners;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 期數監控的單期詳情 */
public record AdminDrawDetailResponse(
        @Schema(requiredMode = REQUIRED) AdminDrawResponse draw,
        @Schema(description = "這期的頭獎彩池（結算後才有）", requiredMode = NOT_REQUIRED, nullable = true) Long poolAmount,
        @Schema(description = "頭獎注數（結算後才有）", requiredMode = NOT_REQUIRED, nullable = true) Integer jackpotWinners,
        @Schema(description = "滾入下一期的金額（結算後才有）", requiredMode = NOT_REQUIRED, nullable = true) Long jackpotRollover,
        @Schema(description = "各獎級，頭獎到七獎（結算後才有，否則是空陣列）", requiredMode = REQUIRED) List<TierWinners> tiers,
        @Schema(description = "各玩法", requiredMode = REQUIRED) List<BetTypeStat> betTypes) {
}
