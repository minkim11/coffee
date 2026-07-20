package com.example.coffee.menu.infrastructure.redis;

import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.popular-menu.aggregation")
public record PopularMenuAggregationProperties(
        int retentionDays,
        ZoneId timeZone,
        Duration futureTolerance
) {

    public PopularMenuAggregationProperties {
        if (retentionDays < 1) {
            throw new IllegalArgumentException("Popular menu retention days must be at least 1.");
        }
        if (timeZone == null) {
            throw new IllegalArgumentException("Popular menu time zone is required.");
        }
        if (futureTolerance == null || futureTolerance.isNegative()) {
            throw new IllegalArgumentException(
                    "Popular menu future tolerance must not be negative."
            );
        }
    }
}
