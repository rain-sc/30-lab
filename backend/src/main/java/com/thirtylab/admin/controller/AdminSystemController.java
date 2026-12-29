package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.dto.UpdateMaintenanceRequest;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Result;
import com.thirtylab.system.dto.AnnouncementRequest;
import com.thirtylab.system.dto.AnnouncementResponse;
import com.thirtylab.system.dto.MaintenanceResponse;
import com.thirtylab.system.service.AnnouncementService;
import com.thirtylab.system.service.MaintenanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@PreAuthorize("hasRole('OPERATOR')")
@Tag(name = "Admin System", description = "後台：維護模式、公告（OPERATOR 以上）")
public class AdminSystemController {

    private final MaintenanceService maintenanceService;
    private final AnnouncementService announcementService;

    @GetMapping("/maintenance")
    @Operation(summary = "維護模式的狀態")
    public Result<MaintenanceResponse> maintenance() {
        return Result.ok(MaintenanceResponse.from(maintenanceService.status()));
    }

    @PutMapping("/maintenance")
    @Audited(action = AuditAction.MAINTENANCE_UPDATE, detail = "#req.auditDetail()")
    @Operation(summary = "開始 / 結束維護：維護中只停止下注（50301），開獎、結算、派彩照常；會推 /topic/system 的 MAINTENANCE")
    public Result<MaintenanceResponse> updateMaintenance(@AuthenticationPrincipal String adminId,
                                                         @Valid @RequestBody UpdateMaintenanceRequest req) {
        return Result.ok(MaintenanceResponse.from(
                maintenanceService.update(req.enabled(), req.messageZh(), req.messageEn(), adminId)));
    }

    @GetMapping("/announcements")
    @Operation(summary = "所有公告（含還沒開始、已經結束的），依建立時間由新到舊")
    public Result<PageResult<AnnouncementResponse>> announcements(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.ok(PageResult.of(announcementService.list(page, size).map(AnnouncementResponse::from)));
    }

    @PostMapping("/announcements")
    @Audited(action = AuditAction.ANNOUNCEMENT_CREATE, target = "#data?.id()", detail = "#req.auditDetail()")
    @Operation(summary = "新增公告")
    public Result<AnnouncementResponse> create(@AuthenticationPrincipal String adminId, @Valid @RequestBody AnnouncementRequest req) {
        return Result.ok(AnnouncementResponse.from(announcementService.create(req, adminId)));
    }

    @PutMapping("/announcements/{id}")
    @Audited(action = AuditAction.ANNOUNCEMENT_UPDATE, target = "#id", detail = "#req.auditDetail()")
    @Operation(summary = "修改公告（整筆取代）")
    public Result<AnnouncementResponse> update(@PathVariable String id, @Valid @RequestBody AnnouncementRequest req) {
        return Result.ok(AnnouncementResponse.from(announcementService.update(id, req)));
    }

    @DeleteMapping("/announcements/{id}")
    @Audited(action = AuditAction.ANNOUNCEMENT_DELETE, target = "#id")
    @Operation(summary = "刪除公告")
    public Result<Void> delete(@PathVariable String id) {
        announcementService.delete(id);
        return Result.ok();
    }
}
