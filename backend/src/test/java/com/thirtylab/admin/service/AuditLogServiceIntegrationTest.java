package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AuditLogResponse;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AdminRole;
import com.thirtylab.admin.model.AuditAction;
import com.thirtylab.admin.model.AuditLog;
import com.thirtylab.admin.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class AuditLogServiceIntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

    @Autowired
    private AuditLogService auditLogService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    private String bossId;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(AuditLog.class);
        adminRepository.deleteAll();
        Admin boss = new Admin();
        boss.setUsername("boss");
        boss.setDisplayName("Boss");
        boss.setPasswordHash("x");
        boss.setRole(AdminRole.SUPER_ADMIN);
        boss.setEnabled(true);
        bossId = adminRepository.insert(boss).getId();

        append(AuditAction.ADMIN_LOGIN, true, bossId, T0);
        append(AuditAction.ADMIN_LOGIN, false, null, T0.plusSeconds(60));
        append(AuditAction.ADMIN_CREATE, true, bossId, T0.plusSeconds(120));
        append(AuditAction.ADMIN_UPDATE, false, bossId, T0.plusSeconds(180));
    }

    @Test
    void fillsActorUsernameFromActorId() {
        var page = auditLogService.search(filter(null, null, null, null, null), 1, 20);

        assertThat(page.list()).filteredOn(l -> bossId.equals(l.actorId()))
                .extracting(AuditLogResponse::actorUsername).containsOnly("boss");
    }

    @Test
    void newestFirstWithPaging() {
        var page = auditLogService.search(filter(null, null, null, null, null), 1, 3);

        assertThat(page.total()).isEqualTo(4);
        assertThat(page.list()).extracting(AuditLogResponse::action)
                .containsExactly(AuditAction.ADMIN_UPDATE, AuditAction.ADMIN_CREATE, AuditAction.ADMIN_LOGIN);
        assertThat(auditLogService.search(filter(null, null, null, null, null), 2, 3).list()).hasSize(1);
    }

    @Test
    void filtersByActionActorAndSuccess() {
        assertThat(auditLogService.search(filter(AuditAction.ADMIN_LOGIN, null, null, null, null), 1, 20).total()).isEqualTo(2);
        assertThat(auditLogService.search(filter(null, bossId, null, null, null), 1, 20).total()).isEqualTo(3);
        assertThat(auditLogService.search(filter(null, null, false, null, null), 1, 20).total()).isEqualTo(2);
        assertThat(auditLogService.search(filter(AuditAction.ADMIN_LOGIN, null, false, null, null), 1, 20).list())
                .singleElement().satisfies(l -> assertThat(l.actorId()).isNull());
    }

    @Test
    void timeRangeIncludesFromAndExcludesTo() {
        var page = auditLogService.search(filter(null, null, null, T0.plusSeconds(60), T0.plusSeconds(180)), 1, 20);

        assertThat(page.list()).extracting(AuditLogResponse::at)
                .containsExactly(T0.plusSeconds(120), T0.plusSeconds(60));
    }

    private void append(AuditAction action, boolean success, String actorId, Instant at) {
        AuditLog entry = new AuditLog();
        entry.setAt(at);
        entry.setAction(action);
        entry.setSuccess(success);
        entry.setErrorCode(success ? null : 40101);
        entry.setActorId(actorId);
        if (actorId == null) entry.setActorUsername("someone");
        entry.setDetail(Map.of("k", "v"));
        auditLogService.append(entry);
    }

    private static AuditLogService.Filter filter(AuditAction action, String actorId, Boolean success, Instant from, Instant to) {
        return new AuditLogService.Filter(action, actorId, success, from, to);
    }
}
