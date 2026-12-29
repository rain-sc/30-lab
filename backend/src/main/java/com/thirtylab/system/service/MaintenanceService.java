package com.thirtylab.system.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.system.dto.SystemEvent;
import com.thirtylab.system.model.MaintenanceStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 維護模式。每次下注都會問 {@link #requireBettingOpen()}，所以狀態快取 3 秒，不要每注都讀資料庫
 * （多台部署時，別台開了維護最晚 3 秒生效）。
 */
@Service
@RequiredArgsConstructor
public class MaintenanceService {

    private static final Duration TTL = Duration.ofSeconds(3);

    private final MongoTemplate mongoTemplate;
    private final SimpMessagingTemplate messagingTemplate;

    private volatile MaintenanceStatus cached;
    private volatile Instant cachedAt = Instant.EPOCH;

    public MaintenanceStatus status() {
        MaintenanceStatus s = cached;
        if (s != null && Instant.now().isBefore(cachedAt.plus(TTL))) {
            return s;
        }
        MaintenanceStatus found = mongoTemplate.findById(MaintenanceStatus.ID, MaintenanceStatus.class);
        // 從沒設定過：不是維護中
        s = found != null ? found : new MaintenanceStatus();
        cache(s);
        return s;
    }

    /** 下注前呼叫：維護中丟 50301 */
    public void requireBettingOpen() {
        if (status().isEnabled()) {
            throw new BusinessException(ErrorCode.MAINTENANCE);
        }
    }

    public MaintenanceStatus update(boolean enabled, String messageZh, String messageEn, String adminId) {
        Update update = new Update()
                .set("enabled", enabled)
                .set("messageZh", blankToNull(messageZh))
                .set("messageEn", blankToNull(messageEn))
                .set("updatedAt", Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .set("updatedBy", adminId);
        MaintenanceStatus saved = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(MaintenanceStatus.ID)), update,
                FindAndModifyOptions.options().upsert(true).returnNew(true), MaintenanceStatus.class);
        cache(saved);
        messagingTemplate.convertAndSend(SystemEvent.TOPIC, SystemEvent.MAINTENANCE);
        return saved;
    }

    /** 測試用 */
    public void evictCache() {
        cached = null;
        cachedAt = Instant.EPOCH;
    }

    private void cache(MaintenanceStatus s) {
        cached = s;
        cachedAt = Instant.now();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
