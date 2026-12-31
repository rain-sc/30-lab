package com.thirtylab.betting.service;

import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.betting.model.TicketStatus;
import com.thirtylab.common.Limited;
import com.thirtylab.common.Pagination;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

/** 後台的注單查詢（唯讀） */
@Service
@RequiredArgsConstructor
public class TicketQueryService {

    private final MongoTemplate mongoTemplate;

    /** 條件都可以是 null（= 不限） */
    public record Filter(String userId, String drawNo, TicketStatus status, BetType betType) {
    }

    /** 某個玩家的累計（後台的玩家詳情） */
    public record PlayerTotals(long tickets, long betAmount, long payout, Instant lastBetAt) {
        static final PlayerTotals NONE = new PlayerTotals(0, 0, 0, null);
    }

    /** 依下注時間由新到舊 */
    public Page<Ticket> search(Filter filter, int page, int size) {
        Query query = query(filter);
        Pageable pageable = Pagination.of(page, size, NEWEST_FIRST);
        long total = mongoTemplate.count(query, Ticket.class);
        List<Ticket> list = mongoTemplate.find(query.with(pageable), Ticket.class);
        return new PageImpl<>(list, pageable, total);
    }

    /** 匯出用的一列：只有 CSV 要的欄位，注數由資料庫算好 */
    public record ExportRow(String id, Instant createdAt, String userId, String drawNo, BetType betType, int lineCount,
                            long cost, TicketStatus status, long payout, Instant settledAt) {
    }

    /**
     * 匯出：跟 search 一樣的條件和順序，最多 limit 筆。
     *
     * <p>不能直接 find 整份 Ticket：每張注單帶著 lines、results（複式、膽拖最多 50 注），
     * 一萬張轉成 Java 物件要上百 MB，Render 免費方案（堆疊約 300 MB）會 OutOfMemory 直接重啟。
     * 所以在資料庫端 $project 只留需要的欄位，lines 只回傳長度。
     */
    public Limited<ExportRow> export(Filter filter, int limit) {
        Query query = query(filter);
        long total = mongoTemplate.count(query, Ticket.class);
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria(filter)),
                Aggregation.stage(new Document("$sort", new Document("createdAt", -1))),
                Aggregation.limit(limit),
                Aggregation.stage(new Document("$project", new Document()
                        .append("createdAt", 1).append("userId", 1).append("drawNo", 1).append("betType", 1)
                        .append("cost", 1).append("status", 1).append("payout", 1).append("settledAt", 1)
                        .append("lineCount", new Document("$size", new Document("$ifNull", List.of("$lines", List.of())))))));
        List<ExportRow> rows = mongoTemplate.aggregate(aggregation, Ticket.class, Document.class).getMappedResults().stream()
                .map(TicketQueryService::exportRow)
                .toList();
        return new Limited<>(rows, total);
    }

    private static ExportRow exportRow(Document d) {
        return new ExportRow(String.valueOf(d.get("_id")), instant(d.getDate("createdAt")), d.getString("userId"),
                d.getString("drawNo"), d.getString("betType") == null ? null : BetType.valueOf(d.getString("betType")),
                ((Number) d.get("lineCount")).intValue(), number(d.get("cost")),
                d.getString("status") == null ? null : TicketStatus.valueOf(d.getString("status")),
                number(d.get("payout")), instant(d.getDate("settledAt")));
    }

    private static Instant instant(Date date) {
        return date == null ? null : date.toInstant();
    }

    private static long number(Object value) {
        return value == null ? 0 : ((Number) value).longValue();
    }

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private static Query query(Filter filter) {
        return new Query(criteria(filter));
    }

    private static Criteria criteria(Filter filter) {
        List<Criteria> parts = new ArrayList<>();
        if (filter.userId() != null && !filter.userId().isBlank()) {
            parts.add(Criteria.where("userId").is(filter.userId()));
        }
        if (filter.drawNo() != null && !filter.drawNo().isBlank()) {
            parts.add(Criteria.where("drawNo").is(filter.drawNo().strip()));
        }
        if (filter.status() != null) {
            parts.add(Criteria.where("status").is(filter.status()));
        }
        if (filter.betType() != null) {
            parts.add(Criteria.where("betType").is(filter.betType()));
        }
        return parts.isEmpty() ? new Criteria() : new Criteria().andOperator(parts);
    }

    public Optional<Ticket> find(String ticketId) {
        return Optional.ofNullable(mongoTemplate.findById(ticketId, Ticket.class));
    }

    public PlayerTotals totals(String userId) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("userId").is(userId)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", null)
                        .append("tickets", new Document("$sum", 1))
                        .append("betAmount", new Document("$sum", "$cost"))
                        .append("payout", new Document("$sum", "$payout"))
                        .append("lastBetAt", new Document("$max", "$createdAt")))));
        Document d = mongoTemplate.aggregate(aggregation, Ticket.class, Document.class).getUniqueMappedResult();
        if (d == null) {
            return PlayerTotals.NONE;
        }
        Date last = d.getDate("lastBetAt");
        return new PlayerTotals(((Number) d.get("tickets")).longValue(), ((Number) d.get("betAmount")).longValue(),
                ((Number) d.get("payout")).longValue(), last == null ? null : last.toInstant());
    }
}
