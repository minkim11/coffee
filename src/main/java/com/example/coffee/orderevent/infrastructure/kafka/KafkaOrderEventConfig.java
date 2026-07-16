package com.example.coffee.orderevent.infrastructure.kafka;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(KafkaOrderEventProperties.class)
public class KafkaOrderEventConfig {
}
