package com.thirtylab.wallet.service;

import com.thirtylab.common.BusinessException;
import com.thirtylab.common.ErrorCode;
import com.thirtylab.common.Limited;
import com.thirtylab.common.PageResult;
import com.thirtylab.common.Pagination;
import com.thirtylab.settings.service.GameSettingsService;
import com.thirtylab.wallet.dto.UserRank;
import com.thirtylab.wallet.dto.WalletResponse;
import com.thirtylab.wallet.dto.WalletTransactionResponse;
import com.thirtylab.wallet.model.Wallet;
import com.thirtylab.wallet.model.WalletTransaction;
import com.thirtylab.wallet.model.WalletTransactionType;
import com.thirtylab.wallet.repository.WalletRepository;
import com.thirtylab.wallet.repository.WalletTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.List;

@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final MongoTemplate mongoTemplate;
    private final GameSettingsService settingsService;

    public Wallet getOrOpen(String userId){
        return walletRepository.findByUserId(userId).orElseGet(() -> open(userId));
    }

    public WalletResponse balance(String userId){
        return new WalletResponse(getOrOpen(userId).getBalance());
    }

    public PageResult<WalletTransactionResponse> transactions(String userId, int page, int size){
        getOrOpen(userId);
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC,"createdAt"));
        return PageResult.of(transactionRepository.findByUserId(userId, pageable).map(WalletTransactionResponse::from));
    }

    public List<UserRank> payoutRanking(Instant from, Instant to){
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("type").is(WalletTransactionType.PAYOUT)
                        .and("createdAt").gte(from).lt(to)),
                Aggregation.group("userId").sum("amount").as("amount"),
                Aggregation.stage("""
                        { $setWindowFields: { sortBy: { amount: -1 }, output: { rank: { $rank: { } } } } }
                        """),
                Aggregation.stage("""
                        { $sort: { rank: 1, _id: 1 } }
                        """));
                return mongoTemplate.aggregate(aggregation, WalletTransaction.class, UserRank.class).getMappedResults();
    }

    // 至少下注過一次的人，依餘額由高到低，同分同名次（1、2、2、4）
    public List<UserRank> balanceRanking(){
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.stage("""
                        { $lookup: {
                            from: "wallet_transactions",
                            localField: "userId",
                            foreignField: "userId",
                            pipeline: [ { $match: { type: "BET" } }, { $limit: 1 } ],
                            as: "bets"
                        } }
                        """),
                Aggregation.stage("""
                        { $match: { bets: { $ne: [] } } }
                        """),
                Aggregation.stage("""
                        { $setWindowFields: { sortBy: { balance: -1 }, output: { rank: { $rank: {} } } } }
                        """),
                Aggregation.stage("""
                        { $project: { _id: "$userId", amount: "$balance", rank: 1 } }
                        """),
                Aggregation.stage("""
                        { $sort: { rank: 1, _id: 1 } }
                        """));
        return mongoTemplate.aggregate(aggregation, Wallet.class, UserRank.class).getMappedResults();
    }

    // 扣款
    @Transactional
    public long debit(String userId, long amount, WalletTransactionType  type, String refId){
        Wallet wallet = mongoTemplate.findAndModify(
                Query.query(Criteria.where("userId").is(userId).and("balance").gte(amount)),
                new Update().inc("balance",-amount).set("updatedAt",now()),
                FindAndModifyOptions.options().returnNew(true),
                Wallet.class
        );
        if(wallet == null){
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINTS);
        }
        record(userId, type, -amount, wallet.getBalance(), refId);
        return wallet.getBalance();
    }

    // 加款，派彩
    @Transactional
    public long credit(String userId, long amount, WalletTransactionType type, String refId){
        Wallet wallet = mongoTemplate.findAndModify(
                Query.query(Criteria.where("userId").is(userId)),
                new Update().inc("balance",amount).set("updatedAt",now()),
                FindAndModifyOptions.options().returnNew(true),
                Wallet.class
        );
        if(wallet == null){
            throw new BusinessException(ErrorCode.NOT_FOUND,"錢包不存在: " + userId);
        }
        record(userId,type,amount,wallet.getBalance(),refId);
        return wallet.getBalance();
    }

    // 開戶
    private Wallet open(String userId){
        // 獎勵改了立刻生效：用最新的設定版本
        long bonus = settingsService.current().getBonuses().signupBonus();
        try{
            record(userId,WalletTransactionType.SIGNUP_BONUS, bonus, bonus, userId);
        }catch (DuplicateKeyException e){

        }

        Instant now = Instant.now();
        return mongoTemplate.findAndModify(
                Query.query(Criteria.where("userId").is(userId)),
                new Update().setOnInsert("balance",bonus).setOnInsert("createdAt",now).setOnInsert("updatedAt",now),
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                Wallet.class
        );
    }

    /**
     * 後台手動調整積分：amount 正數是加、負數是扣（扣到不夠是 40902）。
     * refId 由後台每次送出時產生（requestId），跟 type 一起有唯一索引：同一個 refId 重送會丟 DuplicateKeyException，
     * 整個交易（包括餘額的變更）會回滾，所以雙擊也只會調整一次。
     */
    @Transactional
    public WalletTransaction adjust(String userId, long amount, String refId, String note) {
        if (amount == 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "調整金額不能是 0");
        }
        Criteria criteria = Criteria.where("userId").is(userId);
        if (amount < 0) {
            criteria = criteria.and("balance").gte(-amount);
        }
        Wallet wallet = mongoTemplate.findAndModify(
                Query.query(criteria),
                new Update().inc("balance", amount).set("updatedAt", now()),
                FindAndModifyOptions.options().returnNew(true),
                Wallet.class);
        if (wallet == null) {
            if (walletRepository.findByUserId(userId).isEmpty()) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "錢包不存在: " + userId);
            }
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINTS);
        }
        return record(userId, WalletTransactionType.ADJUSTMENT, amount, wallet.getBalance(), refId, note);
    }

    /** 這些人的餘額（後台的玩家列表）；沒有錢包的人不會出現 */
    public Map<String, Long> balances(Collection<String> userIds) {
        return mongoTemplate.find(Query.query(Criteria.where("userId").in(userIds)), Wallet.class).stream()
                .collect(Collectors.toMap(Wallet::getUserId, Wallet::getBalance));
    }

    /** 某人的流水（後台用，含 note），由新到舊；不會幫沒有錢包的人開戶 */
    public Page<WalletTransaction> transactionPage(String userId, int page, int size) {
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return transactionRepository.findByUserId(userId, pageable);
    }

    /** 匯出某人的流水（後台），由新到舊，最多 limit 筆 */
    public Limited<WalletTransaction> exportTransactions(String userId, int limit) {
        Query query = Query.query(Criteria.where("userId").is(userId));
        long total = mongoTemplate.count(query, WalletTransaction.class);
        List<WalletTransaction> rows = mongoTemplate.find(
                query.with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(limit), WalletTransaction.class);
        return new Limited<>(rows, total);
    }

    private void record(String userId, WalletTransactionType type, long amount, long balanceAfter, String refId){
        record(userId, type, amount, balanceAfter, refId, null);
    }

    private WalletTransaction record(String userId, WalletTransactionType type, long amount, long balanceAfter, String refId, String note){
        WalletTransaction tx = new WalletTransaction();
        tx.setUserId(userId);
        tx.setType(type);
        tx.setAmount(amount);
        tx.setBalanceAfter(balanceAfter);
        tx.setRefId(refId);
        tx.setNote(note);
        return transactionRepository.insert(tx);
    }

    private static Instant now(){
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
