package com.thirtylab.bots.dto;

import com.thirtylab.betting.model.BetType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 機器人的一則動態（給後台顯示，不存資料庫，只留最近 200 則）。文字由前端依 type 組（i18n）。
 */
public record BotEvent(
        @Schema(requiredMode = REQUIRED) Instant at,
        @Schema(description = "ROSTER（機器人準備好）、DAILY_BONUS（簽到）、DRAW_PLANNED（這期幾個會下注）、DRAW_TOO_LATE（離截止太近不下）、"
                + "BET、SKIP_BALANCE（積分不足）、SKIP_CLOSED（已截止）、SKIP_MAINTENANCE（維護中）、SKIP_DISABLED（帳號被停用）、"
                + "FAIL（其他錯誤，看 errorCode）、DRAW_DONE（這期下完）、STOPPED（停止，取消還沒送出的）", requiredMode = REQUIRED)
        Type type,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String drawNo,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String username,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String nickname,
        @Schema(description = "BET：注數；DRAW_DONE：總注數", requiredMode = NOT_REQUIRED, nullable = true) Long lines,
        @Schema(description = "BET：花了多少；DRAW_DONE：總投注額", requiredMode = NOT_REQUIRED, nullable = true) Long amount,
        @Schema(description = "BET / SKIP_BALANCE：下注後（或目前）的餘額", requiredMode = NOT_REQUIRED, nullable = true) Long balance,
        @Schema(description = "ROSTER：機器人數；DAILY_BONUS：領到的人數；DRAW_PLANNED：會下注的人數；DRAW_DONE：注單數", requiredMode = NOT_REQUIRED, nullable = true)
        Integer count,
        @Schema(description = "FAIL 的錯誤碼", requiredMode = NOT_REQUIRED, nullable = true) Integer errorCode,
        @Schema(description = "BET：玩法", requiredMode = NOT_REQUIRED, nullable = true) BetType betType) {

    public enum Type {
        ROSTER, DAILY_BONUS, DRAW_PLANNED, DRAW_TOO_LATE, BET, SKIP_BALANCE, SKIP_CLOSED, SKIP_MAINTENANCE,
        SKIP_DISABLED, FAIL, DRAW_DONE, STOPPED
    }
}
