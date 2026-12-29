package com.thirtylab.admin.controller;

import com.thirtylab.admin.dto.AuditLogResponse;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.service.AuditLogService;
import com.thirtylab.common.PageResult;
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

@RestController
@RequestMapping("/api/admin/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Audit Logs", description = "後台：審計日誌（SUPER_ADMIN，唯讀）")
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping
    @Operation(summary = "審計日誌，由新到舊；條件都可以不帶")
    public Result<PageResult<AuditLogResponse>> search(
            @RequestParam(required = false) AuditAction action,
            @Parameter(description = "操作者 id") @RequestParam(required = false) String actorId,
            @RequestParam(required = false) Boolean success,
            @Parameter(description = "起（含），UTC ISO，例如 2026-12-29T00:00:00Z") @RequestParam(required = false) Instant from,
            @Parameter(description = "迄（不含），UTC ISO") @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        var filter = new AuditLogService.Filter(action, actorId, success, from, to);
        return Result.ok(auditLogService.search(filter, page, size));
    }
}
