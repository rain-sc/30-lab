package com.thirtylab.config;


import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(
        String bootstrapUsername,
        String bootstrapPassword,
        Duration tokenTtl,
        String cookieName) {
}
