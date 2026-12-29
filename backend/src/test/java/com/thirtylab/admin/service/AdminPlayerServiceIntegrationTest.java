package com.thirtylab.admin.service;

import com.thirtylab.account.dto.LoginRequest;
import com.thirtylab.account.dto.RegisterRequest;
import com.thirtylab.account.service.AuthService;
import com.thirtylab.admin.dto.AdjustPointsRequest;
import com.thirtylab.admin.dto.AdjustPointsResponse;
import com.thirtylab.admin.dto.AdminPlayerResponse;
import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.wallet.model.WalletTransactionType;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class AdminPlayerServiceIntegrationTest {

    private static final String PASSWORD = "password123";

    @Autowired
    private AdminPlayerService playerService;

    @Autowired
    private AuthService authService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private String aliceId;
    private long signupBonus;

    @BeforeEach
    void setUp() {
        for (String c : List.of("users", "wallets", "wallet_transactions", "tickets")) {
            mongoTemplate.getCollection(c).deleteMany(new Document());
        }
        aliceId = authService.register(new RegisterRequest("alice_01", "小愛 (VIP)", PASSWORD)).user().id();
        authService.register(new RegisterRequest("bob_02", "Bob", PASSWORD));
        signupBonus = playerService.detail(aliceId).player().balance();
    }

    @Test
    void adjustsBalanceBothWaysAndKeepsTheReason() {
        AdjustPointsResponse plus = playerService.adjust(aliceId, adjust(500, "系統異常補償"));
        assertThat(plus.balance()).isEqualTo(signupBonus + 500);
        assertThat(plus.transaction().type()).isEqualTo(WalletTransactionType.ADJUSTMENT);
        assertThat(plus.transaction().note()).isEqualTo("系統異常補償");

        AdjustPointsResponse minus = playerService.adjust(aliceId, adjust(-200, "誤發收回"));
        assertThat(minus.balance()).isEqualTo(signupBonus + 300);
        assertThat(minus.transaction().amount()).isEqualTo(-200);
    }

    @Test
    void cannotDebitBelowZero() {
        assertThatThrownBy(() -> playerService.adjust(aliceId, adjust(-(signupBonus + 1), "x")))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.INSUFFICIENT_POINTS);
        assertThat(playerService.detail(aliceId).player().balance()).isEqualTo(signupBonus);
    }

    @Test
    void sameRequestIdOnlyAdjustsOnce() {
        AdjustPointsRequest req = adjust(500, "補償");
        playerService.adjust(aliceId, req);

        assertThatThrownBy(() -> playerService.adjust(aliceId, req))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.ADJUSTMENT_DUPLICATED);
        // 第二次的餘額變更跟著交易回滾
        assertThat(playerService.detail(aliceId).player().balance()).isEqualTo(signupBonus + 500);
        assertThat(playerService.transactions(aliceId, 1, 20).list())
                .filteredOn(t -> t.type() == WalletTransactionType.ADJUSTMENT).hasSize(1);
    }

    @Test
    void zeroAmountIsRejected() {
        assertThatThrownBy(() -> playerService.adjust(aliceId, adjust(0, "x")))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_REQUEST);
    }

    @Test
    void disablingKicksAndBlocksLoginUntilEnabled() {
        authService.login(new LoginRequest("alice_01", PASSWORD));
        assertThat(playerService.detail(aliceId).online()).isTrue();

        AdminPlayerResponse disabled = playerService.setDisabled(aliceId, true);
        assertThat(disabled.disabled()).isTrue();
        assertThat(disabled.disabledAt()).isNotNull();
        assertThat(playerService.detail(aliceId).online()).isFalse();
        assertThatThrownBy(() -> authService.login(new LoginRequest("alice_01", PASSWORD)))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.ACCOUNT_DISABLED);
        // 密碼錯時不透露帳號被停用
        assertThatThrownBy(() -> authService.login(new LoginRequest("alice_01", "wrong-password")))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_CREDENTIALS);

        AdminPlayerResponse enabled = playerService.setDisabled(aliceId, false);
        assertThat(enabled.disabledAt()).isNull();
        authService.login(new LoginRequest("alice_01", PASSWORD));
    }

    @Test
    void resettingPasswordKicksAndOnlyTheNewPasswordWorks() {
        // 註冊就登入了：重設時會踢掉這個 session
        assertThat(playerService.resetPassword(aliceId, "brand-new-pass")).isTrue();
        assertThat(playerService.detail(aliceId).online()).isFalse();

        assertThatThrownBy(() -> authService.login(new LoginRequest("alice_01", PASSWORD)))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.BAD_CREDENTIALS);
        authService.login(new LoginRequest("alice_01", "brand-new-pass"));

        // 沒登入時重設：kicked = false
        playerService.kick(aliceId);
        assertThat(playerService.resetPassword(aliceId, "another-pass-1")).isFalse();
        assertThatThrownBy(() -> playerService.resetPassword("000000000000000000000000", "another-pass-1"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void kickReportsWhetherSomeoneWasOnline() {
        // 註冊成功就直接登入了：第一次踢掉的是註冊時的 session
        assertThat(playerService.kick(aliceId)).isTrue();
        assertThat(playerService.detail(aliceId).online()).isFalse();
        assertThat(playerService.kick(aliceId)).isFalse();

        authService.login(new LoginRequest("alice_01", PASSWORD));
        assertThat(playerService.kick(aliceId)).isTrue();
    }

    @Test
    void searchesByUsernamePrefixNicknameAndId() {
        assertThat(usernames("ALI")).containsExactly("alice_01");
        assertThat(usernames("ice")).isEmpty();                 // 帳號只比對開頭
        assertThat(usernames("bob")).containsExactly("bob_02");  // 暱稱包含、不分大小寫
        assertThat(usernames("(VIP)")).containsExactly("alice_01");  // 括號當一般文字，不是正規表示式
        assertThat(usernames(".*")).isEmpty();
        assertThat(usernames(aliceId)).containsExactly("alice_01");
        assertThat(usernames(null)).containsExactly("bob_02", "alice_01");  // 新的在前
    }

    @Test
    void enabledFilterIncludesOldDocumentsWithoutTheField() {
        // 模擬加欄位之前的舊資料：沒有 disabled 欄位
        mongoTemplate.getCollection("users").updateMany(new Document(), new Document("$unset", new Document("disabled", "")));
        assertThat(playerService.search(null, false, null, 1, 20).total()).isEqualTo(2);

        playerService.setDisabled(aliceId, true);
        assertThat(playerService.search(null, true, null, 1, 20).list()).extracting(AdminPlayerResponse::username).containsExactly("alice_01");
        assertThat(playerService.search(null, false, null, 1, 20).list()).extracting(AdminPlayerResponse::username).containsExactly("bob_02");
    }

    @Test
    void unknownPlayerIsNotFound() {
        assertThatThrownBy(() -> playerService.detail("000000000000000000000000"))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
        assertThatThrownBy(() -> playerService.setDisabled("000000000000000000000000", true))
                .isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
    }

    private List<String> usernames(String keyword) {
        return playerService.search(keyword, null, null, 1, 20).list().stream().map(AdminPlayerResponse::username).toList();
    }

    private static AdjustPointsRequest adjust(long amount, String reason) {
        return new AdjustPointsRequest(amount, reason, UUID.randomUUID().toString());
    }
}
