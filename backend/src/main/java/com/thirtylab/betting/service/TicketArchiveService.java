package com.thirtylab.betting.service;

import com.mongodb.client.result.DeleteResult;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.model.TicketStatus;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 清掉舊注單（資料庫容量用，見 cleanup 模組）。刪之前把每個 UTC 小時的加總存進 {@value #ROLLUPS}，
 * {@link TicketStatsService} 算儀表板、每日報表時會把它加回去，數字跟清理前一樣。
 *
 * <p>摘要一個小時一筆：
 * <pre>{ hour: 整點(Date)（唯一索引）, tickets: { SINGLE: 3, … }, lines: { … }, amount: { … }, userIds: [ … ] }</pre>
 * userIds 是那一小時下過注的人，算「下注人數」要跨小時去重。
 *
 * <p>摘要只有加總：清掉的注單在注單查詢、每期報表、每期中獎名單都查不到了。
 */
@Service
@RequiredArgsConstructor
public class TicketArchiveService {

    public static final String ROLLUPS = "ticket_rollups";

    private final MongoTemplate mongoTemplate;
    private final TransactionTemplate transactionTemplate;

    /** 摘要沒有對應的 entity 類別，索引在這裡建（已經有就不會重建） */
    @PostConstruct
    void createIndex() {
        mongoTemplate.indexOps(ROLLUPS).createIndex(new Index("hour", Sort.Direction.ASC).unique().named("hour"));
    }

    /** 可以清掉的注單數：這些人的、before 之前下的、已經結算的 */
    public long countPurgeable(Collection<String> userIds, Instant before) {
        if (userIds.isEmpty()) {
            return 0;
        }
        return mongoTemplate.count(Query.query(purgeable(userIds, Instant.EPOCH, before)), Ticket.class);
    }

    /**
     * 清掉這些人 before 之前、已經結算的注單，回傳刪了幾張。
     * 一次處理一個小時：同一個交易裡把摘要加上去、再刪掉，中途當掉也不會算兩次或少算。
     * 還沒結算（PENDING）的不刪，等之後結算了下一次再清。
     */
    public long purge(Collection<String> userIds, Instant before) {
        if (userIds.isEmpty()) {
            return 0;
        }
        long deleted = 0;
        while (true) {
            Query oldest = Query.query(purgeable(userIds, Instant.EPOCH, before))
                    .with(Sort.by(Sort.Direction.ASC, "createdAt")).limit(1);
            oldest.fields().include("createdAt");
            Ticket first = mongoTemplate.findOne(oldest, Ticket.class);
            if (first == null) {
                return deleted;
            }
            Instant hour = first.getCreatedAt().truncatedTo(ChronoUnit.HOURS);
            Instant end = hour.plus(1, ChronoUnit.HOURS);
            Instant to = end.isBefore(before) ? end : before;
            Long n = transactionTemplate.execute(status -> purgeHour(userIds, hour, to));
            if (n == null || n == 0) {
                return deleted;   // 不該發生；保險起見不要無限迴圈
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
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", "$betType")
                        .append("tickets", new Document("$sum", 1))
                        .append("lines", new Document("$sum", new Document("$size", "$lines")))
                        .append("amount", new Document("$sum", "$cost"))
                        .append("users", new Document("$addToSet", "$userId")))));
        List<Document> groups = mongoTemplate.aggregate(aggregation, Ticket.class, Document.class).getMappedResults();
        if (groups.isEmpty()) {
            return 0;
        }
        Update update = new Update();
        Set<String> users = new HashSet<>();
        for (Document g : groups) {
            String type = g.getString("_id");
            update.inc("tickets." + type, num(g, "tickets"))
                    .inc("lines." + type, num(g, "lines"))
                    .inc("amount." + type, num(g, "amount"));
            users.addAll(g.getList("users", String.class));
        }
        update.addToSet("userIds").each(users.toArray());
        mongoTemplate.upsert(Query.query(Criteria.where("hour").is(Date.from(hour))), update, ROLLUPS);
        DeleteResult result = mongoTemplate.remove(Query.query(criteria), Ticket.class);
        return result.getDeletedCount();
    }

    private static Criteria purgeable(Collection<String> userIds, Instant from, Instant to) {
        return Criteria.where("userId").in(userIds)
                .and("createdAt").gte(from).lt(to)
                .and("status").ne(TicketStatus.PENDING);
    }

    static long num(Document d, String key) {
        Object value = d.get(key);
        return value instanceof Number n ? n.longValue() : 0;
    }
}
