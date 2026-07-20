package com.example.coffee.menu.infrastructure.redis;

import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PopularMenuAggregationProperties.class)
public class PopularMenuAggregationConfig {

    @Bean
    Clock popularMenuClock(PopularMenuAggregationProperties properties) {
        return Clock.system(properties.timeZone());
    }
}
