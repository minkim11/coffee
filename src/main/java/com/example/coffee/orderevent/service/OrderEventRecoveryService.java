package com.example.coffee.orderevent.service;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class OrderEventRecoveryService {

    private final OrderEventRecoveryQueryService queryService;
    private final OrderEventStatusService statusService;
    private final OrderEventPublicationService publicationService;
    private final Executor taskExecutor;

    public OrderEventRecoveryService(
            OrderEventRecoveryQueryService queryService,
            OrderEventStatusService statusService,
            OrderEventPublicationService publicationService,
            @Qualifier("applicationTaskExecutor") Executor taskExecutor
    ) {
        this.queryService = queryService;
        this.statusService = statusService;
        this.publicationService = publicationService;
        this.taskExecutor = taskExecutor;
    }

    public void recover() {
        int recoveredProcessingCount = statusService.recoverStaleProcessing();
        List<Long> candidateIds = queryService.findCandidateIds();

        if (candidateIds.isEmpty()) {
            log.debug(
                    "Outbox recovery completed without candidates: recoveredProcessing={}",
                    recoveredProcessingCount
            );
            return;
        }

        int submittedCount = 0;
        for (Long eventId : candidateIds) {
            try {
                taskExecutor.execute(() -> publishSafely(eventId));
                submittedCount++;
            } catch (RejectedExecutionException exception) {
                log.warn("Outbox recovery task rejected: eventId={}", eventId);
            }
        }

        log.info(
                "Outbox recovery tasks submitted: candidates={}, submitted={}, recoveredProcessing={}",
                candidateIds.size(),
                submittedCount,
                recoveredProcessingCount
        );
    }

    private void publishSafely(Long eventId) {
        try {
            publicationService.publish(eventId);
        } catch (Exception exception) {
            log.error("Outbox recovery publication task failed unexpectedly: eventId={}", eventId, exception);
        }
    }

}
