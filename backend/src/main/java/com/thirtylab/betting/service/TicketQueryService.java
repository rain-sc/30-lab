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

    /** 匯出：跟 search 一樣的條件和順序，最多 limit 筆 */
    public Limited<Ticket> export(Filter filter, int limit) {
        Query query = query(filter);
        long total = mongoTemplate.count(query, Ticket.class);
        return new Limited<>(mongoTemplate.find(query.with(NEWEST_FIRST).limit(limit), Ticket.class), total);
    }

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt");

    private static Query query(Filter filter) {
        Query query = new Query();
        if (filter.userId() != null && !filter.userId().isBlank()) {
            query.addCriteria(Criteria.where("userId").is(filter.userId()));
        }
        if (filter.drawNo() != null && !filter.drawNo().isBlank()) {
            query.addCriteria(Criteria.where("drawNo").is(filter.drawNo().strip()));
        }
        if (filter.status() != null) {
            query.addCriteria(Criteria.where("status").is(filter.status()));
        }
        if (filter.betType() != null) {
            query.addCriteria(Criteria.where("betType").is(filter.betType()));
        }
        return query;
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
