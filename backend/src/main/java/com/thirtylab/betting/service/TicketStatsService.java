package com.thirtylab.betting.service;

import com.thirtylab.betting.dto.DrawTicketStat;
import com.thirtylab.betting.dto.TicketStats;
import com.thirtylab.betting.dto.TicketStats.BetTypeStat;
import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.Ticket;
import com.thirtylab.common.MongoDates;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 注單的統計（給後台儀表板、期數監控） */
@Service
@RequiredArgsConstructor
public class TicketStatsService {

    /** 一張注單的注數：lines 陣列的長度 */
    private static final Document LINE_COUNT = new Document("$size", "$lines");

    private final MongoTemplate mongoTemplate;

    public record DailyTickets(String date, long tickets, long lines, long bettors) {
    }

    /** [from, to) 之間下的注單（依下注時間） */
    public TicketStats stats(Instant from, Instant to) {
        return stats(from, to, List.of());
    }

    /** excludeUserIds：不算這些人的注單（報表排除機器人） */
    public TicketStats stats(Instant from, Instant to, Collection<String> excludeUserIds) {
        Criteria range = range(from, to, excludeUserIds);
        Map<BetType, BetTypeStat> byType = betTypeStats(range);
        long tickets = byType.values().stream().mapToLong(BetTypeStat::tickets).sum();
        long lines = byType.values().stream().mapToLong(BetTypeStat::lines).sum();
        return new TicketStats(tickets, lines, countBettors(range), List.copyOf(byType.values()));
    }

    /** 某一期各玩法的統計 */
    public List<BetTypeStat> betTypeStatsOfDraw(String drawNo) {
        return List.copyOf(betTypeStats(Criteria.where("drawNo").is(drawNo)).values());
    }

    /** 每天（依 zone 的日期）的注單數、下注人數；沒有資料的天不會出現 */
    public List<DailyTickets> daily(Instant from, Instant to, ZoneId zone) {
        return daily(from, to, zone, List.of());
    }

    public List<DailyTickets> daily(Instant from, Instant to, ZoneId zone, Collection<String> excludeUserIds) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(range(from, to, excludeUserIds)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", MongoDates.dayOf("$createdAt", zone))
                        .append("tickets", new Document("$sum", 1))
                        .append("lines", new Document("$sum", LINE_COUNT))
                        .append("users", new Document("$addToSet", "$userId")))),
                Aggregation.stage(new Document("$project", new Document()
                        .append("tickets", 1)
                        .append("lines", 1)
                        .append("bettors", new Document("$size", "$users")))));

        return mongoTemplate.aggregate(aggregation, Ticket.class, Document.class).getMappedResults().stream()
                .map(d -> new DailyTickets(d.getString("_id"), num(d, "tickets"), num(d, "lines"), num(d, "bettors")))
                .toList();
    }

    /** 這幾期各自的注單加總；沒有人下注的期也會有一筆 0 */
    public Map<String, DrawTicketStat> statsByDraw(Collection<String> drawNos) {
        Map<String, DrawTicketStat> result = new HashMap<>();
        drawNos.forEach(no -> result.put(no, DrawTicketStat.empty(no)));
        if (drawNos.isEmpty()) {
            return result;
        }
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("drawNo").in(drawNos)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", "$drawNo")
                        .append("tickets", new Document("$sum", 1))
                        .append("lines", new Document("$sum", LINE_COUNT))
                        .append("betAmount", new Document("$sum", "$cost"))
                        .append("payout", new Document("$sum", "$payout")))));
        for (Document d : mongoTemplate.aggregate(aggregation, Ticket.class, Document.class)) {
            String no = d.getString("_id");
            result.put(no, new DrawTicketStat(no, num(d, "tickets"), num(d, "lines"), num(d, "betAmount"), num(d, "payout")));
        }
        return result;
    }

    private Map<BetType, BetTypeStat> betTypeStats(Criteria criteria) {
        Map<BetType, BetTypeStat> byType = new EnumMap<>(BetType.class);
        Arrays.stream(BetType.values()).forEach(t -> byType.put(t, new BetTypeStat(t, 0, 0, 0)));

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", "$betType")
                        .append("tickets", new Document("$sum", 1))
                        .append("lines", new Document("$sum", LINE_COUNT))
                        .append("amount", new Document("$sum", "$cost")))));
        for (Document d : mongoTemplate.aggregate(aggregation, Ticket.class, Document.class)) {
            BetType type = BetType.valueOf(d.getString("_id"));
            byType.put(type, new BetTypeStat(type, num(d, "tickets"), num(d, "lines"), num(d, "amount")));
        }
        return byType;
    }

    private long countBettors(Criteria criteria) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group("userId"),
                Aggregation.count().as("count"));
        Document d = mongoTemplate.aggregate(aggregation, Ticket.class, Document.class).getUniqueMappedResult();
        return d == null ? 0 : num(d, "count");
    }

    private static Criteria range(Instant from, Instant to, Collection<String> excludeUserIds) {
        Criteria c = Criteria.where("createdAt").gte(from).lt(to);
        return excludeUserIds.isEmpty() ? c : c.and("userId").nin(excludeUserIds);
    }

    private static long num(Document d, String key) {
        Object value = d.get(key);
        return value instanceof Number n ? n.longValue() : 0;
    }
}
