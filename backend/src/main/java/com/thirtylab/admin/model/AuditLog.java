package com.thirtylab.admin.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.index.IndexDirection;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.Map;

/**
 * 後台操作的審計紀錄。只新增、不修改不刪除：程式裡沒有任何 update / delete 的路徑（見 AuditLogService）。
 */
@Getter
@Setter
@NoArgsConstructor
@Document("audit_logs")
@CompoundIndexes({
        @CompoundIndex(name = "actor_at", def = "{ 'actorId': 1, 'at': -1 }"),
        @CompoundIndex(name = "action_at", def = "{ 'action': 1, 'at': -1 }"),
})
public class AuditLog {
    @Id
    private String id;

    /** 發生時間（UTC，毫秒） */
    @Indexed(direction = IndexDirection.DESCENDING)
    private Instant at;

    private AuditAction action;

    /** 操作有沒有成功；失敗時 errorCode 是 5 位數錯誤碼 */
    private boolean success;

    private Integer errorCode;

    /** 誰做的；登入失敗時沒有 id，只有輸入的帳號 */
    private String actorId;

    private String actorUsername;

    /** 被操作的對象（例如被修改的管理員 id） */
    private String targetId;

    /** 操作內容（不含密碼） */
    private Map<String, Object> detail;

    private String ip;

    private String userAgent;
}
