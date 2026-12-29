package com.thirtylab.bots.scheduler;

import com.thirtylab.account.service.AuthService;
import com.thirtylab.bots.model.BotConfig;
import com.thirtylab.bots.service.BotEngine;
import com.thirtylab.bots.service.BotService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 每秒讓機器人跑一次（讀資料庫裡的開關和數量）。
 *
 * <p>用自己的執行緒，不用 @Scheduled：@Scheduled 共用的 2 條執行緒是給開獎、結算的，機器人一次下幾十注不能卡住它們。
 * 跟開獎、結算一樣，app.scheduling.enabled=false（測試）時不啟動。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class BotRunner {

    private final BotService botService;
    private final BotEngine engine;
    private final AuthService authService;
    private ScheduledExecutorService executor;

    @PostConstruct
    void start() {
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "bots");
            t.setDaemon(true);
            return t;
        });
        // 舊腳本建的 bot_001… 標成機器人（報表才排除得掉）；跑一次就好，之後新建的都會直接標
        executor.execute(() -> {
            try {
                long marked = authService.markLegacyBots();
                if (marked > 0) {
                    log.info("把 {} 個舊的機器人帳號標成 bot", marked);
                }
            } catch (RuntimeException e) {
                log.warn("標記舊的機器人帳號失敗", e);
            }
        });
        // 等 5 秒再開始：讓開獎的對帳先跑，期數資料先建好
        executor.scheduleWithFixedDelay(this::tick, 5, 1, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }

    private void tick() {
        try {
            BotConfig config = botService.config();
            engine.tick(Instant.now().truncatedTo(ChronoUnit.MILLIS), config.isEnabled(), config.getCount());
        } catch (RuntimeException e) {
            // 例外不能往外丟：scheduleWithFixedDelay 遇到例外會停掉之後的排程
            log.error("機器人執行失敗", e);
        }
    }
}
