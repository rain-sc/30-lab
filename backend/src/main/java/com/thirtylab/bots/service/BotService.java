package com.thirtylab.bots.service;

import com.thirtylab.bots.dto.BotStatus;
import com.thirtylab.bots.model.BotConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** 機器人的設定（開關、數量）和狀態 */
@Service
@RequiredArgsConstructor
public class BotService {

    private final MongoTemplate mongoTemplate;
    private final BotEngine engine;

    /** 從沒設定過：關閉、20 個 */
    public BotConfig config() {
        BotConfig found = mongoTemplate.findById(BotConfig.ID, BotConfig.class);
        return found != null ? found : new BotConfig();
    }

    public BotConfig update(boolean enabled, int count, String adminId) {
        Update update = new Update()
                .set("enabled", enabled)
                .set("count", Math.clamp(count, 1, BotConfig.MAX_COUNT))
                .set("updatedAt", Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .set("updatedBy", adminId);
        return mongoTemplate.findAndModify(Query.query(Criteria.where("_id").is(BotConfig.ID)), update,
                FindAndModifyOptions.options().upsert(true).returnNew(true), BotConfig.class);
    }

    public BotStatus status() {
        return engine.status(Instant.now());
    }
}
