package com.thirtylab.rules.service;

import com.thirtylab.betting.model.PrizeTier;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.service.DrawService;
import com.thirtylab.draw.service.NumberGenerator;
import com.thirtylab.rules.dto.DrawWeightRule;
import com.thirtylab.rules.dto.GameRulesResponse;
import com.thirtylab.rules.dto.JackpotRule;
import com.thirtylab.rules.dto.PrizeRule;
import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.model.PrizeTable;
import com.thirtylab.settings.service.GameSettingsService;
import com.thirtylab.settlement.service.PrizeCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GameRulesService {

    static final int PICK_COUNT = 6;

    private final GameProperties gameProperties;
    private final DrawService drawService;
    private final GameSettingsService settingsService;
    private final NumberGenerator numberGenerator;

    /**
     * 玩家現在下注適用的規則：獎金、下注上限照「目前這一期」的設定版本（後台改了，下一期開放時這裡才會變）；
     * 獎勵照最新的設定（立刻生效）。
     */
    public GameRulesResponse rules() {
        String drawNo = drawService.slotAt(Instant.now()).drawNo();
        return rules(drawService.settingsFor(drawNo), settingsService.current());
    }

    /** drawSettings：這一期的版本（獎金、下注上限）；latest：最新的版本（獎勵） */
    GameRulesResponse rules(GameSettings drawSettings, GameSettings latest) {
        PrizeTable prizeTable = drawSettings.getPrizes();
        BettingLimits limits = drawSettings.getBetting();
        PrizeCalculator prizeCalculator = new PrizeCalculator(prizeTable);
        List<PrizeRule> prizes = Arrays.stream(PrizeTier.values())
                .map(tier -> new PrizeRule(tier, tier.matched(), tier.specialHit(),
                        prizeCalculator.fixedPrize(tier), winningCombinations(tier)))
                .toList();
        int maxNumber = gameProperties.maxNumber();
        return new GameRulesResponse(
                maxNumber,
                PICK_COUNT,
                gameProperties.pointsPerBet(),
                limits.maxLines(),
                limits.maxMultipleNumbers(),
                PICK_COUNT - 1,
                limits.maxBankerLines(),
                gameProperties.drawInterval().toSeconds(),
                gameProperties.bettingCutoff().toSeconds(),
                Combinations.choose(maxNumber, PICK_COUNT),
                prizes,
                new JackpotRule(prizeTable.jackpotFloor(), prizeTable.jackpotRatePercent()),
                latest.getBonuses().signupBonus(),
                latest.getBonuses().dailyBonus(),
                drawWeights(drawSettings.getDrawWeights()));
    }

    private List<DrawWeightRule> drawWeights(List<Integer> weights) {
        if (weights == null) {
            return null;
        }
        List<Double> chances = numberGenerator.mainChances(weights);
        return java.util.stream.IntStream.range(0, weights.size())
                .mapToObj(i -> new DrawWeightRule(i + 1, weights.get(i), chances.get(i)))
                .toList();
    }

    // 一注要中這個獎級：從 6 個正碼選 matched 個 × 特別號碼選或不選 × 其餘從沒開出的號碼選（49 球是 42 個、30 球是 23 個）
    long winningCombinations(PrizeTier tier) {
        int special = tier.specialHit() ? 1 : 0;
        int others = gameProperties.maxNumber() - PICK_COUNT - 1;
        return Combinations.choose(PICK_COUNT, tier.matched())
                * Combinations.choose(1, special)
                * Combinations.choose(others, PICK_COUNT - tier.matched() - special);
    }

}
