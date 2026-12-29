package com.thirtylab.account.service;

import com.thirtylab.account.dto.LoginRequest;
import com.thirtylab.account.dto.RegisterRequest;
import com.thirtylab.account.dto.SessionEvent;
import com.thirtylab.account.dto.UserResponse;
import com.thirtylab.account.model.User;
import com.thirtylab.account.repository.UserRepository;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final JwtService jwtService;
    private final SimpMessagingTemplate messagingTemplate;
    private final WalletService walletService;
    public record LoginResult(UserResponse user, String token) {
    }

    public LoginResult register(RegisterRequest req) {
        if (userRepository.existsUserByUsername(req.username())) {
            throw new BusinessException(ErrorCode.USERNAME_TAKEN);
        }

        User user = new User();
        user.setUsername(req.username());
        user.setNickname(req.nickname());
        user.setPasswordHash(passwordEncoder.encode(req.password()));

        User saved;
        try {
            saved = userRepository.save(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.USERNAME_TAKEN);
        }
        walletService.getOrOpen(saved.getId());
        return startSession(saved);
    }

    public LoginResult login(LoginRequest req) {
        User user = userRepository.findUserByUsername(req.username())
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_CREDENTIALS));
        // 密碼對了才說帳號被停用，不讓人用這個錯誤碼猜帳號
        if (user.isDisabled()) {
            throw new BusinessException(ErrorCode.ACCOUNT_DISABLED);
        }
        return startSession(user);
    }

    /** 目前有沒有登入中的 session（後台的玩家詳情） */
    public boolean isOnline(String userId) {
        return sessionService.current(userId) != null;
    }

    /**
     * 後台踢下線：刪掉 session，玩家下一個請求就是 40100。
     * 另外推一個 KICKED 事件給那個 WebSocket 連線，讓遊戲端可以馬上顯示（遊戲端目前只處理 SESSION_REPLACED，其他事件會略過）。
     * 回傳有沒有真的踢掉一個 session。
     */
    public boolean kick(String userId) {
        String sessionId = sessionService.current(userId);
        if (sessionId == null) {
            return false;
        }
        sessionService.remove(userId);
        messagingTemplate.convertAndSendToUser(sessionId, "/queue/session", new SessionEvent("KICKED"));
        return true;
    }

    public UserResponse me(String userId) {
        return userRepository.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    public void logout(String userId) {
        sessionService.remove(userId);
    }

    private LoginResult startSession(User user) {
        SessionService.NewSession session = sessionService.create(user.getId());
        if (session.replacedSessionId() != null) {
            messagingTemplate.convertAndSendToUser(
                    session.replacedSessionId(), "/queue/session", new SessionEvent("SESSION_REPLACED"));
        }
        String token = jwtService.issue(user.getId(), session.sessionId());
        return new LoginResult(UserResponse.from(user), token);
    }
}
