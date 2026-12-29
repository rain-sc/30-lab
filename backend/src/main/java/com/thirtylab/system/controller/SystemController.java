package com.thirtylab.system.controller;

import com.thirtylab.common.Result;
import com.thirtylab.system.dto.AnnouncementResponse;
import com.thirtylab.system.dto.MaintenanceResponse;
import com.thirtylab.system.service.AnnouncementService;
import com.thirtylab.system.service.MaintenanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/** 遊戲端用的公開 API（不用登入） */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "System", description = "維護模式、公告（不用登入）")
public class SystemController {

    private final MaintenanceService maintenanceService;
    private final AnnouncementService announcementService;

    @GetMapping("/system/status")
    @Operation(summary = "維護模式：enabled 時下注 API 回 50301（開獎、結算照常）；狀態改變時 /topic/system 會推 { type: \"MAINTENANCE\" }")
    public Result<MaintenanceResponse> status() {
        return Result.ok(MaintenanceResponse.from(maintenanceService.status()));
    }

    @GetMapping("/announcements")
    @Operation(summary = "現在該顯示的公告（最多 20 則），置頂的在前；有變動時 /topic/system 會推 { type: \"ANNOUNCEMENTS\" }")
    public Result<List<AnnouncementResponse>> announcements() {
        return Result.ok(announcementService.active(Instant.now()).stream().map(AnnouncementResponse::from).toList());
    }
}
