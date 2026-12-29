package com.thirtylab.admin.dto;

import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.model.AuditLog;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.Map;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.NOT_REQUIRED;
import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

public record AuditLogResponse(
        @Schema(requiredMode = REQUIRED)
        String id,

        @Schema(description = "發生時間（UTC）", requiredMode = REQUIRED)
        Instant at,

        @Schema(description = "動作代碼（翻譯在前端）", requiredMode = REQUIRED)
        AuditAction action,

        @Schema(description = "是否成功", requiredMode = REQUIRED)
        boolean success,

        @Schema(description = "失敗時的錯誤碼", requiredMode = NOT_REQUIRED, nullable = true)
        Integer errorCode,

        @Schema(description = "操作者 id；登入失敗時是 null", requiredMode = NOT_REQUIRED, nullable = true)
        String actorId,

        @Schema(description = "操作者帳號（當時的快照）；登入失敗時是輸入的帳號", requiredMode = NOT_REQUIRED, nullable = true)
        String actorUsername,

        @Schema(description = "被操作的對象 id", requiredMode = NOT_REQUIRED, nullable = true)
        String targetId,

        @Schema(description = "操作內容（依動作不同；不含密碼）", requiredMode = NOT_REQUIRED, nullable = true)
        Map<String, Object> detail,

        @Schema(requiredMode = NOT_REQUIRED, nullable = true)
        String ip,

        @Schema(requiredMode = NOT_REQUIRED, nullable = true)
        String userAgent) {

    public static AuditLogResponse from(AuditLog log) {
        return new AuditLogResponse(log.getId(), log.getAt(), log.getAction(), log.isSuccess(), log.getErrorCode(),
                log.getActorId(), log.getActorUsername(), log.getTargetId(), log.getDetail(), log.getIp(), log.getUserAgent());
    }
}
