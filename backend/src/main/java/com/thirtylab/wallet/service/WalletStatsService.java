package com.thirtylab.wallet.service;

import static com.thirtylab.common.MongoDates.dayOf;

import com.thirtylab.wallet.dto.DailyAmount;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.model.WalletTransactionType;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 積分流水的統計（給後台儀表板）。金額照流水原本的正負：BET 是負數、PAYOUT / 獎勵是正數。
 * 用到索引 type_createdAt。
 *
 * <p>清理過的舊流水（只有機器人的下注、派彩，見 {@link WalletArchiveService}）從摘要加回來；
 * 摘要只有機器人的資料，excludeUserIds 不是空的（= 排除機器人）時不加。
 */
@Service
@RequiredArgsConstructor
public class WalletStatsService {

    private final MongoTemplate mongoTemplate;
    private final WalletArchiveService archiveService;

    /** [from, to) 之間各種流水的加總；沒有的種類是 0 */
    public Map<WalletTransactionType, Long> sumByType(Instant from, Instant to) {
        return sumByType(from, to, List.of());
    }

    /** excludeUserIds：不算這些人的流水（報表排除機器人） */
    public Map<WalletTransactionType, Long> sumByType(Instant from, Instant to, Collection<String> excludeUserIds) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(range(from, to, excludeUserIds)),
                Aggregation.group("type").sum("amount").as("amount"));

        Map<WalletTransactionType, Long> sums = new EnumMap<>(WalletTransactionType.class);
        for (WalletTransactionType type : WalletTransactionType.values()) {
            sums.put(type, 0L);
        }
        for (Document d : mongoTemplate.aggregate(aggregation, WalletTransaction.class, Document.class)) {
            sums.put(WalletTransactionType.valueOf(d.getString("_id")), ((Number) d.get("amount")).longValue());
        }
        if (excludeUserIds.isEmpty()) {
            for (Document r : archiveService.rollups(from, to)) {
                Document amounts = r.get("amounts", Document.class);
                amounts.forEach((type, amount) ->
                        sums.merge(WalletTransactionType.valueOf(type), ((Number) amount).longValue(), Long::sum));
            }
        }
        return sums;
    }

    /** [from, to) 之間每天（依 zone 的日期，yyyy-MM-dd）、每種流水的加總；沒有資料的天不會出現 */
    public List<DailyAmount> dailySumsByType(Instant from, Instant to, ZoneId zone) {
        return dailySumsByType(from, to, zone, List.of());
    }

    public List<DailyAmount> dailySumsByType(Instant from, Instant to, ZoneId zone, Collection<String> excludeUserIds) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(range(from, to, excludeUserIds)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", new Document()
                                .append("date", dayOf("$createdAt", zone))
                                .append("type", "$type"))
                        .append("amount", new Document("$sum", "$amount")))));

        // key：日期 + 種類；同一天同一種可能同時有流水和摘要，要加在一起（呼叫的地方是用 put 放進 Map 的）
        Map<String, DailyAmount> merged = new LinkedHashMap<>();
        for (Document d : mongoTemplate.aggregate(aggregation, WalletTransaction.class, Document.class)) {
            Document id = d.get("_id", Document.class);
            add(merged, id.getString("date"), WalletTransactionType.valueOf(id.getString("type")), ((Number) d.get("amount")).longValue());
        }
        if (excludeUserIds.isEmpty()) {
            for (Document r : archiveService.rollups(from, to)) {
                String date = LocalDate.ofInstant(r.getDate("hour").toInstant(), zone).toString();
                r.get("amounts", Document.class).forEach((type, amount) ->
                        add(merged, date, WalletTransactionType.valueOf(type), ((Number) amount).longValue()));
            }
        }
        return List.copyOf(merged.values());
    }

    private static void add(Map<String, DailyAmount> merged, String date, WalletTransactionType type, long amount) {
        merged.merge(date + "|" + type, new DailyAmount(date, type, amount),
                (a, b) -> new DailyAmount(date, type, a.amount() + b.amount()));
    }

    private static Criteria range(Instant from, Instant to, Collection<String> excludeUserIds) {
        Criteria c = Criteria.where("createdAt").gte(from).lt(to);
        return excludeUserIds.isEmpty() ? c : c.and("userId").nin(excludeUserIds);
    }
}
