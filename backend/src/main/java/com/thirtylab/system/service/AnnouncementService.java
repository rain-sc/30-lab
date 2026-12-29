package com.thirtylab.system.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Pagination;
import com.thirtylab.system.dto.AnnouncementRequest;
import com.thirtylab.system.dto.SystemEvent;
import com.thirtylab.system.model.Announcement;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** 公告：後台新增 / 修改 / 刪除，遊戲端只看「現在該顯示的」。有變動就推 /topic/system 的 ANNOUNCEMENTS */
@Service
@RequiredArgsConstructor
public class AnnouncementService {

    /** 遊戲端一次最多拿幾則 */
    static final int ACTIVE_LIMIT = 20;
    /** 置頂的在前，再來是開始時間新的在前 */
    private static final Sort DISPLAY_ORDER = Sort.by(Sort.Order.desc("pinned"), Sort.Order.desc("startAt"));

    private final MongoTemplate mongoTemplate;
    private final SimpMessagingTemplate messagingTemplate;

    /** 現在該顯示的：startAt <= now 而且（沒有 endAt 或 endAt > now） */
    public List<Announcement> active(Instant now) {
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("startAt").lte(now),
                new Criteria().orOperator(Criteria.where("endAt").is(null), Criteria.where("endAt").gt(now))))
                .with(DISPLAY_ORDER).limit(ACTIVE_LIMIT);
        return mongoTemplate.find(query, Announcement.class);
    }

    /** 後台：全部（含還沒開始、已經結束的），依建立時間由新到舊 */
    public Page<Announcement> list(int page, int size) {
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Query query = new Query();
        long total = mongoTemplate.count(query, Announcement.class);
        return new PageImpl<>(mongoTemplate.find(query.with(pageable), Announcement.class), pageable, total);
    }

    public Announcement create(AnnouncementRequest req, String adminId) {
        Announcement a = new Announcement();
        apply(a, req);
        a.setCreatedBy(adminId);
        Announcement saved = mongoTemplate.insert(a);
        notifyChanged();
        return saved;
    }

    public Announcement update(String id, AnnouncementRequest req) {
        Announcement a = find(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        apply(a, req);
        Announcement saved = mongoTemplate.save(a);
        notifyChanged();
        return saved;
    }

    public void delete(String id) {
        Announcement a = find(id).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        mongoTemplate.remove(a);
        notifyChanged();
    }

    private Optional<Announcement> find(String id) {
        return Optional.ofNullable(mongoTemplate.findById(id, Announcement.class));
    }

    private static void apply(Announcement a, AnnouncementRequest req) {
        Instant start = req.startAt() != null ? req.startAt().truncatedTo(ChronoUnit.MILLIS)
                : Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Instant end = req.endAt() == null ? null : req.endAt().truncatedTo(ChronoUnit.MILLIS);
        if (end != null && !end.isAfter(start)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "結束時間要晚於開始時間");
        }
        a.setTitleZh(req.titleZh());
        a.setTitleEn(blankToNull(req.titleEn()));
        a.setContentZh(req.contentZh());
        a.setContentEn(blankToNull(req.contentEn()));
        a.setStartAt(start);
        a.setEndAt(end);
        a.setPinned(req.pinned());
    }

    private void notifyChanged() {
        messagingTemplate.convertAndSend(SystemEvent.TOPIC, SystemEvent.ANNOUNCEMENTS);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
