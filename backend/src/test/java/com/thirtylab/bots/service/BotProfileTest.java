package com.thirtylab.bots.service;

import com.thirtylab.bots.service.BotProfile.Persona;
import com.thirtylab.bots.service.BotProfile.Style;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 跟 tools/bot-players/bots.mjs 算出來的一樣（期望值是用 node 跑原本的 JS 演算法得到的，30 球）：
 * 同一個編號在舊腳本和後台的機器人是同一種玩家。
 */
class BotProfileTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "1;   WHALE;   BIRTHDAY; 14 13 3 11 17 30;  阿明",
            "5;   REGULAR; BIRTHDAY; 27 29 3 23 25 18;  阿傑",
            "42;  WHALE;   RANDOM;   20 23 11 12 14 30; Ricky",
            "80;  WHALE;   LUCKY;    25 2 3 1 27 29;    阿正",
            "100; WHALE;   BIRTHDAY; 17 16 2 7 5 3;     阿美",
    })
    void matchesTheOldScript(int index, Persona persona, Style style, String lucky, String nickname) {
        BotProfile p = BotProfile.of(index, 30);

        assertThat(p.username()).isEqualTo(String.format("bot_%03d", index));
        assertThat(p.nickname()).isEqualTo(nickname);
        assertThat(p.persona()).isEqualTo(persona);
        assertThat(p.style()).isEqualTo(style);
        List<Integer> expected = Arrays.stream(lucky.split(" ")).map(Integer::valueOf).toList();
        assertThat(p.luckyNumbers()).isEqualTo(expected);
    }
}
