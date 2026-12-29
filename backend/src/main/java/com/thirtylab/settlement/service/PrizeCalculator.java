package com.thirtylab.settlement.service;

import com.thirtylab.betting.model.LineResult;
import com.thirtylab.betting.model.PrizeTier;
import com.thirtylab.settings.model.PrizeTable;

import java.util.List;

/**
 * 判獎、算獎金。獎金表依「那一期」的遊戲設定版本傳進來（DrawService.settingsFor），所以不是 Spring bean：
 * 結算時 new PrizeCalculator(那一期的 prizes)。
 */
public class PrizeCalculator {

    private final PrizeTable prizes;

    public PrizeCalculator(PrizeTable prizes) {
        this.prizes = prizes;
    }

    public LineResult judge(List<Integer> line, List<Integer> numbers, int specialNumber, long jackpotShare){
        int matched = (int) line.stream().filter(numbers::contains).count();
        boolean specialHit = line.contains(specialNumber);
        PrizeTier tier = PrizeTier.of(matched, specialHit);
        return new LineResult(matched,specialHit,tier,prizeOf(tier,jackpotShare));
    }

    public long jackpotPool(long previousRollover, long turnover){
        long contribution = turnover * prizes.jackpotRatePercent() / 100;
        return Math.max(prizes.jackpotFloor(), previousRollover + contribution);
    }

    // 固定獎金；頭獎是彩池平分，沒有固定金額，回傳 null
    public Long fixedPrize(PrizeTier tier){
        return tier == PrizeTier.FIRST ? null : prizeOf(tier, 0);
    }

    private long prizeOf(PrizeTier tier, long jackpotShare){
        if(tier == null){
            return 0;
        }
        return switch(tier){
            case FIRST -> jackpotShare;
            case SECOND -> prizes.second();
            case THIRD -> prizes.third();
            case FOURTH -> prizes.fourth();
            case FIFTH -> prizes.fifth();
            case SIXTH -> prizes.sixth();
            case SEVENTH -> prizes.seventh();
        };
    }
}
