package com.example.coffee.orderevent.infrastructure.kafka;

import com.example.coffee.orderevent.dto.OrderCompletedEventMessage;
import com.example.coffee.orderevent.service.ExternalPlatformDeliveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExternalPlatformEventConsumer {

    private final OrderCompletedEventReader eventReader;
    private final ExternalPlatformDeliveryService deliveryService;

    @KafkaListener(
            topics = "${app.kafka.order-event.topic}",
            groupId = "${app.kafka.external-platform.group-id}",
            containerFactory = "externalPlatformKafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, String> record) {
        OrderCompletedEventMessage event = eventReader.read(record);

        log.info(
                "External platform event received. eventId={}, orderId={}, topic={}, "
                        + "partition={}, offset={}",
                event.eventId(),
                event.payload().orderId(),
                record.topic(),
                record.partition(),
                record.offset()
        );
        deliveryService.deliver(event.eventId(), event.payload());
    }
}
