package com.thirtylab.draw.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawOverride;
import com.thirtylab.rules.dto.DrawWeightRule;
import com.thirtylab.rules.service.GameRulesService;
import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.Bonuses;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.service.GameSettingsService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 開獎權重（線上可以調，公開）和指定號碼（只有本機 / 測試）。
 * 測試環境是 49 球，app.draw.manual-numbers-enabled 從 application.properties 繼承 true。
 * 期數用 2030 年的時間，不會跟其他測試的期撞到。
 */
@SpringBootTest
@ActiveProfiles("test")
class DrawWeightsIntegrationTest {

    private static final Instant OPEN = Instant.parse("2030-01-01T00:00:30Z");

    @Autowired private DrawService drawService;
    @Autowired private DrawOverrideService overrideService;
    @Autowired private GameSettingsService settingsService;
    @Autowired private GameRulesService rulesService;
    @Autowired private GameProperties gameProperties;
    @Autowired private MongoTemplate mongoTemplate;

    @BeforeEach
    @AfterEach
    void clean() {
        mongoTemplate.remove(new Query(), GameSettings.class);
        mongoTemplate.remove(new Query(), Draw.class);
        mongoTemplate.remove(new Query(), DrawOverride.class);
        settingsService.evictCache();
    }

    /** 只有號碼 1～7 的權重大於 0：開出來的 7 個球一定剛好是 1～7 */
    private List<Integer> onlyOneToSeven() {
        List<Integer> w = new ArrayList<>(Collections.nCopies(gameProperties.maxNumber(), 0));
        for (int i = 0; i < 7; i++) {
            w.set(i, 10 + i * 10);
        }
        return w;
    }

    @Test
    void weightsAreValidatedAndEqualWeightsMeanUniform() {
        int max = gameProperties.maxNumber();
        assertInvalid(List.of(1, 2, 3));                                              // 長度不對
        assertInvalid(withValue(max, 101));                                           // 超過 100
        List<Integer> sixPositive = new ArrayList<>(Collections.nCopies(max, 0));
        IntStream.range(0, 6).forEach(i -> sixPositive.set(i, 5));
        assertInvalid(sixPositive);                                                    // 不到 7 個大於 0

        assertThat(settingsService.updateDrawWeights(withValue(max, 30), "a1").getDrawWeights()).isNull();
        assertThat(settingsService.updateDrawWeights(onlyOneToSeven(), "a1").getDrawWeights()).isEqualTo(onlyOneToSeven());
        // 改獎金不會洗掉權重
        GameSettings latest = settingsService.current();
        GameSettings next = settingsService.update(latest.getPrizes(), new BettingLimits(20, 8, 100), new Bonuses(5_000, 500), "a1");
        assertThat(next.getDrawWeights()).isEqualTo(onlyOneToSeven());
        assertThat(settingsService.updateDrawWeights(null, "a1").getDrawWeights()).isNull();
    }

    @Test
    void drawUsesTheWeightsOfItsOwnVersion() {
        settingsService.updateDrawWeights(onlyOneToSeven(), "a1");
        Draw draw = openAndDraw();

        Set<Integer> all = new HashSet<>(draw.getNumbers());
        all.add(draw.getSpecialNumber());
        assertThat(all).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7);
        assertThat(draw.getManualNumbers()).isNull();
    }

    @Test
    void overrideWinsOverWeightsAndIsMarked() {
        settingsService.updateDrawWeights(onlyOneToSeven(), "a1");
        String drawNo = drawService.slotAt(OPEN).drawNo();
        overrideService.set(drawNo, List.of(40, 12, 33, 8, 21, 49), 2, "a1");
        assertThat(overrideService.pending()).extracting(DrawOverride::getDrawNo).containsExactly(drawNo);

        Draw draw = openAndDraw();

        assertThat(draw.getNumbers()).containsExactly(8, 12, 21, 33, 40, 49);
        assertThat(draw.getSpecialNumber()).isEqualTo(2);
        assertThat(draw.getManualNumbers()).isTrue();
        assertThat(overrideService.pending()).isEmpty();
        // 開過獎就不能再指定
        assertThatThrownBy(() -> overrideService.set(drawNo, List.of(1, 2, 3, 4, 5, 6), 7, "a1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BETTING_CLOSED);
    }

    @Test
    void overrideRejectsBadNumbers() {
        String drawNo = drawService.slotAt(OPEN).drawNo();
        for (List<Integer> bad : List.of(List.of(1, 2, 3, 4, 5, 5), List.of(1, 2, 3, 4, 5, 50), List.of(1, 2, 3, 4, 5))) {
            assertThatThrownBy(() -> overrideService.set(drawNo, bad, 7, "a1"))
                    .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        }
        // 特別號碼跟正碼重複、期號格式不對
        assertThatThrownBy(() -> overrideService.set(drawNo, List.of(1, 2, 3, 4, 5, 6), 6, "a1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        assertThatThrownBy(() -> overrideService.set("next", List.of(1, 2, 3, 4, 5, 6), 7, "a1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
        assertThat(overrideService.delete(drawNo)).isFalse();
    }

    @Test
    void rulesPublishTheWeightsAndChances() {
        assertThat(rulesService.rules().drawWeights()).isNull();

        settingsService.updateDrawWeights(onlyOneToSeven(), "a1");
        List<DrawWeightRule> weights = rulesService.rules().drawWeights();

        assertThat(weights).hasSize(gameProperties.maxNumber());
        assertThat(weights.get(0)).extracting(DrawWeightRule::number, DrawWeightRule::weight).containsExactly(1, 10);
        assertThat(weights.get(10).mainChance()).isZero();
        // 7 個球裡 6 個是正碼：機率加起來是 6；權重最高的 7 號最常開成正碼（但不是一定，可能是特別號碼）
        assertThat(weights.stream().mapToDouble(DrawWeightRule::mainChance).sum()).isCloseTo(6.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(weights.get(6).mainChance()).isGreaterThan(weights.get(0).mainChance()).isLessThan(1.0);
    }

    private Draw openAndDraw() {
        drawService.tick(OPEN);
        DrawSlot slot = drawService.slotAt(OPEN);
        drawService.tick(slot.drawAt());
        return drawService.find(slot.drawNo()).orElseThrow();
    }

    private void assertInvalid(List<Integer> weights) {
        assertThatThrownBy(() -> settingsService.updateDrawWeights(weights, "a1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.SETTINGS_INVALID);
    }

    private static List<Integer> withValue(int size, int value) {
        return new ArrayList<>(Collections.nCopies(size, value));
    }
}
