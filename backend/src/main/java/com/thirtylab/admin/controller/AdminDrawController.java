package com.thirtylab.admin.controller;

import com.thirtylab.admin.dto.AdminDrawDetailResponse;
import com.thirtylab.admin.dto.AdminDrawResponse;
import com.thirtylab.admin.service.AdminDrawService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import com.thirtylab.draw.model.DrawStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@RestController
@RequestMapping("/api/admin/draws")
@RequiredArgsConstructor
@PreAuthorize("hasRole('VIEWER')")
@Tag(name = "Admin Draws", description = "後台：期數監控（任何角色，唯讀）")
public class AdminDrawController {

    private final AdminDrawService adminDrawService;

    @GetMapping
    @Operation(summary = "期數列表，依開獎時間由新到舊；可以只看某個狀態")
    public Result<PageResult<AdminDrawResponse>> list(
            @RequestParam(required = false) DrawStatus status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(adminDrawService.list(status, page, size, now()));
    }

    @GetMapping("/{drawNo}")
    @Operation(summary = "單期詳情：獎級、彩池、各玩法")
    public Result<AdminDrawDetailResponse> detail(@PathVariable String drawNo) {
        return Result.ok(adminDrawService.detail(drawNo, now()));
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
