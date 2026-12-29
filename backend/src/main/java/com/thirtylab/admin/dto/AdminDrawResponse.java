package com.thirtylab.admin.dto;

import com.thirtylab.betting.dto.DrawTicketStat;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 期數監控的一列 */
public record AdminDrawResponse(
        @Schema(requiredMode = REQUIRED, example = "20261229-0123") String drawNo,
        @Schema(requiredMode = REQUIRED) DrawStatus status,
        @Schema(requiredMode = REQUIRED) Instant openAt,
        @Schema(description = "截止下注", requiredMode = REQUIRED) Instant closeAt,
        @Schema(description = "預定開獎時間", requiredMode = REQUIRED) Instant drawAt,
        @Schema(description = "實際開獎時間", requiredMode = NOT_REQUIRED, nullable = true) Instant drawnAt,
        @Schema(description = "結算完成時間", requiredMode = NOT_REQUIRED, nullable = true) Instant settledAt,
        @Schema(description = "6 個正碼（開出的順序）；還沒開獎是 null", requiredMode = NOT_REQUIRED, nullable = true) List<Integer> numbers,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) Integer specialNumber,

        @Schema(description = "注單數", requiredMode = REQUIRED) long tickets,
        @Schema(description = "注數", requiredMode = REQUIRED) long lines,
        @Schema(description = "投注額", requiredMode = REQUIRED) long betAmount,
        @Schema(description = "派彩（已判獎的獎金）", requiredMode = REQUIRED) long payout,
        @Schema(description = "中獎人數；結算完才有", requiredMode = NOT_REQUIRED, nullable = true) Integer winnerCount,

        @Schema(description = "卡住：過了開獎時間 1 分鐘還沒開獎，或開獎後 1 分鐘還沒結算完", requiredMode = REQUIRED)
        boolean stuck,

        @Schema(description = "true = 號碼是後台指定的（只有本機測試）", requiredMode = REQUIRED)
        boolean manualNumbers) {

    /** 超過這麼久還沒前進到下一個狀態就算卡住（正常是每秒對帳一次，幾秒內就會完成） */
    public static final Duration STUCK_AFTER = Duration.ofMinutes(1);

    public static AdminDrawResponse of(Draw draw, DrawTicketStat stat, Instant now) {
        Integer winners = draw.getPrizeSummary() == null ? null : draw.getPrizeSummary().winnerCount();
        return new AdminDrawResponse(draw.getDrawNo(), draw.getStatus(), draw.getOpenAt(), draw.getCloseAt(),
                draw.getDrawAt(), draw.getDrawnAt(), draw.getSettledAt(), draw.getNumbers(), draw.getSpecialNumber(),
                stat.tickets(), stat.lines(), stat.betAmount(), stat.payout(), winners, isStuck(draw, now),
                Boolean.TRUE.equals(draw.getManualNumbers()));
    }

    static boolean isStuck(Draw draw, Instant now) {
        return switch (draw.getStatus()) {
            case OPEN, CLOSED -> now.isAfter(draw.getDrawAt().plus(STUCK_AFTER));
            case DRAWN -> now.isAfter((draw.getDrawnAt() != null ? draw.getDrawnAt() : draw.getDrawAt()).plus(STUCK_AFTER));
            case SETTLED -> false;
        };
    }
}
