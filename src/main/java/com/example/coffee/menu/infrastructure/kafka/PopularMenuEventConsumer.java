package com.example.coffee.menu.infrastructure.kafka;

import com.example.coffee.menu.service.PopularMenuAggregationService;
import com.example.coffee.orderevent.dto.OrderCompletedEventMessage;
import com.example.coffee.orderevent.infrastructure.kafka.OrderCompletedEventReader;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PopularMenuEventConsumer {

    private final OrderCompletedEventReader eventReader;
    private final PopularMenuAggregationService aggregationService;

    @KafkaListener(
            topics = "${app.kafka.order-event.topic}",
            groupId = "${app.kafka.popular-menu.group-id}",
            containerFactory = "popularMenuKafkaListenerContainerFactory"
    )
    public void consume(ConsumerRecord<String, String> record) {
        OrderCompletedEventMessage event = eventReader.read(record);
        aggregationService.aggregate(event.eventId(), event.payload());
    }
}
