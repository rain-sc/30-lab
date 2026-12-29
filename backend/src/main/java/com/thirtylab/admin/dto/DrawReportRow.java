package com.thirtylab.admin.dto;

import com.thirtylab.betting.dto.DrawTicketStat;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.settings.service.GameSettingsService;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 每期報表的一列 */
public record DrawReportRow(
        @Schema(requiredMode = REQUIRED) String drawNo,
        @Schema(requiredMode = REQUIRED) DrawStatus status,
        @Schema(description = "預定開獎時間", requiredMode = REQUIRED) Instant drawAt,
        @Schema(description = "開出的順序；還沒開獎是 null", requiredMode = NOT_REQUIRED, nullable = true) List<Integer> numbers,
        @Schema(requiredMode = NOT_REQUIRED, nullable = true) Integer specialNumber,
        @Schema(requiredMode = REQUIRED) long tickets,
        @Schema(requiredMode = REQUIRED) long lines,
        @Schema(requiredMode = REQUIRED) long betAmount,
        @Schema(description = "已判獎的獎金", requiredMode = REQUIRED) long payout,
        @Schema(description = "投注額 − 派彩", requiredMode = REQUIRED) long profit,
        @Schema(description = "中獎人數；結算完才有", requiredMode = NOT_REQUIRED, nullable = true) Integer winnerCount,
        @Schema(description = "頭獎彩池；結算完才有", requiredMode = NOT_REQUIRED, nullable = true) Long poolAmount,
        @Schema(description = "頭獎注數", requiredMode = NOT_REQUIRED, nullable = true) Integer jackpotWinners,
        @Schema(description = "滾入下一期", requiredMode = NOT_REQUIRED, nullable = true) Long jackpotRollover,
        @Schema(description = "這一期用的遊戲設定版本", requiredMode = REQUIRED) int settingsVersion) {

    public static DrawReportRow of(Draw d, DrawTicketStat s) {
        Integer winners = d.getPrizeSummary() == null ? null : d.getPrizeSummary().winnerCount();
        int version = d.getSettingsVersion() == null ? GameSettingsService.INITIAL_VERSION : d.getSettingsVersion();
        return new DrawReportRow(d.getDrawNo(), d.getStatus(), d.getDrawAt(), d.getNumbers(), d.getSpecialNumber(),
                s.tickets(), s.lines(), s.betAmount(), s.payout(), s.betAmount() - s.payout(), winners,
                d.getPoolAmount(), d.getJackpotWinners(), d.getJackpotRollover(), version);
    }
}
