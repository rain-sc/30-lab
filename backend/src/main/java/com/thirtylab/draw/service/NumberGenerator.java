package com.thirtylab.draw.service;

import com.thirtylab.config.GameProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 開獎號碼：6 個正碼 + 1 個特別號碼，都不重複。
 *
 * <p>沒有權重（null）時等機率：SecureRandom 洗牌取前 7 個。
 * 有權重時（後台的「開獎權重」，見 GameSettings.drawWeights）依權重一個一個抽、抽過的拿掉再抽下一個，
 * 前 6 個是正碼、第 7 個是特別號碼。權重 0 的號碼不會開出。
 */
@Component
@RequiredArgsConstructor
public class NumberGenerator {

    static final int MAIN = 6;
    /** 估算每個號碼開成正碼的機率：模擬幾次（固定種子，同一組權重每次算出來一樣） */
    static final int SIMULATIONS = 200_000;

    private final GameProperties gameProperties;

    private final SecureRandom random = new SecureRandom();
    private final Map<List<Integer>, List<Double>> chanceCache = new ConcurrentHashMap<>();

    public DrawnNumbers draw() {
        return draw(null);
    }

    public DrawnNumbers draw(List<Integer> weights) {
        List<Integer> picked = pick(weights, random);
        return new DrawnNumbers(List.copyOf(picked.subList(0, MAIN)), picked.get(MAIN));
    }

    /**
     * 每個號碼被開成正碼的機率（index 0 是號碼 1）。等機率時剛好是 6 / 球數；
     * 有權重時沒有簡單的公式（不放回地依權重抽），用固定種子模擬估算，同一組權重只算一次。
     */
    public List<Double> mainChances(List<Integer> weights) {
        int maxNumber = gameProperties.maxNumber();
        if (weights == null) {
            return Collections.nCopies(maxNumber, (double) MAIN / maxNumber);
        }
        return chanceCache.computeIfAbsent(List.copyOf(weights), w -> {
            Random rng = new Random(42);
            long[] hits = new long[maxNumber];
            for (int i = 0; i < SIMULATIONS; i++) {
                for (int n : pick(w, rng).subList(0, MAIN)) {
                    hits[n - 1]++;
                }
            }
            // 權重一樣的號碼機率一定一樣：同一個權重的取平均，消掉模擬的隨機誤差（不然 14.3%、14.5% 會讓人以為不一樣）
            Map<Integer, long[]> byWeight = new java.util.HashMap<>();   // 權重 → { 命中次數總和, 號碼數 }
            for (int i = 0; i < maxNumber; i++) {
                long[] acc = byWeight.computeIfAbsent(w.get(i), k -> new long[2]);
                acc[0] += hits[i];
                acc[1]++;
            }
            List<Double> chances = new ArrayList<>(maxNumber);
            for (int i = 0; i < maxNumber; i++) {
                long[] acc = byWeight.get(w.get(i));
                chances.add(Math.round(acc[0] * 10000.0 / acc[1] / SIMULATIONS) / 10000.0);
            }
            return List.copyOf(chances);
        });
    }

    /** 抽 7 個不重複的號碼（照抽出的順序） */
    private List<Integer> pick(List<Integer> weights, Random rng) {
        int maxNumber = gameProperties.maxNumber();
        if (weights == null) {
            List<Integer> pool = new ArrayList<>(maxNumber);
            for (int n = 1; n <= maxNumber; n++) {
                pool.add(n);
            }
            Collections.shuffle(pool, rng);
            return pool.subList(0, MAIN + 1);
        }
        int[] w = weights.stream().mapToInt(Integer::intValue).toArray();
        long total = 0;
        for (int x : w) {
            total += x;
        }
        List<Integer> picked = new ArrayList<>(MAIN + 1);
        for (int k = 0; k <= MAIN; k++) {
            long r = (long) (rng.nextDouble() * total);
            int i = 0;
            while (r >= w[i]) {
                r -= w[i];
                i++;
            }
            picked.add(i + 1);
            total -= w[i];
            w[i] = 0;   // 抽過的拿掉
        }
        return picked;
    }
}
