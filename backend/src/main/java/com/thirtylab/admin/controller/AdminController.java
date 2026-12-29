package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.dto.CreateAdminRequest;
import com.thirtylab.admin.dto.UpdateAdminRequest;
import com.thirtylab.admin.service.AdminService;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/admins")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "Admin Accounts", description = "後台：管理員帳號管理（SUPER_ADMIN）")
public class AdminController {

    private final AdminService adminService;

    @GetMapping
    @Operation(summary = "管理員列表，依建立時間由舊到新")
    public Result<PageResult<AdminResponse>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(adminService.list(page, size));
    }

    @PostMapping
    @Audited(action = AuditAction.ADMIN_CREATE, target = "#data?.id", detail = "#req.auditDetail()")
    @Operation(summary = "建立管理員（建立後是啟用的）")
    public Result<AdminResponse> create(@Valid @RequestBody CreateAdminRequest req) {
        return Result.ok(adminService.create(req));
    }

    @PatchMapping("/{id}")
    @Audited(action = AuditAction.ADMIN_UPDATE, target = "#id", detail = "#req.auditDetail()")
    @Operation(summary = "修改管理員（只改有帶的欄位；改角色、停用、重設密碼會讓對方立刻登出；不能改自己的角色、狀態、密碼）")
    public Result<AdminResponse> update(
            @AuthenticationPrincipal String adminId,
            @PathVariable String id,
            @Valid @RequestBody UpdateAdminRequest req) {
        return Result.ok(adminService.update(adminId, id, req));
    }
}
