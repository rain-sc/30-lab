package com.thirtylab.cleanup.scheduler;

import com.thirtylab.cleanup.service.CleanupService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 每小時檢查一次資料庫用量，超過門檻就清理（見 {@link CleanupService#autoCheck}）。
 *
 * <p>跟 BotRunner 一樣用自己的執行緒：清理可能要跑一陣子，不能卡住 @Scheduled 給開獎、結算用的執行緒。
 * app.scheduling.enabled=false（測試）時不啟動。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CleanupScheduler {

    private final CleanupService cleanupService;
    private ScheduledExecutorService executor;

    @PostConstruct
    void start() {
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cleanup-check");
            t.setDaemon(true);
            return t;
        });
        // 啟動 3 分鐘後第一次檢查（Render 免費版常常剛睡醒，先讓開獎、結算追上進度）
        executor.scheduleWithFixedDelay(this::check, 3, 60, TimeUnit.MINUTES);
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }

    private void check() {
        try {
            cleanupService.autoCheck();
        } catch (RuntimeException e) {
            log.error("檢查資料庫用量失敗", e);
        }
    }
}
