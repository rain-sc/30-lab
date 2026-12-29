package com.thirtylab.draw.service;

import com.thirtylab.admin.controller.AdminDrawOverrideController;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawOverride;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.service.GameSettingsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 線上的設定（app.draw.manual-numbers-enabled=false）：後台 API 不存在，資料庫裡就算有指定也不會用 */
@SpringBootTest(properties = "app.draw.manual-numbers-enabled=false")
@ActiveProfiles("test")
class DrawOverrideDisabledIntegrationTest {

    private static final Instant OPEN = Instant.parse("2030-02-01T00:00:30Z");

    @Autowired private ApplicationContext context;
    @Autowired private DrawService drawService;
    @Autowired private DrawOverrideService overrideService;
    @Autowired private GameSettingsService settingsService;
    @Autowired private MongoTemplate mongoTemplate;

    @BeforeEach
    @AfterEach
    void clean() {
        mongoTemplate.remove(new Query(), GameSettings.class);
        mongoTemplate.remove(new Query(), Draw.class);
        mongoTemplate.remove(new Query(), DrawOverride.class);
        settingsService.evictCache();
    }

    @Test
    void controllerDoesNotExistAndServiceRefuses() {
        assertThat(context.getBeansOfType(AdminDrawOverrideController.class)).isEmpty();
        assertThat(overrideService.isEnabled()).isFalse();
        assertThatThrownBy(() -> overrideService.set(drawService.slotAt(OPEN).drawNo(), List.of(1, 2, 3, 4, 5, 6), 7, "a1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void anOverrideInTheDatabaseIsIgnored() {
        // 直接寫進資料庫（例如從本機匯過去的資料）：開獎還是照常隨機
        String drawNo = drawService.slotAt(OPEN).drawNo();
        DrawOverride o = new DrawOverride();
        o.setDrawNo(drawNo);
        o.setNumbers(List.of(1, 2, 3, 4, 5, 6));
        o.setSpecialNumber(7);
        mongoTemplate.save(o);

        drawService.tick(OPEN);
        drawService.tick(drawService.slotAt(OPEN).drawAt());
        Draw draw = drawService.find(drawNo).orElseThrow();

        assertThat(draw.getManualNumbers()).isNull();
        assertThat(draw.getNumbers()).hasSize(6);
    }
}
