package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.dto.KafkaPublishResult;
import com.example.coffee.orderevent.dto.OrderEventPublication;
import com.example.coffee.orderevent.infrastructure.kafka.KafkaOrderEventProperties;
import com.example.coffee.orderevent.infrastructure.kafka.OrderEventKafkaPublisher;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderEventPublicationService {

    private final OrderEventStatusService statusService;
    private final OrderEventKafkaPublisher kafkaPublisher;
    private final KafkaOrderEventProperties properties;

    public void publish(Long eventId) {
        OrderEventPublication event = null;
        try {
            Optional<OrderEventPublication> claimedEvent = statusService.claim(eventId);
            if (claimedEvent.isEmpty()) {
                log.debug("Order event claim skipped: eventId={}", eventId);
                return;
            }

            event = claimedEvent.get();
            KafkaPublishResult result = kafkaPublisher.publish(event);
            statusService.markSent(event.eventId());
            log.info(
                    "Order event published: eventId={}, orderId={}, topic={}, partition={}, offset={}",
                    event.eventId(),
                    event.orderId(),
                    properties.topic(),
                    result.partition(),
                    result.offset()
            );
        } catch (Exception exception) {
            handlePublicationFailure(eventId, event, exception);
        }
    }

    private void handlePublicationFailure(
            Long eventId,
            OrderEventPublication event,
            Exception publicationException
    ) {
        if (event != null) {
            try {
                statusService.markFailed(event.eventId());
            } catch (Exception statusException) {
                publicationException.addSuppressed(statusException);
            }
            logFailure(event.eventId(), event.orderId(), publicationException);
            return;
        }

        logFailure(eventId, null, publicationException);
    }

    private void logFailure(Long eventId, Long orderId, Exception publicationException) {
        log.error(
                "Order event publication failed: eventId={}, orderId={}, exceptionType={}",
                eventId,
                orderId,
                publicationException.getClass().getSimpleName(),
                publicationException
        );
    }
}
