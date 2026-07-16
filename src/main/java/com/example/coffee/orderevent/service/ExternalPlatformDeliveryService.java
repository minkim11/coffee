package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.dto.ExternalPlatformOrderRequest;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import com.example.coffee.orderevent.infrastructure.http.ExternalPlatformClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExternalPlatformDeliveryService {

    private final ExternalPlatformDeliveryStatusService statusService;
    private final ExternalPlatformClient externalPlatformClient;

    public void deliver(Long eventId, OrderCompletedEventPayload payload) {
        Long orderId = payload.orderId();
        if (statusService.claim(orderId) == ExternalPlatformDeliveryClaim.ALREADY_SENT) {
            log.info(
                    "External platform delivery skipped because it was already sent. "
                            + "eventId={}, orderId={}",
                    eventId,
                    orderId
            );
            return;
        }

        try {
            int httpStatus = externalPlatformClient.send(
                    orderId,
                    ExternalPlatformOrderRequest.from(payload)
            );
            statusService.markSent(orderId);
            log.info(
                    "External platform delivery succeeded. eventId={}, orderId={}, httpStatus={}",
                    eventId,
                    orderId,
                    httpStatus
            );
        } catch (RuntimeException exception) {
            statusService.markFailed(orderId);
            log.warn(
                    "External platform delivery failed. eventId={}, orderId={}, exceptionType={}",
                    eventId,
                    orderId,
                    exception.getClass().getSimpleName()
            );
            throw exception;
        }
    }
}
