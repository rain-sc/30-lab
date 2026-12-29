package com.thirtylab.account.service;

import com.thirtylab.account.model.User;
import com.thirtylab.account.repository.UserRepository;
import com.thirtylab.common.MongoDates;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Map;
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

    /** [from, to) 之間註冊的人數（後台儀表板） */
    public long countRegistered(Instant from, Instant to) {
        return mongoTemplate.count(Query.query(Criteria.where("createdAt").gte(from).lt(to)), User.class);
    }

    /** 每天（依 zone 的日期 yyyy-MM-dd）的新註冊人數；沒有人註冊的天不會出現 */
    public Map<String, Long> dailyRegistrations(Instant from, Instant to, ZoneId zone) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("createdAt").gte(from).lt(to)),
                Aggregation.stage(new Document("$group", new Document()
                        .append("_id", MongoDates.dayOf("$createdAt", zone))
                        .append("count", new Document("$sum", 1)))));
        return mongoTemplate.aggregate(aggregation, User.class, Document.class).getMappedResults().stream()
                .collect(Collectors.toMap(d -> d.getString("_id"), d -> ((Number) d.get("count")).longValue()));
    }
}
