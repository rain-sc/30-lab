package com.thirtylab.rules.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;

/** 一個號碼的開獎權重（後台有設定開獎權重時才有，公開給玩家看） */
public record DrawWeightRule(
        @Schema(requiredMode = REQUIRED, example = "7") int number,
        @Schema(description = "權重（0～100；0 = 不會開出）。依權重不放回地抽 7 個球", requiredMode = REQUIRED, example = "20") int weight,
        @Schema(description = "開成正碼的機率（估算值，0.2 = 20%；等機率時是 6 / 球數）", requiredMode = REQUIRED, example = "0.2731") double mainChance) {
}
