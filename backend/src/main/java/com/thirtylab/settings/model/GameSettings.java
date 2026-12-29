package com.thirtylab.settings.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

/**
 * 遊戲設定的一個版本。只新增、不修改：每次後台儲存就多一個 version，舊版本留著，
 * 因為每一期（Draw.settingsVersion）記的是「開放下注那一刻」的版本，結算時要照那個版本算獎金。
 *
 * <p>version 1 是第一次啟動時從 application.properties（app.prize.* / app.betting.* / app.wallet.*）建出來的。
 */
@Getter
@Setter
@NoArgsConstructor
@Document("game_settings")
public class GameSettings {

    @Id
    private String id;

    @Indexed(unique = true)
    private int version;

    private PrizeTable prizes;

    private BettingLimits betting;

    private Bonuses bonuses;

    /**
     * 開獎時每個號碼的權重（index 0 是號碼 1）：null = 等機率（SecureRandom 洗牌）。
     * 有設定時依權重一個一個抽、抽過的不再抽（前 6 個是正碼、第 7 個是特別號碼）。權重 0 = 不會開出。
     * 跟獎金一樣照「那一期開放下注時」的版本，公開在 GET /api/game/rules。
     */
    private List<Integer> drawWeights;

    private Instant createdAt;

    /** 建立這個版本的管理員 id；version 1（從設定檔建的）是 null */
    private String createdBy;
}
