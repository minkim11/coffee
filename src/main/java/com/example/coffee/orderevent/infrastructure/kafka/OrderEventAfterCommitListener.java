package com.example.coffee.orderevent.infrastructure.kafka;

import com.example.coffee.orderevent.dto.OrderEventCreated;
import com.example.coffee.orderevent.service.OrderEventPublicationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
public class OrderEventAfterCommitListener {

    private final OrderEventPublicationService publicationService;

    @Async("applicationTaskExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handle(OrderEventCreated event) {
        publicationService.publish(event.eventId());
    }
}
