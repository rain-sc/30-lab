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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final JwtService jwtService;
    private final SimpMessagingTemplate messagingTemplate;
    private final WalletService walletService;
    private final MongoTemplate mongoTemplate;
    public record LoginResult(UserResponse user, String token) {
    }

    /** 機器人帳號的格式（bot_001 ～ bot_100）：保留給機器人，玩家不能註冊 */
    public static final Pattern BOT_USERNAME = Pattern.compile("^bot_\\d{3}$");

    public LoginResult register(RegisterRequest req) {
        // 保留給機器人：真人註冊了 bot_123，報表「排除機器人」時會被當成機器人排除
        if (BOT_USERNAME.matcher(req.username()).matches() || userRepository.existsUserByUsername(req.username())) {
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

    /**
     * 後台的機器人用：確保這個帳號存在而且標成機器人，回傳使用者 id。
     * 已經有的帳號（例如舊的 tools/bot-players 腳本註冊的）沿用，只補上 bot 標記，密碼不動；
     * 新建的帳號用隨機密碼（機器人在後端裡直接下注，不登入）。跟註冊一樣會開錢包、送註冊獎勵。
     */
    public String ensureBotAccount(String username, String nickname) {
        User user = userRepository.findUserByUsername(username).orElseGet(() -> {
            User created = new User();
            created.setUsername(username);
            created.setNickname(nickname);
            created.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            created.setBot(true);
            try {
                return userRepository.save(created);
            } catch (DuplicateKeyException e) {
                // 同時建立（不太可能）：讀回別人建好的
                return userRepository.findUserByUsername(username).orElseThrow();
            }
        });
        if (!user.isBot()) {
            user.setBot(true);
            user = userRepository.save(user);
        }
        walletService.getOrOpen(user.getId());
        return user.getId();
    }

    /**
     * 舊的 tools/bot-players 腳本註冊的 bot_001… 都標成機器人（後台的機器人只會標它用到的那幾個）。
     * 可以重複執行；回傳這次新標的數量。
     */
    public long markLegacyBots() {
        return mongoTemplate.updateMulti(
                Query.query(
                        Criteria.where("username").regex(BOT_USERNAME.pattern())
                                .and("bot").ne(true)),
                new Update().set("bot", true),
                User.class).getModifiedCount();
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

    /**
     * 後台重設玩家密碼：存新的雜湊，並把玩家踢下線（舊的 session 不能再用，要用新密碼重新登入）。
     * 回傳有沒有踢掉一個登入中的 session；找不到玩家是 40400。密碼不回傳、不寫日誌。
     */
    public boolean resetPassword(String userId, String newPassword) {
        User user = userRepository.findById(userId).orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        return kick(userId);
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
