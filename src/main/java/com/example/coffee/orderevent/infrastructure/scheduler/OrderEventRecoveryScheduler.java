package com.example.coffee.orderevent.infrastructure.scheduler;

import com.example.coffee.orderevent.service.OrderEventRecoveryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventRecoveryScheduler {

    private final OrderEventRecoveryService recoveryService;

    @Scheduled(
            initialDelayString = "${app.outbox.recovery.delay:1m}",
            fixedDelayString = "${app.outbox.recovery.delay:1m}"
    )
    public void recover() {
        try {
            recoveryService.recover();
        } catch (Exception exception) {
            log.error("Outbox recovery scheduler failed", exception);
        }
    }
}
