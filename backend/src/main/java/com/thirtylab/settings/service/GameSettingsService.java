package com.thirtylab.settings.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Pagination;
import com.thirtylab.config.BettingProperties;
import com.thirtylab.config.GameProperties;
import com.thirtylab.config.PrizeProperties;
import com.thirtylab.config.WalletProperties;
import com.thirtylab.settings.model.BettingLimits;
import com.thirtylab.settings.model.Bonuses;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.model.PrizeTable;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 遊戲設定（獎金、下注上限、獎勵）的讀寫。
 *
 * <ul>
 *   <li>{@link #current()}：最新的版本。給「新開的一期」和獎勵用；最多快取 5 秒（多台部署時，別台改了最晚 5 秒看到）</li>
 *   <li>{@link #version(Integer)}：某個版本。版本建了就不會變，所以永久快取；給下注、結算照「那一期的版本」用</li>
 * </ul>
 * 結構性的設定（球數、每注積分、開獎間隔、截止秒數）不在這裡，仍然只在 application.properties（app.game.*）。
 */
@Service
@RequiredArgsConstructor
public class GameSettingsService {

    /** 這個功能上線前建的期數沒有 settingsVersion，當成 version 1（= 當時設定檔的值） */
    public static final int INITIAL_VERSION = 1;
    private static final Duration CURRENT_TTL = Duration.ofSeconds(5);
    private static final int MAX_ATTEMPTS = 3;

    private final MongoTemplate mongoTemplate;
    private final GameProperties gameProperties;
    private final PrizeProperties prizeProperties;
    private final BettingProperties bettingProperties;
    private final WalletProperties walletProperties;

    private final Map<Integer, GameSettings> versions = new ConcurrentHashMap<>();
    private volatile GameSettings latest;
    private volatile Instant latestLoadedAt = Instant.EPOCH;

    public GameSettings current() {
        GameSettings cached = latest;
        if (cached != null && Instant.now().isBefore(latestLoadedAt.plus(CURRENT_TTL))) {
            return cached;
        }
        return reloadLatest();
    }

    /** null 當成 version 1 */
    public GameSettings version(Integer version) {
        int v = version == null ? INITIAL_VERSION : version;
        GameSettings cached = versions.get(v);
        if (cached != null) {
            return cached;
        }
        GameSettings found = findVersion(v);
        if (found == null && v == INITIAL_VERSION) {
            // 資料庫還是空的：reloadLatest 會從設定檔建出 version 1
            reloadLatest();
            found = findVersion(INITIAL_VERSION);
        }
        if (found == null) {
            throw new IllegalStateException("找不到遊戲設定 version " + v);
        }
        versions.put(v, found);
        return found;
    }

    /** 由新到舊 */
    public Page<GameSettings> history(int page, int size) {
        current();  // 確保 version 1 存在
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "version"));
        Query query = new Query();
        long total = mongoTemplate.count(query, GameSettings.class);
        List<GameSettings> list = mongoTemplate.find(query.with(pageable), GameSettings.class);
        return new PageImpl<>(list, pageable, total);
    }

    /**
     * 存成新的版本（舊版本不動）。新開的一期才會用新的獎金和下注上限；獎勵立刻生效。
     * 兩個管理員同時儲存：version 有唯一索引，後到的重新讀最新版本再試。
     */
    public GameSettings update(PrizeTable prizes, BettingLimits betting, Bonuses bonuses, String adminId) {
        validate(prizes, betting);
        // 開獎權重沿用最新的版本（另外用 updateDrawWeights 改）
        return insertNext(latest -> {
            GameSettings next = copy(latest);
            next.setPrizes(prizes);
            next.setBetting(betting);
            next.setBonuses(bonuses);
            return next;
        }, adminId);
    }

    /**
     * 開獎權重存成新的版本（獎金、下注上限、獎勵沿用最新的版本）；新開的一期才會用。
     * weights 是 null 或全部一樣 = 等機率（存成 null）。長度要等於球數、每個 0～{@value #MAX_WEIGHT}、至少 7 個大於 0，否則 40004。
     */
    public GameSettings updateDrawWeights(List<Integer> weights, String adminId) {
        List<Integer> normalized = normalizeWeights(weights);
        return insertNext(latest -> {
            GameSettings next = copy(latest);
            next.setDrawWeights(normalized);
            return next;
        }, adminId);
    }

    public static final int MAX_WEIGHT = 100;

    List<Integer> normalizeWeights(List<Integer> weights) {
        if (weights == null) {
            return null;
        }
        int maxNumber = gameProperties.maxNumber();
        if (weights.size() != maxNumber) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "權重要剛好 " + maxNumber + " 個");
        }
        if (weights.stream().anyMatch(w -> w == null || w < 0 || w > MAX_WEIGHT)) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "權重要在 0～" + MAX_WEIGHT + " 之間");
        }
        if (weights.stream().filter(w -> w > 0).count() < 7) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "至少要有 7 個號碼的權重大於 0（每期開 7 個球）");
        }
        return weights.stream().distinct().count() == 1 ? null : List.copyOf(weights);
    }

    private static GameSettings copy(GameSettings latest) {
        GameSettings next = new GameSettings();
        next.setPrizes(latest.getPrizes());
        next.setBetting(latest.getBetting());
        next.setBonuses(latest.getBonuses());
        next.setDrawWeights(latest.getDrawWeights());
        return next;
    }

    /** 新版本 = 最新版本 + 1；兩個管理員同時儲存時，後到的重新讀最新版本再試 */
    private GameSettings insertNext(java.util.function.UnaryOperator<GameSettings> build, String adminId) {
        for (int attempt = 1; ; attempt++) {
            GameSettings latestVersion = reloadLatest();
            GameSettings next = build.apply(latestVersion);
            next.setVersion(latestVersion.getVersion() + 1);
            next.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
            next.setCreatedBy(adminId);
            try {
                GameSettings saved = mongoTemplate.insert(next);
                versions.put(saved.getVersion(), saved);
                cacheLatest(saved);
                return saved;
            } catch (DuplicateKeyException e) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new BusinessException(ErrorCode.INTERNAL_ERROR, "儲存遊戲設定一直衝突");
                }
            }
        }
    }

    /** 測試用：清掉快取（測試直接改了資料庫） */
    public void evictCache() {
        versions.clear();
        latest = null;
        latestLoadedAt = Instant.EPOCH;
    }

    /**
     * 欄位範圍由 @Valid 檢查；這裡檢查欄位之間的關係，不合理就是 40004：
     * 獎金要由高到低、頭獎保底要比二獎高、七獎要比一注的成本高（中了至少不虧）、複式的號碼不能超過球數。
     */
    void validate(PrizeTable p, BettingLimits b) {
        long[] fixed = {p.second(), p.third(), p.fourth(), p.fifth(), p.sixth(), p.seventh()};
        for (int i = 1; i < fixed.length; i++) {
            if (fixed[i] >= fixed[i - 1]) {
                throw new BusinessException(ErrorCode.SETTINGS_INVALID, "獎金要由二獎到七獎由高到低");
            }
        }
        if (p.jackpotFloor() <= p.second()) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "頭獎保底要比二獎高");
        }
        if (p.seventh() <= gameProperties.pointsPerBet()) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "七獎要比一注的成本高");
        }
        if (b.maxMultipleNumbers() >= gameProperties.maxNumber()) {
            throw new BusinessException(ErrorCode.SETTINGS_INVALID, "複式的號碼數要少於球數");
        }
    }

    private synchronized GameSettings reloadLatest() {
        GameSettings found = mongoTemplate.findOne(
                new Query().with(Sort.by(Sort.Direction.DESC, "version")).limit(1), GameSettings.class);
        if (found == null) {
            found = seed();
        }
        versions.putIfAbsent(found.getVersion(), found);
        cacheLatest(found);
        return found;
    }

    private void cacheLatest(GameSettings settings) {
        latest = settings;
        latestLoadedAt = Instant.now();
    }

    /** 第一次啟動：從設定檔建 version 1（多台同時啟動時只有一台會成功，其他讀回來） */
    private GameSettings seed() {
        GameSettings first = new GameSettings();
        first.setVersion(INITIAL_VERSION);
        first.setPrizes(new PrizeTable(prizeProperties.jackpotFloor(), prizeProperties.jackpotRatePercent(),
                prizeProperties.second(), prizeProperties.third(), prizeProperties.fourth(),
                prizeProperties.fifth(), prizeProperties.sixth(), prizeProperties.seventh()));
        first.setBetting(new BettingLimits(bettingProperties.maxLines(), bettingProperties.maxMultipleNumbers(),
                bettingProperties.maxBankerLines()));
        first.setBonuses(new Bonuses(walletProperties.signupBonus(), walletProperties.dailyBonus()));
        first.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        try {
            return mongoTemplate.insert(first);
        } catch (DuplicateKeyException e) {
            return findVersion(INITIAL_VERSION);
        }
    }

    private GameSettings findVersion(int version) {
        return mongoTemplate.findOne(Query.query(Criteria.where("version").is(version)), GameSettings.class);
    }
}
