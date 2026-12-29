package com.thirtylab.draw.service;

import com.thirtylab.config.GameProperties;
import org.junit.jupiter.api.RepeatedTest;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class NumberGeneratorTest {

    private static final int MAX_NUMBER = 30;

    private final NumberGenerator generator = new NumberGenerator(
            new GameProperties(Duration.ofMinutes(5), Duration.ofSeconds(15), 10, MAX_NUMBER));

    @RepeatedTest(1000)
    void drawsSevenDistinctNumbersInRange() {
        DrawnNumbers result = generator.draw();

        assertThat(result.numbers()).hasSize(6).allMatch(n -> n >= 1 && n <= MAX_NUMBER);
        assertThat(result.specialNumber()).isBetween(1, MAX_NUMBER);

        Set<Integer> all = new HashSet<>(result.numbers());
        all.add(result.specialNumber());
        assertThat(all).hasSize(7);
    }

    @RepeatedTest(200)
    void zeroWeightNumbersAreNeverDrawn() {
        // 只有 1～7 有權重：7 個球一定是 1～7，而且不重複
        java.util.List<Integer> weights = new java.util.ArrayList<>(java.util.Collections.nCopies(MAX_NUMBER, 0));
        for (int i = 0; i < 7; i++) {
            weights.set(i, i + 1);
        }
        DrawnNumbers result = generator.draw(weights);
        Set<Integer> all = new HashSet<>(result.numbers());
        all.add(result.specialNumber());
        assertThat(all).containsExactlyInAnyOrder(1, 2, 3, 4, 5, 6, 7);
    }

    @org.junit.jupiter.api.Test
    void mainChancesAreUniformWithoutWeightsAndFavourHeavyNumbers() {
        assertThat(generator.mainChances(null)).hasSize(MAX_NUMBER).allMatch(c -> c == 0.2);

        java.util.List<Integer> weights = new java.util.ArrayList<>(java.util.Collections.nCopies(MAX_NUMBER, 10));
        weights.set(0, 100);   // 1 號的權重是別人的 10 倍
        java.util.List<Double> chances = generator.mainChances(weights);
        assertThat(chances.get(0)).isGreaterThan(0.6);
        assertThat(chances.get(1)).isLessThan(0.2);
        // 權重一樣的號碼（2～30 號都是 10）顯示的機率完全一樣，不會有模擬的誤差
        assertThat(chances.subList(1, MAX_NUMBER)).containsOnly(chances.get(1));
        assertThat(chances.stream().mapToDouble(Double::doubleValue).sum()).isCloseTo(6.0, org.assertj.core.data.Offset.offset(0.01));
        assertThat(generator.mainChances(weights)).isSameAs(chances);   // 同一組權重只算一次
    }
}
