package com.thirtylab.draw.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Limited;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Pagination;
import com.thirtylab.draw.dto.CurrentDrawResponse;
import com.thirtylab.draw.dto.DrawResponse;
import com.thirtylab.draw.model.Draw;
import com.thirtylab.draw.model.DrawStatus;
import com.thirtylab.draw.model.PrizeSummary;
import com.thirtylab.draw.repository.DrawRepository;
import com.thirtylab.settings.model.GameSettings;
import com.thirtylab.settings.service.GameSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DrawService {

    private final DrawRepository drawRepository;
    private final MongoTemplate mongoTemplate;
    private final DrawSchedule drawSchedule;
    private final NumberGenerator numberGenerator;
    private final GameSettingsService settingsService;
    private final DrawOverrideService overrideService;

    public record TickResult(Draw opened, List<Draw> closed, List<Draw> drawn) {
    }

    /** 這一期用的遊戲設定（開放下注時記下的版本） */
    public GameSettings settingsFor(Draw draw) {
        return settingsService.version(draw.getSettingsVersion());
    }

    /**
     * 這一期用的遊戲設定。期數的資料還沒建好（每秒對帳一次，剛跨到新的一期時可能晚一點點）就用最新的版本，
     * 跟等一下建出來的那一期記的版本一樣。
     */
    public GameSettings settingsFor(String drawNo) {
        return drawRepository.findByDrawNo(drawNo).map(this::settingsFor).orElseGet(settingsService::current);
    }


    public TickResult tick(Instant now) {
        Draw opened = openCurrent(now);
        List<Draw> closed = closeDue(now);
        List<Draw> drawn = drawDue(now);
        return new TickResult(opened, closed, drawn);
    }

    public void requireOpenForBetting(String drawNo, Instant now){
        DrawSlot slot = drawSchedule.slotAt(now);
        if(!slot.drawNo().equals(drawNo) || !now.isBefore(slot.closeAt())){
            throw new BusinessException(ErrorCode.BETTING_CLOSED);
        }
    }

    private Draw openCurrent(Instant now) {
        DrawSlot slot = drawSchedule.slotAt(now);
        if (drawRepository.findByDrawNo(slot.drawNo()).isPresent()) {
            return null;
        }

        Draw draw = new Draw();
        draw.setDrawNo(slot.drawNo());
        draw.setStatus(DrawStatus.OPEN);
        draw.setOpenAt(slot.openAt());
        draw.setCloseAt(slot.closeAt());
        draw.setDrawAt(slot.drawAt());
        // 「下一期生效」：後台改的獎金、下注上限，從這之後新開的期才會用
        draw.setSettingsVersion(settingsService.current().getVersion());
        try {
            return drawRepository.save(draw);
        } catch (DuplicateKeyException e) {
            return null;
        }
    }

    private List<Draw> closeDue(Instant now) {
        Query query = Query.query(Criteria.where("status").is(DrawStatus.OPEN).and("closeAt").lte(now));
        Update update = new Update()
                .set("status", DrawStatus.CLOSED)
                .set("updatedAt", now);

        List<Draw> closed = new ArrayList<>();
        while (true) {
            Draw draw = mongoTemplate.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Draw.class);
            if (draw == null) {
                return closed;
            }
            closed.add(draw);
        }
    }

    private List<Draw> drawDue(Instant now) {
        Query query = Query.query(Criteria.where("status").is(DrawStatus.CLOSED).and("drawAt").lte(now))
                .with(Sort.by("drawAt"));

        List<Draw> drawn = new ArrayList<>();
        while (true) {
            // 先找到要開的那一期，才知道它的權重（那一期的設定版本）、有沒有指定號碼
            Draw due = mongoTemplate.findOne(query, Draw.class);
            if (due == null) {
                return drawn;
            }
            Optional<DrawnNumbers> manual = overrideService.numbersFor(due.getDrawNo());
            DrawnNumbers result = manual.orElseGet(() -> numberGenerator.draw(settingsFor(due).getDrawWeights()));
            Update update = new Update()
                    .set("status", DrawStatus.DRAWN)
                    .set("numbers", result.numbers())
                    .set("specialNumber", result.specialNumber())
                    .set("drawnAt", now)
                    .set("updatedAt", now);
            if (manual.isPresent()) {
                update.set("manualNumbers", true);
            }
            // 條件更新：還是 CLOSED 才改（多台同時跑時只有一台會成功，另一台拿到 null 就找下一期）
            Query exact = Query.query(Criteria.where("_id").is(due.getId()).and("status").is(DrawStatus.CLOSED));
            Draw draw = mongoTemplate.findAndModify(exact, update, FindAndModifyOptions.options().returnNew(true), Draw.class);
            if (draw != null) {
                drawn.add(draw);
            }
        }
    }

    public boolean exists(String drawNo) {
        return drawRepository.findByDrawNo(drawNo).isPresent();
    }

    /** 後台的期數監控：所有狀態（或只看某個狀態），依開獎時間由新到舊 */
    public Page<Draw> list(DrawStatus status, int page, int size) {
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "drawAt"));
        return status == null ? drawRepository.findAll(pageable) : drawRepository.findByStatus(status, pageable);
    }

    public Optional<Draw> find(String drawNo) {
        return drawRepository.findByDrawNo(drawNo);
    }

    /** 後台的每期報表：開獎時間在 [from, to) 的期，依開獎時間由舊到新 */
    public Page<Draw> between(Instant from, Instant to, int page, int size) {
        Query query = betweenQuery(from, to);
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.ASC, "drawAt"));
        long total = mongoTemplate.count(query, Draw.class);
        return new PageImpl<>(mongoTemplate.find(query.with(pageable), Draw.class), pageable, total);
    }

    /** 匯出：跟 between 一樣，最多 limit 筆 */
    public Limited<Draw> exportBetween(Instant from, Instant to, int limit) {
        Query query = betweenQuery(from, to);
        long total = mongoTemplate.count(query, Draw.class);
        return new Limited<>(mongoTemplate.find(query.with(Sort.by(Sort.Direction.ASC, "drawAt")).limit(limit), Draw.class), total);
    }

    private static Query betweenQuery(Instant from, Instant to) {
        return Query.query(Criteria.where("drawAt").gte(from).lt(to));
    }

    public Optional<Draw> nextToSettle() {
        return drawRepository.findFirstByStatusOrderByDrawAtAsc(DrawStatus.DRAWN);
    }

    public DrawSlot slotAt(Instant now) {
        return drawSchedule.slotAt(now);
    }

    public long previousRollover(Instant drawAt) {
        return drawRepository.findFirstByStatusAndDrawAtBeforeOrderByDrawAtDesc(DrawStatus.SETTLED, drawAt)
                .map(Draw::getJackpotRollover)
                .orElse(0L);
    }

    public Draw markSettled(String drawNo, long poolAmount, int jackpotWinners, long jackpotRollover,
                            PrizeSummary prizeSummary, Instant now) {
        Query query = Query.query(Criteria.where("drawNo").is(drawNo).and("status").is(DrawStatus.DRAWN));
        Update update = new Update()
                .set("status", DrawStatus.SETTLED)
                .set("poolAmount", poolAmount)
                .set("jackpotWinners", jackpotWinners)
                .set("jackpotRollover", jackpotRollover)
                .set("prizeSummary", prizeSummary)
                .set("settledAt", now)
                .set("updatedAt", now);
        return mongoTemplate.findAndModify(query, update, FindAndModifyOptions.options().returnNew(true), Draw.class);
    }

    // 已結算、但還沒有獎級統計的期數（獎級統計上線前結算的）
    public List<Draw> settledWithoutPrizeSummary() {
        return drawRepository.findByStatusAndPrizeSummaryIsNull(DrawStatus.SETTLED);
    }

    // 補上獎級統計；已經有了就不覆蓋，回傳這次有沒有寫入
    public boolean savePrizeSummary(String drawNo, PrizeSummary prizeSummary) {
        Query query = Query.query(Criteria.where("drawNo").is(drawNo)
                .and("status").is(DrawStatus.SETTLED)
                .and("prizeSummary").is(null));
        Update update = new Update().set("prizeSummary", prizeSummary);
        return mongoTemplate.updateFirst(query, update, Draw.class).getModifiedCount() > 0;
    }

    public CurrentDrawResponse current(Instant now){
        DrawSlot slot = drawSchedule.slotAt(now);
        DrawResponse current = drawRepository.findByDrawNo(slot.drawNo())
                .map(DrawResponse::from)
                .orElseGet(() -> new DrawResponse(slot.drawNo(),DrawStatus.OPEN,slot.openAt(),slot.closeAt(),slot.drawAt(),null,null,null,null,null));
        DrawResponse previous = drawRepository
                .findFirstByStatusInOrderByDrawAtDesc(List.of(DrawStatus.DRAWN,DrawStatus.SETTLED))
                .map(DrawResponse::from)
                .orElse(null);
        return new CurrentDrawResponse(now,current,previous);
    }

    public PageResult<DrawResponse> history(int page, int size){
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "drawAt"));
        Page<DrawResponse> result = drawRepository
                .findByStatusIn(List.of(DrawStatus.DRAWN, DrawStatus.SETTLED), pageable)
                .map(DrawResponse::from);
        return PageResult.of(result);
    }
}
