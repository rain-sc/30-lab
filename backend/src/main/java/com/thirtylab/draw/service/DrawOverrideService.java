package com.thirtylab.draw.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.config.GameProperties;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawOverride;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.draw.repository.DrawRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 指定開獎號碼：<b>只給本機、測試環境</b>測頭獎動畫、派彩用（app.draw.manual-numbers-enabled，線上是 false）。
 *
 * <p>關掉時：{@link #numbersFor} 一律回空（資料庫裡就算有指定也不用），後台的 API 也不存在（Controller 有 @ConditionalOnProperty）。
 */
@Service
public class DrawOverrideService {

    private static final java.util.regex.Pattern DRAW_NO = java.util.regex.Pattern.compile("\\d{8}-\\d{4}");

    private final MongoTemplate mongoTemplate;
    private final DrawRepository drawRepository;
    private final GameProperties gameProperties;
    private final boolean enabled;

    public DrawOverrideService(MongoTemplate mongoTemplate, DrawRepository drawRepository, GameProperties gameProperties,
                               @Value("${app.draw.manual-numbers-enabled:false}") boolean enabled) {
        this.mongoTemplate = mongoTemplate;
        this.drawRepository = drawRepository;
        this.gameProperties = gameProperties;
        this.enabled = enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 開獎時用：這一期有指定（而且功能開著）就回指定的號碼 */
    Optional<DrawnNumbers> numbersFor(String drawNo) {
        if (!enabled) {
            return Optional.empty();
        }
        DrawOverride found = mongoTemplate.findById(drawNo, DrawOverride.class);
        return found == null ? Optional.empty() : Optional.of(new DrawnNumbers(found.getNumbers(), found.getSpecialNumber()));
    }

    /** 還沒開獎的指定，依期號由舊到新 */
    public List<DrawOverride> pending() {
        requireEnabled();
        List<DrawOverride> all = mongoTemplate.find(new Query().with(Sort.by("_id")), DrawOverride.class);
        Query drawnQuery = Query.query(Criteria.where("drawNo").in(all.stream().map(DrawOverride::getDrawNo).toList())
                .and("status").nin(DrawStatus.OPEN, DrawStatus.CLOSED));
        drawnQuery.fields().include("drawNo");
        Set<String> drawn = new HashSet<>(mongoTemplate.find(drawnQuery, Draw.class).stream().map(Draw::getDrawNo).toList());
        return all.stream().filter(o -> !drawn.contains(o.getDrawNo())).toList();
    }

    /**
     * 指定某一期的號碼（同一期再指定就覆蓋）。期號要是還沒開獎的期（還沒建的未來期也可以，期號格式對就好）；
     * 6 個正碼 + 特別號碼都在 1～球數、不重複，否則 40000。已經開獎了是 40903。
     */
    public DrawOverride set(String drawNo, List<Integer> numbers, int specialNumber, String adminId) {
        requireEnabled();
        if (!DRAW_NO.matcher(drawNo).matches()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "期號格式是 yyyyMMdd-0000");
        }
        int max = gameProperties.maxNumber();
        Set<Integer> all = new HashSet<>(numbers);
        all.add(specialNumber);
        if (numbers.size() != 6 || all.size() != 7 || all.stream().anyMatch(n -> n == null || n < 1 || n > max)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "要 6 個正碼 + 1 個特別號碼，都在 1～" + max + " 而且不重複");
        }
        drawRepository.findByDrawNo(drawNo).ifPresent(d -> {
            if (d.getStatus() != DrawStatus.OPEN && d.getStatus() != DrawStatus.CLOSED) {
                throw new BusinessException(ErrorCode.BETTING_CLOSED, "這一期已經開獎了");
            }
        });
        DrawOverride o = new DrawOverride();
        o.setDrawNo(drawNo);
        o.setNumbers(numbers.stream().sorted().toList());
        o.setSpecialNumber(specialNumber);
        o.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        o.setCreatedBy(adminId);
        return mongoTemplate.save(o);
    }

    /** 取消指定；回傳有沒有刪到 */
    public boolean delete(String drawNo) {
        requireEnabled();
        return mongoTemplate.remove(Query.query(Criteria.where("_id").is(drawNo)), DrawOverride.class).getDeletedCount() > 0;
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }
}
