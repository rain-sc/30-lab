package com.thirtylab.admin.controller;

import com.thirtylab.admin.dto.AdminTicketResponse;
import com.thirtylab.admin.service.AdminTicketService;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.TicketStatus;
import com.thirtylab.betting.service.TicketQueryService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/tickets")
@RequiredArgsConstructor
@PreAuthorize("hasRole('OPERATOR')")
@Tag(name = "Admin Tickets", description = "後台：注單查詢（OPERATOR 以上，唯讀）")
public class AdminTicketController {

    private final AdminTicketService ticketService;

    @GetMapping
    @Operation(summary = "注單查詢，依下注時間由新到舊；列表不含每一注的號碼")
    public Result<PageResult<AdminTicketResponse>> search(
            @Parameter(description = "玩家 id") @RequestParam(required = false) String userId,
            @Parameter(description = "期數") @RequestParam(required = false) String drawNo,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) BetType betType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        var filter = new TicketQueryService.Filter(userId, drawNo, status, betType);
        return Result.ok(ticketService.search(filter, page, size));
    }

    @GetMapping("/{id}")
    @Operation(summary = "注單詳情：每一注的號碼和結果")
    public Result<AdminTicketResponse> detail(@PathVariable String id) {
        return Result.ok(ticketService.detail(id));
    }
}
