package com.example.coffee.orderevent.infrastructure.kafka;

import com.example.coffee.orderevent.dto.KafkaPublishResult;
import com.example.coffee.orderevent.dto.OrderEventPublication;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderEventKafkaPublisher {

    private static final String EVENT_ID_HEADER = "eventId";
    private static final String EVENT_TYPE_HEADER = "eventType";
    private static final String EVENT_VERSION_HEADER = "eventVersion";
    private static final String EVENT_TYPE = "ORDER_COMPLETED";
    private static final String EVENT_VERSION = "1";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final KafkaOrderEventProperties properties;

    public KafkaPublishResult publish(OrderEventPublication event) {
        ProducerRecord<String, String> record = createRecord(event);

        try {
            SendResult<String, String> result = kafkaTemplate.send(record)
                    .get(properties.publishTimeout().toMillis(), TimeUnit.MILLISECONDS);
            return new KafkaPublishResult(
                    result.getRecordMetadata().partition(),
                    result.getRecordMetadata().offset()
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kafka publication was interrupted.", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("Kafka publication failed.", exception);
        }
    }

    private ProducerRecord<String, String> createRecord(OrderEventPublication event) {
        RecordHeaders headers = new RecordHeaders();
        headers.add(new RecordHeader(EVENT_ID_HEADER, bytes(event.eventId())));
        headers.add(new RecordHeader(EVENT_TYPE_HEADER, bytes(EVENT_TYPE)));
        headers.add(new RecordHeader(EVENT_VERSION_HEADER, bytes(EVENT_VERSION)));

        return new ProducerRecord<>(
                properties.topic(),
                null,
                event.orderId().toString(),
                event.payload(),
                headers
        );
    }

    private byte[] bytes(Object value) {
        return value.toString().getBytes(StandardCharsets.UTF_8);
    }
}
