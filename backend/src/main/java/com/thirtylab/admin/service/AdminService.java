package com.thirtylab.admin.service;

import com.thirtylab.admin.dto.AdminResponse;
import com.thirtylab.admin.dto.CreateAdminRequest;
import com.thirtylab.admin.dto.UpdateAdminRequest;
import com.thirtylab.admin.model.Admin;
import com.thirtylab.admin.repository.AdminRepository;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Pagination;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 管理員帳號管理（只有 SUPER_ADMIN 能用，權限在 Controller 的 @PreAuthorize）。
 *
 * <p>不能改自己的角色、停用自己、用這裡重設自己的密碼：
 * 這樣「操作的人」自己永遠是啟用中的 SUPER_ADMIN，系統不會變成一個超級管理員都沒有。
 */
@Service
@RequiredArgsConstructor
public class AdminService {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminTokenService tokenService;

    public PageResult<AdminResponse> list(int page, int size) {
        var pageable = Pagination.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt"));
        return PageResult.of(adminRepository.findAll(pageable).map(AdminResponse::from));
    }

    public AdminResponse create(CreateAdminRequest req) {
        Admin admin = new Admin();
        admin.setUsername(req.username());
        admin.setDisplayName(req.displayName());
        admin.setPasswordHash(passwordEncoder.encode(req.password()));
        admin.setRole(req.role());
        admin.setEnabled(true);
        try {
            // 帳號有唯一索引：直接寫，重複時由 DuplicateKeyException 判斷（先查再寫會有兩個請求同時通過的空檔）
            return AdminResponse.from(adminRepository.insert(admin));
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.USERNAME_TAKEN);
        }
    }

    public AdminResponse update(String actorId, String id, UpdateAdminRequest req) {
        Admin admin = adminRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        boolean self = admin.getId().equals(actorId);
        // 角色、啟用狀態、密碼變了，對方手上的 token 就不能再用（token 裡帶著舊的角色）
        boolean revokeSession = false;

        if (req.displayName() != null) {
            admin.setDisplayName(req.displayName());
        }
        if (req.role() != null && !req.role().equals(admin.getRole())) {
            requireNotSelf(self);
            admin.setRole(req.role());
            revokeSession = true;
        }
        if (req.enabled() != null && !req.enabled().equals(admin.isEnabled())) {
            requireNotSelf(self);
            admin.setEnabled(req.enabled());
            revokeSession = true;
        }
        if (req.password() != null) {
            requireNotSelf(self);
            admin.setPasswordHash(passwordEncoder.encode(req.password()));
            revokeSession = true;
        }

        Admin saved = adminRepository.save(admin);
        if (revokeSession) {
            tokenService.end(saved.getId());
        }
        return AdminResponse.from(saved);
    }

    private static void requireNotSelf(boolean self) {
        if (self) {
            throw new BusinessException(ErrorCode.ADMIN_SELF_CHANGE);
        }
    }
}
