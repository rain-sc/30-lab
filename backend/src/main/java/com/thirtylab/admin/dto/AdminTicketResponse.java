package com.thirtylab.admin.dto;

import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.LineResult;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.model.TicketStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 後台的注單。列表不帶每一注的號碼（膽拖最多 210 注），lines / results 只在詳情（GET /api/admin/tickets/{id}）才有。
 */
public record AdminTicketResponse(
        @Schema(requiredMode = REQUIRED) String id,
        @Schema(requiredMode = REQUIRED) String userId,
        @Schema(description = "玩家帳號（玩家不存在時是 null）", requiredMode = NOT_REQUIRED, nullable = true) String username,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) String nickname,
        @Schema(requiredMode = REQUIRED) String drawNo,
        @Schema(requiredMode = REQUIRED) BetType betType,
        @Schema(description = "注數", requiredMode = REQUIRED) int lineCount,
        @Schema(description = "複式的選號", requiredMode = NOT_REQUIRED, nullable = true) List<Integer> numbers,
        @Schema(description = "膽拖的膽", requiredMode = NOT_REQUIRED, nullable = true) List<Integer> bankers,
        @Schema(description = "膽拖的拖", requiredMode = NOT_REQUIRED, nullable = true) List<Integer> legs,
        @Schema(description = "投注額", requiredMode = REQUIRED) long cost,
        @Schema(requiredMode = REQUIRED) TicketStatus status,
        @Schema(description = "獎金", requiredMode = REQUIRED) long payout,
        @Schema(description = "下注時間", requiredMode = REQUIRED) Instant createdAt,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) Instant settledAt,
        @Schema(description = "每一注的號碼；只有詳情才有", requiredMode = NOT_REQUIRED, nullable = true) List<List<Integer>> lines,
        @Schema(description = "每一注的結果（跟 lines 同順序）；只有詳情、而且結算後才有", requiredMode = NOT_REQUIRED, nullable = true) List<LineResult> results) {

    public static AdminTicketResponse summary(Ticket t, String username, String nickname) {
        return of(t, username, nickname, false);
    }

    public static AdminTicketResponse detail(Ticket t, String username, String nickname) {
        return of(t, username, nickname, true);
    }

    private static AdminTicketResponse of(Ticket t, String username, String nickname, boolean withLines) {
        int lineCount = t.getLines() == null ? 0 : t.getLines().size();
        return new AdminTicketResponse(t.getId(), t.getUserId(), username, nickname, t.getDrawNo(), t.getBetType(),
                lineCount, t.getNumbers(), t.getBankers(), t.getLegs(), t.getCost(), t.getStatus(), t.getPayout(),
                t.getCreatedAt(), t.getSettledAt(),
                withLines ? t.getLines() : null, withLines ? t.getResults() : null);
    }
}
