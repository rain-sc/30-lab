package com.thirtylab.betting.service;

import com.thirtylab.betting.model.BetType;
import com.thirtylab.betting.model.TicketStatus;
import com.thirtylab.common.Limited;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 匯出只取需要的欄位（不載入 lines / results），注數由資料庫算 */
@SpringBootTest
@ActiveProfiles("test")
class TicketQueryServiceExportIntegrationTest {

    private static final Instant T1 = Instant.parse("2026-12-30T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-12-30T11:00:00Z");
    private static final Instant T3 = Instant.parse("2026-12-30T12:00:00Z");

    @Autowired
    private TicketQueryService ticketQueryService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.getCollection("tickets").deleteMany(new Document());
        ticket("t1", "u1", "SINGLE", 1, "PENDING", T1, null);
        ticket("t2", "u1", "MULTIPLE", 28, "PAID", T2, T3);
        ticket("t3", "u2", "BANKER", 5, "LOST", T3, T3);
    }

    @Test
    void exportsNewestFirstWithLineCount() {
        Limited<TicketQueryService.ExportRow> result =
                ticketQueryService.export(new TicketQueryService.Filter(null, null, null, null), 10);

        assertThat(result.total()).isEqualTo(3);
        assertThat(result.rows()).extracting(TicketQueryService.ExportRow::id).containsExactly("t3", "t2", "t1");
        TicketQueryService.ExportRow multiple = result.rows().get(1);
        assertThat(multiple.lineCount()).isEqualTo(28);
        assertThat(multiple.betType()).isEqualTo(BetType.MULTIPLE);
        assertThat(multiple.status()).isEqualTo(TicketStatus.PAID);
        assertThat(multiple.cost()).isEqualTo(280);
        assertThat(multiple.payout()).isEqualTo(500);
        assertThat(multiple.createdAt()).isEqualTo(T2);
        assertThat(multiple.settledAt()).isEqualTo(T3);
        assertThat(result.rows().get(2).settledAt()).isNull();
    }

    @Test
    void appliesFilterAndLimit() {
        Limited<TicketQueryService.ExportRow> byUser =
                ticketQueryService.export(new TicketQueryService.Filter("u1", null, null, BetType.MULTIPLE), 10);
        assertThat(byUser.rows()).extracting(TicketQueryService.ExportRow::id).containsExactly("t2");

        Limited<TicketQueryService.ExportRow> limited =
                ticketQueryService.export(new TicketQueryService.Filter(null, null, TicketStatus.LOST, null), 10);
        assertThat(limited.rows()).extracting(TicketQueryService.ExportRow::id).containsExactly("t3");

        Limited<TicketQueryService.ExportRow> truncated =
                ticketQueryService.export(new TicketQueryService.Filter(null, null, null, null), 2);
        assertThat(truncated.total()).isEqualTo(3);
        assertThat(truncated.rows()).hasSize(2);
    }

    private void ticket(String id, String userId, String betType, int lines, String status, Instant createdAt, Instant settledAt) {
        List<List<Integer>> lineList = new ArrayList<>();
        for (int i = 0; i < lines; i++) {
            lineList.add(List.of(1, 2, 3, 4, 5, 6));
        }
        mongoTemplate.getCollection("tickets").insertOne(new Document("_id", id)
                .append("userId", userId)
                .append("drawNo", "20261230-0001")
                .append("betType", betType)
                .append("lines", lineList)
                .append("cost", (long) lines * 10)
                .append("status", status)
                .append("payout", "PAID".equals(status) ? 500L : 0L)
                .append("idempotencyKey", id)
                .append("createdAt", Date.from(createdAt))
                .append("settledAt", settledAt == null ? null : Date.from(settledAt)));
    }
}
