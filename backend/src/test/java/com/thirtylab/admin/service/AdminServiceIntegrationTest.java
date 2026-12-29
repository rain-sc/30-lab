package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.dto.CreateAdminRequest;
import com.thirtylab.admin.dto.UpdateAdminRequest;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.model.AdminRole;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AdminServiceIntegrationTest {

    @Autowired
    private AdminService adminService;

    @Autowired
    private AdminTokenService tokenService;

    @Autowired
    private AdminRepository adminRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AdminResponse boss;
    private AdminResponse ops;

    @BeforeEach
    void setUp() {
        adminRepository.deleteAll();
        boss = adminService.create(new CreateAdminRequest("boss", "Boss", "a-long-password-123", AdminRole.SUPER_ADMIN));
        ops = adminService.create(new CreateAdminRequest(" OPS_01 ", " 營運 ", "a-long-password-456", AdminRole.OPERATOR));
    }

    @Test
    void createsEnabledAdminWithNormalizedFields() {
        Admin saved = adminRepository.findById(ops.id()).orElseThrow();

        assertThat(saved.getUsername()).isEqualTo("ops_01");
        assertThat(saved.getDisplayName()).isEqualTo("營運");
        assertThat(saved.isEnabled()).isTrue();
        assertThat(passwordEncoder.matches("a-long-password-456", saved.getPasswordHash())).isTrue();
        assertThat(ops.createdAt()).isNotNull();
    }

    @Test
    void rejectsDuplicateUsername() {
        assertThatThrownBy(() -> adminService.create(
                new CreateAdminRequest("Boss", "Another", "a-long-password-789", AdminRole.VIEWER)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.USERNAME_TAKEN);
    }

    @Test
    void listsOldestFirst() {
        var page = adminService.list(1, 20);

        assertThat(page.total()).isEqualTo(2);
        assertThat(page.list()).extracting(AdminResponse::username).containsExactly("boss", "ops_01");
    }

    @Test
    void changingRoleOrDisablingRevokesTheirSession() {
        tokenService.start(adminRepository.findById(ops.id()).orElseThrow());
        adminService.update(boss.id(), ops.id(), new UpdateAdminRequest(null, AdminRole.VIEWER, null, null));
        assertThat(tokenService.currentSession(ops.id())).isNull();

        tokenService.start(adminRepository.findById(ops.id()).orElseThrow());
        AdminResponse disabled = adminService.update(boss.id(), ops.id(), new UpdateAdminRequest(null, null, false, null));
        assertThat(disabled.enabled()).isFalse();
        assertThat(tokenService.currentSession(ops.id())).isNull();
    }

    @Test
    void renamingKeepsTheSession() {
        tokenService.start(adminRepository.findById(ops.id()).orElseThrow());

        AdminResponse renamed = adminService.update(boss.id(), ops.id(), new UpdateAdminRequest(" 小王 ", null, null, null));

        assertThat(renamed.displayName()).isEqualTo("小王");
        assertThat(tokenService.currentSession(ops.id())).isNotNull();
    }

    @Test
    void resettingPasswordChangesHashAndRevokesSession() {
        tokenService.start(adminRepository.findById(ops.id()).orElseThrow());

        adminService.update(boss.id(), ops.id(), new UpdateAdminRequest(null, null, null, "a-brand-new-password"));

        Admin saved = adminRepository.findById(ops.id()).orElseThrow();
        assertThat(passwordEncoder.matches("a-brand-new-password", saved.getPasswordHash())).isTrue();
        assertThat(tokenService.currentSession(ops.id())).isNull();
    }

    @Test
    void cannotChangeOwnRoleStatusOrPassword() {
        assertSelfChangeRejected(new UpdateAdminRequest(null, AdminRole.VIEWER, null, null));
        assertSelfChangeRejected(new UpdateAdminRequest(null, null, false, null));
        assertSelfChangeRejected(new UpdateAdminRequest(null, null, null, "a-brand-new-password"));

        Admin saved = adminRepository.findById(boss.id()).orElseThrow();
        assertThat(saved.getRole()).isEqualTo(AdminRole.SUPER_ADMIN);
        assertThat(saved.isEnabled()).isTrue();
    }

    @Test
    void canRenameSelfAndSendUnchangedValues() {
        // 前端的編輯表單可能把沒改的角色、狀態一起送來：值沒變就不算「改自己」
        AdminResponse updated = adminService.update(boss.id(), boss.id(),
                new UpdateAdminRequest("老闆", AdminRole.SUPER_ADMIN, true, null));

        assertThat(updated.displayName()).isEqualTo("老闆");
    }

    @Test
    void unknownIdIsNotFound() {
        assertThatThrownBy(() -> adminService.update(boss.id(), "000000000000000000000000",
                new UpdateAdminRequest("x", null, null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
    }

    private void assertSelfChangeRejected(UpdateAdminRequest req) {
        assertThatThrownBy(() -> adminService.update(boss.id(), boss.id(), req))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.ADMIN_SELF_CHANGE);
    }
}
