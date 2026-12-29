package com.thirtylab.admin.controller;

import com.thirtylab.admin.dto.DashboardSummaryResponse;
import com.thirtylab.admin.dto.DashboardTrendResponse;
import com.thirtylab.admin.service.AdminDashboardService;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
// 最低角色：有角色上下級，OPERATOR、SUPER_ADMIN 也能用
@PreAuthorize("hasRole('VIEWER')")
@Tag(name = "Admin Dashboard", description = "後台：儀表板（任何角色）")
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    @GetMapping("/summary")
    @Operation(summary = "一段時間的總覽（投注、派彩、盈虧、獎勵、註冊、下注人數、玩法）；區間最多 366 天，from 要早於 to，否則 40000")
    public Result<DashboardSummaryResponse> summary(
            @Parameter(description = "起（含），UTC ISO", required = true) @RequestParam Instant from,
            @Parameter(description = "迄（不含），UTC ISO", required = true) @RequestParam Instant to,
            @Parameter(description = "true = 不算機器人（流水、注單、註冊）") @RequestParam(defaultValue = "false") boolean excludeBots) {
        return Result.ok(dashboardService.summary(from, to, Instant.now().truncatedTo(ChronoUnit.MILLIS), excludeBots));
    }

    @GetMapping("/trend")
    @Operation(summary = "最近幾天每天的數字（含今天）")
    public Result<DashboardTrendResponse> trend(
            @Parameter(description = "天數，1～90（超出會被夾到範圍內）") @RequestParam(defaultValue = "14") int days,
            @Parameter(description = "分天用的時區（IANA，例如 Asia/Taipei）；不合法是 40001", example = "Asia/Taipei")
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @Parameter(description = "true = 不算機器人") @RequestParam(defaultValue = "false") boolean excludeBots) {
        return Result.ok(dashboardService.trend(days, tz, Instant.now().truncatedTo(ChronoUnit.MILLIS), excludeBots));
    }
}
