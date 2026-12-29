package com.thirtylab.admin.controller;

import com.thirtylab.admin.dto.DailyReportResponse;
import com.thirtylab.admin.dto.DrawReportRow;
import com.thirtylab.admin.service.AdminReportService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.ZoneId;

@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('VIEWER')")
@Tag(name = "Admin Reports", description = "後台：報表（任何角色）")
public class AdminReportController {

    private final AdminReportService reportService;

    @GetMapping("/daily")
    @Operation(summary = "每日報表：from ～ to（含頭尾，依 tz 的日期），最多 366 天，超過或 from 晚於 to 是 40000")
    public Result<DailyReportResponse> daily(
            @Parameter(description = "第一天，例如 2026-12-01", required = true) @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "最後一天（含）", required = true) @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "IANA 時區", example = "Asia/Taipei") @RequestParam(defaultValue = "UTC") ZoneId tz,
            @Parameter(description = "true = 不算機器人") @RequestParam(defaultValue = "false") boolean excludeBots) {
        return Result.ok(reportService.daily(from, to, tz, excludeBots));
    }

    @GetMapping("/draws")
    @Operation(summary = "每期報表：開獎時間在 from 0 點 ～ to 隔天 0 點（tz）之間的期，由舊到新；最多 31 天")
    public Result<PageResult<DrawReportRow>> draws(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "UTC") ZoneId tz,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size) {
        return Result.ok(reportService.draws(from, to, tz, page, size));
    }
}
