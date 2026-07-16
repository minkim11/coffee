package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.entity.OrderEventStatus;
import com.example.coffee.orderevent.infrastructure.scheduler.OutboxRecoveryProperties;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventRecoveryQueryService {

    private final OrderEventRepository orderEventRepository;
    private final OutboxRecoveryProperties recoveryProperties;

    @Transactional(readOnly = true)
    public List<Long> findCandidateIds() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
        return orderEventRepository.findRecoveryCandidateIds(
                OrderEventStatus.PENDING,
                OrderEventStatus.FAILED,
                now.minus(recoveryProperties.pendingGracePeriod()),
                now,
                recoveryProperties.maxRetries(),
                PageRequest.of(0, recoveryProperties.batchSize())
        );
    }
}
