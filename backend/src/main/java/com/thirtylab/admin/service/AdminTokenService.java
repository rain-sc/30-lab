package com.thirtylab.admin.service;

import com.thirtylab.admin.model.Admin;
import com.thirtylab.config.AdminProperties;
import com.thirtylab.config.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * 管理員的 JWT 和 Redis session。
 * 跟玩家共用簽名密鑰，靠 type=admin 區分：玩家的 filter 不認 admin token，後台的 filter 只認 admin token。
 */
@Service
public class AdminTokenService {

    public static final String TYPE_CLAIM = "type";
    public static final String TYPE_ADMIN = "admin";
    public static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final Duration ttl;
    private final StringRedisTemplate redis;

    public AdminTokenService(AuthProperties authProperties, AdminProperties adminProperties, StringRedisTemplate redis) {
        this.key = Keys.hmacShaKeyFor(authProperties.jwtSecret().getBytes(StandardCharsets.UTF_8));
        this.ttl = adminProperties.tokenTtl();
        this.redis = redis;
    }

    /** 建立新的 session（同一個管理員之前的 session 會被取代），回傳 JWT。 */
    public String start(Admin admin) {
        String sessionId = UUID.randomUUID().toString();
        redis.opsForValue().set(key(admin.getId()), sessionId, ttl);

        Instant now = Instant.now();
        return Jwts.builder()
                .subject(admin.getId())
                .id(sessionId)
                .claim(TYPE_CLAIM, TYPE_ADMIN)
                .claim(ROLE_CLAIM, admin.getRole().name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }

    public String currentSession(String adminId) {
        return redis.opsForValue().get(key(adminId));
    }

    /** 登出、停用時呼叫：之後這個管理員的 token 都會失效。 */
    public void end(String adminId) {
        redis.delete(key(adminId));
    }

    private static String key(String adminId) {
        return "admin-session:" + adminId;
    }
}
