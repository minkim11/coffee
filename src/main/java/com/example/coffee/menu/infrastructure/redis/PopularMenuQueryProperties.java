package com.example.coffee.menu.infrastructure.redis;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.popular-menu.query")
public record PopularMenuQueryProperties(
        Duration cacheTtl,
        Duration aggregateTtl
) {

    public PopularMenuQueryProperties {
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            throw new IllegalArgumentException("Popular menu cache TTL must be positive.");
        }
        if (aggregateTtl == null || aggregateTtl.isZero() || aggregateTtl.isNegative()) {
            throw new IllegalArgumentException("Popular menu aggregate TTL must be positive.");
        }
    }
}
