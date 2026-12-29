package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AuditLogResponse;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.model.AuditLog;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.common.Limited;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Pagination;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * 審計日誌：只提供「新增」和「查詢」。
 * 故意不用 MongoRepository（它自帶 save / delete），改用 MongoTemplate 只寫這兩種操作，程式裡就沒有修改、刪除紀錄的路徑。
 */
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final MongoTemplate mongoTemplate;
    private final AdminRepository adminRepository;

    public void append(AuditLog entry) {
        // 沒有指定操作者帳號（一般的後台操作）：用 actorId 查出來，存一份快照，之後管理員改名也看得出當時是誰
        if (entry.getActorUsername() == null && entry.getActorId() != null) {
            adminRepository.findById(entry.getActorId()).map(Admin::getUsername).ifPresent(entry::setActorUsername);
        }
        mongoTemplate.insert(entry);
    }

    public record Filter(AuditAction action, String actorId, Boolean success, Instant from, Instant to) {
    }

    /** 由新到舊；from 含、to 不含 */
    public PageResult<AuditLogResponse> search(Filter filter, int page, int size) {
        Query query = query(filter);
        long total = mongoTemplate.count(query, AuditLog.class);
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "at"));
        List<AuditLogResponse> list = mongoTemplate.find(query.with(pageable), AuditLog.class).stream()
                .map(AuditLogResponse::from)
                .toList();
        return PageResult.of(new PageImpl<>(list, pageable, total));
    }

    /** 匯出：跟 search 一樣的條件和順序，最多 limit 筆 */
    public Limited<AuditLog> export(Filter filter, int limit) {
        Query query = query(filter);
        long total = mongoTemplate.count(query, AuditLog.class);
        return new Limited<>(mongoTemplate.find(query.with(Sort.by(Sort.Direction.DESC, "at")).limit(limit), AuditLog.class), total);
    }

    private static Query query(Filter filter) {
        Query query = new Query();
        if (filter.action() != null) {
            query.addCriteria(Criteria.where("action").is(filter.action()));
        }
        if (filter.actorId() != null && !filter.actorId().isBlank()) {
            query.addCriteria(Criteria.where("actorId").is(filter.actorId()));
        }
        if (filter.success() != null) {
            query.addCriteria(Criteria.where("success").is(filter.success()));
        }
        if (filter.from() != null || filter.to() != null) {
            Criteria at = Criteria.where("at");
            if (filter.from() != null) at = at.gte(filter.from());
            if (filter.to() != null) at = at.lt(filter.to());
            query.addCriteria(at);
        }
        return query;
    }
}
