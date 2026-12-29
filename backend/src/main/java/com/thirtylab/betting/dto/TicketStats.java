package com.thirtylab.betting.dto;

import com.thirtylab.betting.model.BetType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 一段時間內的注單統計 */
public record TicketStats(
        @Schema(description = "注單數", requiredMode = REQUIRED) long tickets,
        @Schema(description = "注數（複式、膽拖展開後）", requiredMode = REQUIRED) long lines,
        @Schema(description = "下注人數（去重）", requiredMode = REQUIRED) long bettors,
        @Schema(description = "各玩法，固定依 SINGLE、MULTIPLE、BANKER 的順序，沒人玩也會有一筆 0", requiredMode = REQUIRED)
        List<BetTypeStat> betTypes) {

    public record BetTypeStat(
            @Schema(requiredMode = REQUIRED) BetType betType,
            @Schema(description = "注單數", requiredMode = REQUIRED) long tickets,
            @Schema(description = "注數", requiredMode = REQUIRED) long lines,
            @Schema(description = "投注額（積分）", requiredMode = REQUIRED) long amount) {
    }
}
