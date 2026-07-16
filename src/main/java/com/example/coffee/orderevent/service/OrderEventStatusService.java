package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.dto.OrderEventPublication;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.dto.OrderEventRetryTarget;
import com.example.coffee.orderevent.entity.OrderEventStatus;
import com.example.coffee.orderevent.infrastructure.scheduler.OutboxRecoveryProperties;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventStatusService {

    private final OrderEventRepository orderEventRepository;
    private final OutboxRecoveryProperties recoveryProperties;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<OrderEventPublication> claim(Long eventId) {
        LocalDateTime now = now();
        if (orderEventRepository.claimForPublication(
                eventId,
                recoveryProperties.maxRetries(),
                now
        ) == 0) {
            return Optional.empty();
        }
        return orderEventRepository.findById(eventId)
                .map(OrderEventPublication::from);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markSent(Long eventId) {
        OrderEvent event = findEvent(eventId);
        event.markSent();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(Long eventId) {
        OrderEvent event = findEvent(eventId);
        int nextRetryCount = event.getRetryCount() + 1;
        LocalDateTime nextRetryAt = nextRetryCount >= recoveryProperties.maxRetries()
                ? null
                : now().plus(recoveryProperties.retryDelay(nextRetryCount));
        event.markFailed(nextRetryAt, recoveryProperties.maxRetries());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recoverStaleProcessing() {
        LocalDateTime now = now();
        LocalDateTime threshold = now.minus(recoveryProperties.processingTimeout());
        List<OrderEventRetryTarget> targets = orderEventRepository.findStaleProcessingTargets(
                OrderEventStatus.PROCESSING,
                threshold,
                recoveryProperties.maxRetries(),
                org.springframework.data.domain.PageRequest.of(0, recoveryProperties.batchSize())
        );

        int recoveredCount = 0;
        for (OrderEventRetryTarget target : targets) {
            int nextRetryCount = target.retryCount() + 1;
            LocalDateTime nextRetryAt = nextRetryCount >= recoveryProperties.maxRetries()
                    ? null
                    : now.plus(recoveryProperties.retryDelay(nextRetryCount));
            recoveredCount += orderEventRepository.recoverStaleProcessing(
                    target.eventId(),
                    target.retryCount(),
                    nextRetryAt,
                    threshold,
                    now,
                    recoveryProperties.maxRetries(),
                    OrderEventStatus.PROCESSING,
                    OrderEventStatus.FAILED
            );
        }
        return recoveredCount;
    }

    private OrderEvent findEvent(Long eventId) {
        return orderEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Order event not found."));
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
