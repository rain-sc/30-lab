package com.thirtylab.admin.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.service.AuthService;
import com.thirtylab.account.service.UserService;
import com.thirtylab.admin.dto.AdjustPointsRequest;
import com.thirtylab.admin.dto.AdjustPointsResponse;
import com.thirtylab.admin.dto.AdminPlayerDetailResponse;
import com.thirtylab.admin.dto.AdminPlayerResponse;
import com.thirtylab.admin.dto.AdminWalletTransactionResponse;
import com.thirtylab.betting.service.TicketQueryService;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.PageResult;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 後台的玩家管理：組合 account（帳號、session）、wallet（餘額、流水、調整）、betting（累計）。
 * 不能刪除玩家，只能停用（docs/admin.md「不做」）。
 */
@Service
@RequiredArgsConstructor
public class AdminPlayerService {

    private final UserService userService;
    private final AuthService authService;
    private final WalletService walletService;
    private final TicketQueryService ticketQueryService;

    public PageResult<AdminPlayerResponse> search(String keyword, Boolean disabled, Boolean bot, int page, int size) {
        Page<User> users = userService.search(keyword, disabled, bot, page, size);
        // 一次查出這一頁所有人的餘額
        Map<String, Long> balances = walletService.balances(users.getContent().stream().map(User::getId).toList());
        return PageResult.of(users.map(u -> AdminPlayerResponse.of(u, balances.getOrDefault(u.getId(), 0L))));
    }

    public AdminPlayerDetailResponse detail(String userId) {
        User user = require(userId);
        TicketQueryService.PlayerTotals totals = ticketQueryService.totals(userId);
        return new AdminPlayerDetailResponse(toResponse(user), authService.isOnline(userId),
                totals.tickets(), totals.betAmount(), totals.payout(), totals.lastBetAt());
    }

    /** 停用時一併踢下線：被停用的人不能再用手上的 session */
    public AdminPlayerResponse setDisabled(String userId, boolean disabled) {
        User user = userService.setDisabled(userId, disabled)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (disabled) {
            authService.kick(userId);
        }
        return toResponse(user);
    }

    /** 回傳有沒有真的踢掉一個 session（本來就沒登入是 false，不算錯誤） */
    public boolean kick(String userId) {
        require(userId);
        return authService.kick(userId);
    }

    /** 重設密碼並踢下線；回傳有沒有踢掉一個登入中的 session */
    public boolean resetPassword(String userId, String newPassword) {
        return authService.resetPassword(userId, newPassword);
    }

    public AdjustPointsResponse adjust(String userId, AdjustPointsRequest req) {
        require(userId);
        WalletTransaction tx;
        try {
            tx = walletService.adjust(userId, req.amount(), req.requestId(), req.reason());
        } catch (DuplicateKeyException e) {
            // 同一個 requestId 送過了（雙擊、網路重送）：WalletService 的交易已經回滾，不會調整兩次
            throw new BusinessException(ErrorCode.ADJUSTMENT_DUPLICATED);
        }
        return new AdjustPointsResponse(tx.getBalanceAfter(), AdminWalletTransactionResponse.from(tx));
    }

    public PageResult<AdminWalletTransactionResponse> transactions(String userId, int page, int size) {
        require(userId);
        return PageResult.of(walletService.transactionPage(userId, page, size).map(AdminWalletTransactionResponse::from));
    }

    private User require(String userId) {
        return userService.find(userId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
    }

    private AdminPlayerResponse toResponse(User user) {
        long balance = walletService.balances(java.util.List.of(user.getId())).getOrDefault(user.getId(), 0L);
        return AdminPlayerResponse.of(user, balance);
    }
}
