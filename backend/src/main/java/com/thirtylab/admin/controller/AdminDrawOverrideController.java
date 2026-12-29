package com.thirtylab.admin.controller;

import com.thirtylab.admin.audit.Audited;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.common.Result;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.model.DrawOverride;
import com.thirtylab.draw.service.DrawOverrideService;
import com.thirtylab.draw.service.DrawService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/**
 * 指定開獎號碼：只有 app.draw.manual-numbers-enabled=true（本機、測試）時這個 Controller 才存在，
 * 線上（cloud profile 是 false）呼叫是 40400。後台用 GET 成不成功決定要不要顯示這個區塊。
 */
@RestController
@RequestMapping("/api/admin/draw-overrides")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@ConditionalOnProperty(prefix = "app.draw", name = "manual-numbers-enabled", havingValue = "true")
@Tag(name = "Admin Draw Overrides", description = "後台：指定開獎號碼（只有本機 / 測試環境，SUPER_ADMIN）")
public class AdminDrawOverrideController {

    /** 列出接下來幾期給後台選 */
    static final int UPCOMING = 6;

    private final DrawOverrideService overrideService;
    private final DrawService drawService;
    private final GameProperties gameProperties;

    public record Override(
            @Schema(requiredMode = REQUIRED, example = "20261229-0123") String drawNo,
            @Schema(description = "6 個正碼，由小到大", requiredMode = REQUIRED) List<Integer> numbers,
            @Schema(requiredMode = REQUIRED) int specialNumber,
            @Schema(requiredMode = REQUIRED) Instant createdAt) {

        static Override of(DrawOverride o) {
            return new Override(o.getDrawNo(), o.getNumbers(), o.getSpecialNumber(), o.getCreatedAt());
        }
    }

    public record OverridesResponse(
            @Schema(description = "還沒開獎的指定", requiredMode = REQUIRED) List<Override> overrides,
            @Schema(description = "目前這期和接下來幾期的期號（目前這期已截止時從下一期開始）", requiredMode = REQUIRED) List<String> upcoming,
            @Schema(description = "球數（號碼 1 ～ maxNumber）", requiredMode = REQUIRED) int maxNumber) {
    }

    public record SetOverrideRequest(
            @Schema(description = "6 個正碼", requiredMode = REQUIRED) @NotNull @Size(min = 6, max = 6) List<@NotNull Integer> numbers,
            @Schema(description = "特別號碼（不能跟正碼重複）", requiredMode = REQUIRED) @NotNull Integer specialNumber) {

        public Map<String, Object> auditDetail() {
            return Map.of("numbers", numbers, "specialNumber", specialNumber);
        }
    }

    @GetMapping
    @Operation(summary = "還沒開獎的指定、接下來可以指定的期號")
    public Result<OverridesResponse> list() {
        Instant now = Instant.now();
        var current = drawService.slotAt(now);
        long start = now.isBefore(current.closeAt()) ? 0 : 1;
        List<String> upcoming = LongStream.range(start, start + UPCOMING)
                .mapToObj(i -> drawService.slotAt(current.openAt().plus(gameProperties.drawInterval().multipliedBy(i))).drawNo())
                .toList();
        return Result.ok(new OverridesResponse(overrideService.pending().stream().map(Override::of).toList(), upcoming,
                gameProperties.maxNumber()));
    }

    @PutMapping("/{drawNo}")
    @Audited(action = AuditAction.DRAW_OVERRIDE_SET, target = "#drawNo", detail = "#req.auditDetail()")
    @Operation(summary = "指定這一期的號碼（再指定就覆蓋）；號碼不合理 40000，已經開獎 40903")
    public Result<Override> set(@AuthenticationPrincipal String adminId, @PathVariable String drawNo,
                                @Valid @RequestBody SetOverrideRequest req) {
        return Result.ok(Override.of(overrideService.set(drawNo, req.numbers(), req.specialNumber(), adminId)));
    }

    @DeleteMapping("/{drawNo}")
    @Audited(action = AuditAction.DRAW_OVERRIDE_DELETE, target = "#drawNo")
    @Operation(summary = "取消指定（回傳有沒有刪到）")
    public Result<Boolean> delete(@PathVariable String drawNo) {
        return Result.ok(overrideService.delete(drawNo));
    }
}
