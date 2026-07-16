package com.example.coffee.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.order.dto.OrderResponse;
import com.example.coffee.order.entity.Order;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.entity.OrderEventStatus;
import com.example.coffee.orderevent.dto.OrderEventCreated;
import com.example.coffee.orderevent.infrastructure.json.OrderEventPayloadSerializer;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.entity.PointHistoryType;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class OrderTransactionServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private MenuRepository menuRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private PointHistoryRepository pointHistoryRepository;
    @Mock
    private OrderEventRepository orderEventRepository;
    @Mock
    private OrderEventPayloadSerializer payloadSerializer;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @InjectMocks
    private OrderTransactionService transactionService;

    @Test
    @DisplayName("주문 성공 시 포인트를 차감하고 USE 이력과 PENDING 이벤트를 저장한다")
    void placesOrderAndSavesHistoryAndPendingEvent() {
        User user = createUser(5_000L);
        Menu menu = createMenu(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(menuRepository.findById(2L)).thenReturn(Optional.of(menu));
        when(orderRepository.saveAndFlush(any(Order.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(orderEventRepository.save(any(OrderEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(payloadSerializer.serialize(any())).thenReturn("{\"orderId\":100}");

        OrderResponse response = transactionService.placeOrder(1L, 2L);

        ArgumentCaptor<PointHistory> historyCaptor = ArgumentCaptor.forClass(PointHistory.class);
        ArgumentCaptor<OrderEvent> eventCaptor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(pointHistoryRepository).save(historyCaptor.capture());
        verify(orderEventRepository).save(eventCaptor.capture());
        verify(applicationEventPublisher).publishEvent(any(OrderEventCreated.class));

        PointHistory history = historyCaptor.getValue();
        OrderEvent event = eventCaptor.getValue();
        assertThat(response.totalPrice()).isEqualTo(4_500L);
        assertThat(response.balance()).isEqualTo(500L);
        assertThat(history.getType()).isEqualTo(PointHistoryType.USE);
        assertThat(history.getAmount()).isEqualTo(4_500L);
        assertThat(history.getBalanceAfter()).isEqualTo(500L);
        assertThat(history.getOrder()).isSameAs(event.getOrder());
        assertThat(event.getStatus()).isEqualTo(OrderEventStatus.PENDING);
        assertThat(event.getPayload()).isEqualTo("{\"orderId\":100}");
    }

    @Test
    @DisplayName("존재하지 않는 사용자의 주문은 USER_NOT_FOUND 예외를 발생시킨다")
    void rejectsUnknownUser() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertBusinessError(
                () -> transactionService.placeOrder(99L, 2L),
                ErrorCode.USER_NOT_FOUND
        );
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("존재하지 않는 메뉴의 주문은 MENU_NOT_FOUND 예외를 발생시킨다")
    void rejectsUnknownMenu() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(createUser(5_000L)));
        when(menuRepository.findById(99L)).thenReturn(Optional.empty());

        assertBusinessError(
                () -> transactionService.placeOrder(1L, 99L),
                ErrorCode.MENU_NOT_FOUND
        );
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("판매 중단 메뉴의 주문은 MENU_NOT_AVAILABLE 예외를 발생시킨다")
    void rejectsUnavailableMenu() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(createUser(5_000L)));
        when(menuRepository.findById(2L)).thenReturn(Optional.of(createMenu(false)));

        assertBusinessError(
                () -> transactionService.placeOrder(1L, 2L),
                ErrorCode.MENU_NOT_AVAILABLE
        );
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("잔액이 부족한 주문은 POINT_NOT_ENOUGH 예외를 발생시킨다")
    void rejectsOrderWhenPointIsNotEnough() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(createUser(4_000L)));
        when(menuRepository.findById(2L)).thenReturn(Optional.of(createMenu(true)));

        assertBusinessError(
                () -> transactionService.placeOrder(1L, 2L),
                ErrorCode.POINT_NOT_ENOUGH
        );
        verify(orderRepository, never()).save(any());
    }

    private User createUser(Long point) {
        return User.builder().nickname("tester").point(point).build();
    }

    private Menu createMenu(boolean available) {
        return Menu.builder()
                .name("Cafe Latte")
                .price(4_500L)
                .available(available)
                .build();
    }

    private void assertBusinessError(Runnable action, ErrorCode expectedErrorCode) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(expectedErrorCode));
    }
}
