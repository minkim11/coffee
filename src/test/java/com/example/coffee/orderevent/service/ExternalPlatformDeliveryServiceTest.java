package com.example.coffee.orderevent.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.orderevent.dto.ExternalPlatformOrderRequest;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import com.example.coffee.orderevent.infrastructure.http.ExternalPlatformClient;
import com.example.coffee.orderevent.infrastructure.http.ExternalPlatformRetryableException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExternalPlatformDeliveryServiceTest {

    @Mock
    private ExternalPlatformDeliveryStatusService statusService;
    @Mock
    private ExternalPlatformClient externalPlatformClient;

    private ExternalPlatformDeliveryService deliveryService;

    @BeforeEach
    void setUp() {
        deliveryService = new ExternalPlatformDeliveryService(
                statusService,
                externalPlatformClient
        );
    }

    @Test
    @DisplayName("외부 API 전송이 성공하면 외부 전송 상태를 SENT로 변경한다")
    void marksDeliveryAsSentAfterSuccessfulRequest() {
        OrderCompletedEventPayload payload = payload();
        ExternalPlatformOrderRequest request = ExternalPlatformOrderRequest.from(payload);
        when(statusService.claim(100L)).thenReturn(ExternalPlatformDeliveryClaim.CLAIMED);
        when(externalPlatformClient.send(100L, request)).thenReturn(202);

        deliveryService.deliver(10L, payload);

        verify(statusService).markSent(100L);
        verify(statusService, never()).markFailed(100L);
    }

    @Test
    @DisplayName("이미 전송 완료한 주문 이벤트는 외부 API를 다시 호출하지 않는다")
    void skipsRequestWhenDeliveryWasAlreadySent() {
        when(statusService.claim(100L))
                .thenReturn(ExternalPlatformDeliveryClaim.ALREADY_SENT);

        deliveryService.deliver(10L, payload());

        verify(externalPlatformClient, never()).send(
                org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.any()
        );
        verify(statusService, never()).markSent(100L);
    }

    @Test
    @DisplayName("외부 API 전송이 실패하면 FAILED로 변경하고 Kafka 재시도를 위해 예외를 전달한다")
    void marksDeliveryAsFailedAndPropagatesRequestFailure() {
        OrderCompletedEventPayload payload = payload();
        ExternalPlatformOrderRequest request = ExternalPlatformOrderRequest.from(payload);
        when(statusService.claim(100L)).thenReturn(ExternalPlatformDeliveryClaim.CLAIMED);
        when(externalPlatformClient.send(100L, request))
                .thenThrow(new ExternalPlatformRetryableException("timeout"));

        assertThatThrownBy(() -> deliveryService.deliver(10L, payload))
                .isInstanceOf(ExternalPlatformRetryableException.class);

        verify(statusService).markFailed(100L);
        verify(statusService, never()).markSent(100L);
    }

    private OrderCompletedEventPayload payload() {
        return new OrderCompletedEventPayload(
                100L,
                1L,
                2L,
                4_500L,
                LocalDateTime.of(2026, 7, 16, 10, 0)
        );
    }
}
