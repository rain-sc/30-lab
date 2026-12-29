package com.thirtylab.wallet.service;

import com.mongodb.client.result.DeleteResult;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.model.WalletTransactionType;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Date;
import java.util.List;

/**
 * 清掉舊的積分流水（資料庫容量用，見 cleanup 模組）。刪之前把每個 UTC 小時、每種流水的加總存進 {@value #ROLLUPS}，
 * {@link WalletStatsService} 算儀表板、每日報表時會加回去。
 *
 * <p>只清 {@link #PURGED_TYPES}（下注、派彩，佔了絕大部分）。註冊、簽到、調整的流水留著：
 * 它們靠 type + refId 的唯一索引防止重複領取，刪掉就可能再領一次。
 *
 * <p>摘要：<pre>{ hour: 整點(Date)（唯一索引）, amounts: { BET: -500, PAYOUT: 120 } }</pre>
 * 錢包餘額存在 wallets，不受影響；清掉的流水在玩家的積分紀錄裡就看不到了。
 */
@Service
@RequiredArgsConstructor
public class WalletArchiveService {

    public static final String ROLLUPS = "wallet_rollups";
    public static final List<WalletTransactionType> PURGED_TYPES = List.of(WalletTransactionType.BET, WalletTransactionType.PAYOUT);

    private final MongoTemplate mongoTemplate;
    private final TransactionTemplate transactionTemplate;

    /** 摘要沒有對應的 entity 類別，索引在這裡建（已經有就不會重建） */
    @PostConstruct
    void createIndex() {
        mongoTemplate.indexOps(ROLLUPS).createIndex(new Index("hour", Sort.Direction.ASC).unique().named("hour"));
    }

    public long countPurgeable(Collection<String> userIds, Instant before) {
        if (userIds.isEmpty()) {
            return 0;
        }
        return mongoTemplate.count(Query.query(purgeable(userIds, Instant.EPOCH, before)), WalletTransaction.class);
    }

    /** 清掉這些人 before 之前的下注、派彩流水，回傳刪了幾筆；跟注單一樣一次一小時、摘要和刪除在同一個交易 */
    public long purge(Collection<String> userIds, Instant before) {
        if (userIds.isEmpty()) {
            return 0;
        }
        long deleted = 0;
        while (true) {
            Query oldest = Query.query(purgeable(userIds, Instant.EPOCH, before))
                    .with(Sort.by(Sort.Direction.ASC, "createdAt")).limit(1);
            oldest.fields().include("createdAt");
            WalletTransaction first = mongoTemplate.findOne(oldest, WalletTransaction.class);
            if (first == null) {
                return deleted;
            }
            Instant hour = first.getCreatedAt().truncatedTo(ChronoUnit.HOURS);
            Instant end = hour.plus(1, ChronoUnit.HOURS);
            Instant to = end.isBefore(before) ? end : before;
            Long n = transactionTemplate.execute(status -> purgeHour(userIds, hour, to));
            if (n == null || n == 0) {
                return deleted;
            }
            deleted += n;
        }
    }

    /** [from, to) 之間的摘要（依 hour） */
    List<Document> rollups(Instant from, Instant to) {
        Query query = Query.query(Criteria.where("hour").gte(Date.from(from)).lt(Date.from(to)));
        return mongoTemplate.find(query, Document.class, ROLLUPS);
    }

    private long purgeHour(Collection<String> userIds, Instant hour, Instant to) {
        Criteria criteria = purgeable(userIds, hour, to);
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group("type").sum("amount").as("amount"));
        List<Document> groups = mongoTemplate.aggregate(aggregation, WalletTransaction.class, Document.class).getMappedResults();
        if (groups.isEmpty()) {
            return 0;
        }
        Update update = new Update();
        for (Document g : groups) {
            update.inc("amounts." + g.getString("_id"), ((Number) g.get("amount")).longValue());
        }
        mongoTemplate.upsert(Query.query(Criteria.where("hour").is(Date.from(hour))), update, ROLLUPS);
        DeleteResult result = mongoTemplate.remove(Query.query(criteria), WalletTransaction.class);
        return result.getDeletedCount();
    }

    private static Criteria purgeable(Collection<String> userIds, Instant from, Instant to) {
        return Criteria.where("userId").in(userIds)
                .and("type").in(PURGED_TYPES)
                .and("createdAt").gte(from).lt(to);
    }
}
