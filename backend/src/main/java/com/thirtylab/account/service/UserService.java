package com.thirtylab.account.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.repository.UserRepository;
import com.thirtylab.common.Limited;
import com.thirtylab.common.MongoDates;
import lombok.RequiredArgsConstructor;
import com.thirtylab.common.Pagination;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;

    public Map<String, String> nicknames(Collection<String> userIds){
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));
    }

    /** 依 id 一次查一批（後台的注單列表顯示帳號用） */
    public Map<String, User> byIds(Collection<String> userIds) {
        return userRepository.findAllById(userIds).stream().collect(Collectors.toMap(User::getId, u -> u));
    }

    public Optional<User> find(String userId) {
        return userRepository.findById(userId);
    }

    /**
     * 後台的玩家搜尋，依註冊時間由新到舊。
     * keyword：帳號開頭符合、暱稱包含（不分大小寫），或剛好是使用者 id；disabled：null = 全部
     */
    public Page<User> search(String keyword, Boolean disabled, Boolean bot, int page, int size) {
        Query query = searchQuery(keyword, disabled, bot);
        Pageable pageable = Pagination.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        long total = mongoTemplate.count(query, User.class);
        List<User> list = mongoTemplate.find(query.with(pageable), User.class);
        return new PageImpl<>(list, pageable, total);
    }

    /** 匯出：跟 search 一樣的條件和順序，最多 limit 筆 */
    public Limited<User> export(String keyword, Boolean disabled, Boolean bot, int limit) {
        Query query = searchQuery(keyword, disabled, bot);
        long total = mongoTemplate.count(query, User.class);
        List<User> rows = mongoTemplate.find(query.with(Sort.by(Sort.Direction.DESC, "createdAt")).limit(limit), User.class);
        return new Limited<>(rows, total);
    }

    private static Query searchQuery(String keyword, Boolean disabled, Boolean bot) {
        Query query = new Query();
        if (keyword != null && !keyword.isBlank()) {
            String k = keyword.strip();
            String escaped = escapeRegex(k);
            List<Criteria> any = new ArrayList<>(List.of(
                    Criteria.where("username").regex("^" + escaped.toLowerCase(Locale.ROOT)),
                    Criteria.where("nickname").regex(escaped, "i")));
            if (ObjectId.isValid(k)) {
                any.add(Criteria.where("_id").is(new ObjectId(k)));
            }
            query.addCriteria(new Criteria().orOperator(any));
        }
        if (disabled != null) {
            // 舊資料沒有 disabled 欄位：「啟用中」要用 ne(true) 才會包含它們
            query.addCriteria(disabled ? Criteria.where("disabled").is(true) : Criteria.where("disabled").ne(true));
        }
        if (bot != null) {
            // 同上：舊資料沒有 bot 欄位，「真人」要用 ne(true)
            query.addCriteria(bot ? Criteria.where("bot").is(true) : Criteria.where("bot").ne(true));
        }
        return query;
    }

    /** 停用 / 啟用；回傳更新後的使用者。停用後要不要踢下線由呼叫端決定（AuthService.kick） */
    public Optional<User> setDisabled(String userId, boolean disabled) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        Update update = new Update().set("disabled", disabled).set("disabledAt", disabled ? now : null).set("updatedAt", now);
        return Optional.ofNullable(mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(userId)), update,
                FindAndModifyOptions.options().returnNew(true), User.class));
    }

    /** 所有機器人帳號的 id（最多 100 個；報表排除機器人時用） */
    public List<String> botIds() {
        Query query = Query.query(Criteria.where("bot").is(true));
        query.fields().include("_id");
        return mongoTemplate.find(query, User.class).stream().map(User::getId).toList();
    }

    private static Criteria registeredBetween(Instant from, Instant to, boolean excludeBots) {
        Criteria c = Criteria.where("createdAt").gte(from).lt(to);
        return excludeBots ? c.and("bot").ne(true) : c;
    }

    /** 使用者輸入的字當成一般文字比對：把正規表示式的特殊字元都跳脫掉 */
    static String escapeRegex(String s) {
        return s.replaceAll("[\\\\^$.|?*+()\\[\\]{}]", "\\\\$0");
    }

    /** [from, to) 之間註冊的人數（後台儀表板） */
    public long countRegistered(Instant from, Instant to, boolean excludeBots) {
        return mongoTemplate.count(Query.query(registeredBetween(from, to, excludeBots)), User.class);
    }

    /** 每天（依 zone 的日期 yyyy-MM-dd）的新註冊人數；沒有人註冊的天不會出現 */
    public Map<String, Long> dailyRegistrations(Instant from, Instant to, ZoneId zone, boolean excludeBots) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(registeredBetween(from, to, excludeBots)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", MongoDates.dayOf("$createdAt", zone))
                        .append("count", new Document("$sum", 1)))));
        return mongoTemplate.aggregate(aggregation, User.class, Document.class).getMappedResults().stream()
                .collect(Collectors.toMap(d -> d.getString("_id"), d -> ((Number) d.get("count")).longValue()));
    }
}
