package com.example.coffee.menu.infrastructure.kafka;

import com.example.coffee.menu.service.InvalidPopularMenuEventTimeException;
import com.example.coffee.orderevent.infrastructure.kafka.InvalidOrderCompletedEventException;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Configuration
@EnableConfigurationProperties(PopularMenuConsumerProperties.class)
public class PopularMenuConsumerConfig {

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, String>
            popularMenuKafkaListenerContainerFactory(
                    ConsumerFactory<String, String> consumerFactory,
                    KafkaTemplate<String, String> kafkaTemplate,
                    PopularMenuConsumerProperties properties
            ) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, exception) -> {
                    log.error(
                            "Popular menu event moved to DLT. topic={}, partition={}, "
                                    + "offset={}, dltTopic={}, exceptionType={}",
                            record.topic(),
                            record.partition(),
                            record.offset(),
                            properties.dltTopic(),
                            exception.getClass().getSimpleName()
                    );
                    return new TopicPartition(properties.dltTopic(), record.partition());
                }
        );
        recoverer.setFailIfSendResultIsError(true);

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                recoverer,
                new FixedBackOff(
                        properties.retryBackoff().toMillis(),
                        properties.maxAttempts() - 1L
                )
        );
        errorHandler.addNotRetryableExceptions(
                InvalidOrderCompletedEventException.class,
                InvalidPopularMenuEventTimeException.class
        );

        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setBatchListener(false);
        factory.setCommonErrorHandler(errorHandler);
        factory.setAutoStartup(properties.autoStartup());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
