package com.example.coffee.orderevent.infrastructure.kafka;

import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import com.example.coffee.orderevent.service.ExternalPlatformDeliveryService;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExternalPlatformEventConsumer {

    private static final String EVENT_ID_HEADER = "eventId";
    private static final String EVENT_TYPE_HEADER = "eventType";
    private static final String EVENT_VERSION_HEADER = "eventVersion";
    private static final String SUPPORTED_EVENT_TYPE = "ORDER_COMPLETED";
    private static final String SUPPORTED_EVENT_VERSION = "1";

    private final ObjectMapper objectMapper;
    private final ExternalPlatformDeliveryService deliveryService;

    @KafkaListener(
            topics = "${app.kafka.order-event.topic}",
            groupId = "${app.kafka.external-platform.group-id}",
            containerFactory = "externalPlatformKafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, String> record) {
        Long eventId = parseEventId(requiredHeader(record, EVENT_ID_HEADER));
        validateHeader(record, EVENT_TYPE_HEADER, SUPPORTED_EVENT_TYPE);
        validateHeader(record, EVENT_VERSION_HEADER, SUPPORTED_EVENT_VERSION);
        OrderCompletedEventPayload payload = parsePayload(record.value());
        validatePayload(record.key(), payload);

        log.info(
                "External platform event received. eventId={}, orderId={}, topic={}, "
                        + "partition={}, offset={}",
                eventId,
                payload.orderId(),
                record.topic(),
                record.partition(),
                record.offset()
        );
        deliveryService.deliver(eventId, payload);
    }

    private String requiredHeader(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null || header.value() == null) {
            throw new InvalidOrderCompletedEventException(
                    "Required Kafka header is missing. name=" + name
            );
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }

    private void validateHeader(
            ConsumerRecord<String, String> record,
            String name,
            String expectedValue
    ) {
        String actualValue = requiredHeader(record, name);
        if (!expectedValue.equals(actualValue)) {
            throw new InvalidOrderCompletedEventException(
                    "Unsupported Kafka header. name=" + name + ", value=" + actualValue
            );
        }
    }

    private Long parseEventId(String value) {
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new InvalidOrderCompletedEventException(
                    "Kafka eventId header must be a number.",
                    exception
            );
        }
    }

    private OrderCompletedEventPayload parsePayload(String value) {
        if (value == null || value.isBlank()) {
            throw new InvalidOrderCompletedEventException("Kafka event payload is empty.");
        }
        try {
            return objectMapper.readValue(value, OrderCompletedEventPayload.class);
        } catch (JacksonException exception) {
            throw new InvalidOrderCompletedEventException(
                    "Kafka event payload is invalid.",
                    exception
            );
        }
    }

    private void validatePayload(String messageKey, OrderCompletedEventPayload payload) {
        if (payload.orderId() == null
                || payload.orderId() < 1
                || payload.userId() == null
                || payload.userId() < 1
                || payload.menuId() == null
                || payload.menuId() < 1
                || payload.totalPrice() == null
                || payload.totalPrice() < 1
                || payload.createdAt() == null) {
            throw new InvalidOrderCompletedEventException(
                    "Kafka event payload contains invalid values."
            );
        }
        if (!payload.orderId().toString().equals(messageKey)) {
            throw new InvalidOrderCompletedEventException(
                    "Kafka message key does not match payload orderId."
            );
        }
    }
}
