package com.example.coffee.orderevent.service;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderEventRecoveryServiceTest {

    @Mock
    private OrderEventRecoveryQueryService queryService;
    @Mock
    private OrderEventStatusService statusService;
    @Mock
    private OrderEventPublicationService publicationService;

    private OrderEventRecoveryService recoveryService;

    @BeforeEach
    void setUp() {
        Executor directExecutor = Runnable::run;
        recoveryService = new OrderEventRecoveryService(
                queryService,
                statusService,
                publicationService,
                directExecutor
        );
    }

    @Test
    @DisplayName("정체 이벤트를 복구한 뒤 모든 후보 ID를 공통 발행 서비스에 전달한다")
    void recoversStaleEventsAndPublishesCandidates() {
        when(statusService.recoverStaleProcessing()).thenReturn(2);
        when(queryService.findCandidateIds()).thenReturn(List.of(1L, 2L, 3L));

        recoveryService.recover();

        verify(publicationService).publish(1L);
        verify(publicationService).publish(2L);
        verify(publicationService).publish(3L);
    }

    @Test
    @DisplayName("한 이벤트 발행 작업의 예외가 다음 후보의 발행을 중단하지 않는다")
    void continuesWhenOnePublicationTaskFails() {
        when(queryService.findCandidateIds()).thenReturn(List.of(1L, 2L, 3L));
        org.mockito.Mockito.doThrow(new IllegalStateException("failure"))
                .when(publicationService).publish(2L);

        recoveryService.recover();

        verify(publicationService).publish(1L);
        verify(publicationService).publish(2L);
        verify(publicationService).publish(3L);
    }

    @Test
    @DisplayName("복구 후보가 없으면 발행 서비스를 호출하지 않는다")
    void skipsPublicationWhenNoCandidatesExist() {
        when(queryService.findCandidateIds()).thenReturn(List.of());

        recoveryService.recover();

        verify(publicationService, never()).publish(org.mockito.ArgumentMatchers.anyLong());
    }
}
