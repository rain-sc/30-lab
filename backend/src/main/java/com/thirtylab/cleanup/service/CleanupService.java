package com.thirtylab.cleanup.service;

import com.thirtylab.account.service.UserService;
import com.thirtylab.betting.service.TicketArchiveService;
import com.thirtylab.cleanup.dto.DbUsage;
import com.thirtylab.cleanup.model.CleanupConfig;
import com.thirtylab.cleanup.model.CleanupRun;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.wallet.service.WalletArchiveService;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 資料清理：Atlas 免費版只有 512 MB，機器人每 5 分鐘下一輪注，注單和流水會一直長。
 *
 * <p>只清<b>機器人</b>、超過保留天數的資料（注單、下注 / 派彩流水），真人玩家的資料一筆都不動。
 * 刪之前各模組會先存每小時的摘要，儀表板、每日報表的數字不變（見 TicketArchiveService、WalletArchiveService）。
 *
 * <p>觸發：{@link com.thirtylab.cleanup.scheduler.CleanupScheduler} 每小時呼叫 {@link #autoCheck}，用量超過門檻才清；
 * 後台也可以按「立即清理」（{@link #startManual}，在背景跑，後台輪詢 {@link #isRunning}）。
 * 同一時間只會有一個清理在跑。
 */
@Slf4j
@Service
public class CleanupService {

    private final MongoTemplate mongoTemplate;
    private final UserService userService;
    private final TicketArchiveService ticketArchiveService;
    private final WalletArchiveService walletArchiveService;

    private final AtomicBoolean running = new AtomicBoolean();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cleanup");
        t.setDaemon(true);
        return t;
    });

    public CleanupService(MongoTemplate mongoTemplate, UserService userService,
                          TicketArchiveService ticketArchiveService, WalletArchiveService walletArchiveService) {
        this.mongoTemplate = mongoTemplate;
        this.userService = userService;
        this.ticketArchiveService = ticketArchiveService;
        this.walletArchiveService = walletArchiveService;
    }

    public record Preview(Instant cutoff, long tickets, long transactions) {
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }

    public CleanupConfig config() {
        CleanupConfig found = mongoTemplate.findById(CleanupConfig.ID, CleanupConfig.class);
        return found != null ? found : new CleanupConfig();
    }

    public CleanupConfig update(boolean autoEnabled, int retentionDays, int thresholdPercent, int quotaMb, String adminId) {
        Update update = new Update()
                .set("autoEnabled", autoEnabled)
                .set("retentionDays", Math.clamp(retentionDays, CleanupConfig.MIN_RETENTION_DAYS, CleanupConfig.MAX_RETENTION_DAYS))
                .set("thresholdPercent", Math.clamp(thresholdPercent, CleanupConfig.MIN_THRESHOLD, CleanupConfig.MAX_THRESHOLD))
                .set("quotaMb", Math.clamp(quotaMb, CleanupConfig.MIN_QUOTA_MB, CleanupConfig.MAX_QUOTA_MB))
                .set("updatedAt", Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .set("updatedBy", adminId);
        return mongoTemplate.findAndModify(idQuery(), update,
                FindAndModifyOptions.options().upsert(true).returnNew(true), CleanupConfig.class);
    }

    public boolean isRunning() {
        return running.get();
    }

    /** 清掉這個時間以前的資料：now - 保留天數，取到整點（摘要是一小時一筆，對齊整點最乾淨） */
    public static Instant cutoff(CleanupConfig config, Instant now) {
        return now.minus(Duration.ofDays(config.getRetentionDays())).truncatedTo(ChronoUnit.HOURS);
    }

    /** 現在清的話會刪幾筆 */
    public Preview preview(CleanupConfig config, Instant now) {
        Instant cutoff = cutoff(config, now);
        List<String> bots = userService.botIds();
        return new Preview(cutoff, ticketArchiveService.countPurgeable(bots, cutoff),
                walletArchiveService.countPurgeable(bots, cutoff));
    }

    public DbUsage usage(CleanupConfig config) {
        Document stats = mongoTemplate.executeCommand(new Document("dbStats", 1));
        long data = num(stats.get("dataSize"));
        long index = num(stats.get("indexSize"));
        long used = data + index;
        long quota = config.getQuotaMb() * 1024L * 1024L;
        double percent = Math.round(used * 1000.0 / quota) / 10.0;

        List<DbUsage.CollectionUsage> collections = new ArrayList<>();
        for (String name : mongoTemplate.getCollectionNames()) {
            collections.add(collectionUsage(name));
        }
        collections.sort(Comparator.comparing((DbUsage.CollectionUsage c) -> c.size() == null ? -1 : c.size() + c.indexSize()).reversed());
        return new DbUsage(data, index, num(stats.get("storageSize")), used, quota, percent, collections);
    }

    /** 每小時一次：開著自動清理、用量超過門檻、沒有別的清理在跑，才清 */
    public void autoCheck() {
        CleanupConfig config = config();
        if (!config.isAutoEnabled()) {
            return;
        }
        DbUsage usage = usage(config);
        if (usage.percent() < config.getThresholdPercent()) {
            return;
        }
        if (!running.compareAndSet(false, true)) {
            return;
        }
        log.info("資料庫用量 {}%，超過門檻 {}%，開始自動清理", usage.percent(), config.getThresholdPercent());
        try {
            execute(config, CleanupRun.Trigger.AUTO, null, usage.usedBytes());
        } finally {
            running.set(false);
        }
    }

    /** 後台按「立即清理」：在背景跑，馬上回傳；已經有清理在跑就丟 40907 */
    public void startManual(String adminUsername) {
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.CLEANUP_RUNNING);
        }
        try {
            worker.execute(() -> {
                try {
                    CleanupConfig config = config();
                    execute(config, CleanupRun.Trigger.MANUAL, adminUsername, usage(config).usedBytes());
                } catch (RuntimeException e) {
                    log.error("手動清理失敗", e);
                } finally {
                    running.set(false);
                }
            });
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    /** 同步執行（測試用）；已經有清理在跑就丟 40907 */
    public CleanupRun runNow(CleanupRun.Trigger trigger, String by) {
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.CLEANUP_RUNNING);
        }
        try {
            CleanupConfig config = config();
            return execute(config, trigger, by, usage(config).usedBytes());
        } finally {
            running.set(false);
        }
    }

    private CleanupRun execute(CleanupConfig config, CleanupRun.Trigger trigger, String by, long usedBefore) {
        Instant startedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant cutoff = cutoff(config, startedAt);
        List<String> bots = userService.botIds();
        long tickets = 0;
        long transactions = 0;
        String error = null;
        try {
            tickets = ticketArchiveService.purge(bots, cutoff);
            transactions = walletArchiveService.purge(bots, cutoff);
        } catch (RuntimeException e) {
            // 已經清掉的部分摘要都存好了，不用回復；記下錯誤，下次再接著清
            log.error("資料清理失敗", e);
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        long usedAfter = usage(config).usedBytes();
        CleanupRun run = new CleanupRun(startedAt, Instant.now().truncatedTo(ChronoUnit.MILLIS), trigger, cutoff,
                tickets, transactions, usedBefore, usedAfter, error, by);
        mongoTemplate.upsert(idQuery(), new Update().set("lastRun", run), CleanupConfig.class);
        log.info("資料清理（{}）：刪了 {} 張注單、{} 筆流水，用量 {} → {} bytes", trigger, tickets, transactions, usedBefore, usedAfter);
        return run;
    }

    private DbUsage.CollectionUsage collectionUsage(String name) {
        long count = mongoTemplate.getCollection(name).estimatedDocumentCount();
        try {
            Document stats = mongoTemplate.getCollection(name)
                    .aggregate(List.of(new Document("$collStats", new Document("storageStats", new Document()))))
                    .first();
            Document storage = stats == null ? null : stats.get("storageStats", Document.class);
            if (storage != null) {
                return new DbUsage.CollectionUsage(name, count, num(storage.get("size")), num(storage.get("totalIndexSize")));
            }
        } catch (RuntimeException e) {
            // 有些環境不給查 $collStats（權限）；只回筆數
            log.debug("查不到 {} 的大小", name, e);
        }
        return new DbUsage.CollectionUsage(name, count, null, null);
    }

    private static Query idQuery() {
        return Query.query(Criteria.where("_id").is(CleanupConfig.ID));
    }

    private static long num(Object value) {
        return value instanceof Number n ? n.longValue() : 0;
    }
}
