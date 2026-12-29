package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AdminLoginRequest;
import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminTokenService tokenService;

    public record LoginResult(AdminResponse admin, String token) {
    }

    public LoginResult login(AdminLoginRequest req) {
        Admin admin = adminRepository.findAdminByUsername(req.username())
                .filter(a -> passwordEncoder.matches(req.password(), a.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_CREDENTIALS));
        // 密碼對了才告訴對方帳號被停用，不讓人用這個錯誤碼猜帳號
        if (!admin.isEnabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }

        admin.setLastLoginAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        Admin saved = adminRepository.save(admin);
        String token = tokenService.start(saved);
        return new LoginResult(AdminResponse.from(saved), token);
    }

    public AdminResponse me(String adminId) {
        return adminRepository.findById(adminId)
                .filter(Admin::isEnabled)
                .map(AdminResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    public void logout(String adminId) {
        tokenService.end(adminId);
    }
}
