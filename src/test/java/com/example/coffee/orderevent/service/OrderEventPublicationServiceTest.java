package com.example.coffee.orderevent.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.orderevent.dto.KafkaPublishResult;
import com.example.coffee.orderevent.dto.OrderEventPublication;
import com.example.coffee.orderevent.infrastructure.kafka.KafkaOrderEventProperties;
import com.example.coffee.orderevent.infrastructure.kafka.OrderEventKafkaPublisher;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderEventPublicationServiceTest {

    @Mock
    private OrderEventStatusService statusService;
    @Mock
    private OrderEventKafkaPublisher kafkaPublisher;

    private OrderEventPublicationService publicationService;

    @BeforeEach
    void setUp() {
        publicationService = new OrderEventPublicationService(
                statusService,
                kafkaPublisher,
                new KafkaOrderEventProperties("coffee.order.completed.v1", Duration.ofSeconds(5))
        );
    }

    @Test
    @DisplayName("선점한 이벤트의 Kafka Ack가 성공하면 SENT로 변경한다")
    void marksClaimedEventAsSentAfterKafkaAck() {
        OrderEventPublication event = new OrderEventPublication(10L, 100L, "{\"orderId\":100}");
        when(statusService.claim(10L)).thenReturn(Optional.of(event));
        when(kafkaPublisher.publish(event)).thenReturn(new KafkaPublishResult(1, 20L));

        publicationService.publish(10L);

        verify(statusService).markSent(10L);
        verify(statusService, never()).markFailed(10L);
    }

    @Test
    @DisplayName("이벤트 선점에 실패하면 Kafka 발행을 수행하지 않는다")
    void skipsKafkaWhenClaimFails() {
        when(statusService.claim(10L)).thenReturn(Optional.empty());

        publicationService.publish(10L);

        verify(kafkaPublisher, never()).publish(org.mockito.ArgumentMatchers.any());
        verify(statusService, never()).markSent(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("Kafka 발행 실패 시 FAILED로 변경하고 예외를 외부로 전파하지 않는다")
    void marksEventAsFailedWithoutPropagatingException() {
        OrderEventPublication event = new OrderEventPublication(10L, 100L, "{\"orderId\":100}");
        when(statusService.claim(10L)).thenReturn(Optional.of(event));
        when(kafkaPublisher.publish(event)).thenThrow(new IllegalStateException("kafka failure"));

        assertThatCode(() -> publicationService.publish(10L))
                .doesNotThrowAnyException();

        verify(statusService).markFailed(10L);
        verify(statusService, never()).markSent(10L);
    }

    @Test
    @DisplayName("Outbox 선점 중 DB 예외가 발생해도 비동기 발행 예외를 외부로 전파하지 않는다")
    void doesNotPropagateClaimFailure() {
        when(statusService.claim(10L)).thenThrow(new IllegalStateException("database failure"));

        assertThatCode(() -> publicationService.publish(10L))
                .doesNotThrowAnyException();

        verify(kafkaPublisher, never()).publish(org.mockito.ArgumentMatchers.any());
        verify(statusService, never()).markFailed(org.mockito.ArgumentMatchers.anyLong());
    }
}
