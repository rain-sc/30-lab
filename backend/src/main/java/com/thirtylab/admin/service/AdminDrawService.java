package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AdminDrawDetailResponse;
import com.thirtylab.admin.dto.AdminDrawResponse;
import com.thirtylab.betting.dto.DrawTicketStat;
import com.thirtylab.betting.service.TicketStatsService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.PageResult;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.draw.service.DrawService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 後台的期數監控（唯讀）：期數資料來自 draw 模組，注單加總來自 betting 模組 */
@Service
@RequiredArgsConstructor
public class AdminDrawService {

    private final DrawService drawService;
    private final TicketStatsService ticketStatsService;

    public PageResult<AdminDrawResponse> list(DrawStatus status, int page, int size, Instant now) {
        Page<Draw> draws = drawService.list(status, page, size);
        // 一次查出這一頁所有期的注單加總，不要每一期查一次
        Map<String, DrawTicketStat> stats = ticketStatsService.statsByDraw(
                draws.getContent().stream().map(Draw::getDrawNo).toList());
        return PageResult.of(draws.map(d -> AdminDrawResponse.of(d, stats.get(d.getDrawNo()), now)));
    }

    public AdminDrawDetailResponse detail(String drawNo, Instant now) {
        Draw draw = drawService.find(drawNo).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        DrawTicketStat stat = ticketStatsService.statsByDraw(List.of(drawNo)).get(drawNo);
        return new AdminDrawDetailResponse(
                AdminDrawResponse.of(draw, stat, now),
                draw.getPoolAmount(), draw.getJackpotWinners(), draw.getJackpotRollover(),
                draw.getPrizeSummary() == null ? List.of() : draw.getPrizeSummary().tiers(),
                ticketStatsService.betTypeStatsOfDraw(drawNo));
    }
}
