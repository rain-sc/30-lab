package com.thirtylab.bots.service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * 一個機器人的固定設定：依編號算出來，重啟後同一個編號還是同一個名字、同一種玩法。
 * 演算法照 tools/bot-players/bots.mjs（同樣的 Mulberry32 亂數、同樣的種子），所以跟舊腳本建的 bot_001… 一致。
 */
public record BotProfile(int index, String username, String nickname, Persona persona, Style style, List<Integer> luckyNumbers) {

    public static final String PREFIX = "bot_";

    static final List<String> NICKNAMES = List.of(
            "阿明", "小美", "Lucky7", "大雄", "阿傑", "Kenny", "小芳", "老王", "阿珍", "Jacky",
            "小胖", "阿翔", "佳佳", "Momo", "阿豪", "小雯", "Eric", "阿德", "琪琪", "大頭",
            "阿凱", "Vivian", "小強", "阿芬", "Tony", "小虎", "阿玲", "肥仔", "Coco", "阿偉",
            "小蘭", "阿威", "Peggy", "包子", "阿龍", "小婷", "Sam", "阿輝", "妮妮", "阿光",
            "小魚兒", "Ricky", "阿嬌", "小新", "阿忠", "Winnie", "阿財", "小晴", "Dennis", "阿寶",
            "小安", "阿南", "Fiona", "阿彬", "小葵", "阿祥", "Gary", "小米", "阿康", "露露",
            "阿峰", "Jenny", "小樂", "阿順", "貝貝", "Kevin", "阿華", "小琳", "阿成", "Lily",
            "發財哥", "阿亮", "小倩", "Mike", "阿志", "圓圓", "阿興", "Nancy", "小傑", "阿正",
            "幸運星", "阿旺", "Olivia", "小智", "阿泰", "豆豆", "阿勇", "Peter", "小如", "阿福",
            "好運來", "阿星", "Queenie", "小剛", "阿青", "樂樂", "阿東", "Rachel", "小龍", "阿美");

    /**
     * 玩家類型：佔比、每期下注機率、每次注數範圍，和下複式 / 膽拖的機率（剩下的是單式）。
     * 前四個照舊腳本；玩法比例是後來加的（舊腳本只下單式），每次下注時才用 Random 決定，不影響依編號算出的設定。
     */
    public enum Persona {
        CASUAL(0.15, 0.65, 5, 10, 0.10, 0.05),
        REGULAR(0.35, 0.6, 10, 20, 0.20, 0.15),
        WHALE(0.5, 0.8, 20, 30, 0.25, 0.25);

        final double share;
        final double playChance;
        final int minLines;
        final int maxLines;
        final double multipleChance;
        final double bankerChance;

        Persona(double share, double playChance, int minLines, int maxLines, double multipleChance, double bankerChance) {
            this.share = share;
            this.playChance = playChance;
            this.minLines = minLines;
            this.maxLines = maxLines;
            this.multipleChance = multipleChance;
            this.bankerChance = bankerChance;
        }
    }

    /** 選號習慣：完全隨機、固定幸運號碼（每注留 3~4 個）、只選 1~31（生日） */
    public enum Style { RANDOM, LUCKY, BIRTHDAY }

    public static BotProfile of(int index, int maxNumber) {
        Mulberry32 rng = new Mulberry32(index * 7919);
        Persona persona = pickPersona(rng.next());
        Style style = Style.values()[(int) Math.floor(rng.next() * 3)];
        List<Integer> all = new ArrayList<>(IntStream.rangeClosed(1, maxNumber).boxed().toList());
        shuffle(all, rng);
        return new BotProfile(index, PREFIX + String.format("%03d", index), NICKNAMES.get((index - 1) % NICKNAMES.size()),
                persona, style, List.copyOf(all.subList(0, 6)));
    }

    private static Persona pickPersona(double r) {
        double acc = 0;
        for (Persona p : Persona.values()) {
            acc += p.share;
            if (r < acc) {
                return p;
            }
        }
        return Persona.CASUAL;
    }

    /** 跟 JS 的寫法一樣（從後面往前換），同樣的亂數序列才會得到同樣的結果 */
    static void shuffle(List<Integer> list, Mulberry32 rng) {
        for (int i = list.size() - 1; i > 0; i--) {
            int j = (int) Math.floor(rng.next() * (i + 1));
            Integer tmp = list.get(i);
            list.set(i, list.get(j));
            list.set(j, tmp);
        }
    }

    /** Mulberry32：小而快的固定種子亂數，逐行照 bots.mjs 的 JS 版本翻（JS 的 |0、>>>、Math.imul 對應 Java 的 int 運算） */
    static final class Mulberry32 {
        private int seed;

        Mulberry32(int seed) {
            this.seed = seed;
        }

        double next() {
            seed += 0x6D2B79F5;
            int t = (seed ^ (seed >>> 15)) * (1 | seed);
            t = (t + ((t ^ (t >>> 7)) * (61 | t))) ^ t;
            return ((t ^ (t >>> 14)) & 0xFFFFFFFFL) / 4294967296.0;
        }
    }
}
