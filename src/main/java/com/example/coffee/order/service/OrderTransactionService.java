package com.example.coffee.order.service;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.order.dto.OrderResponse;
import com.example.coffee.order.entity.Order;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import com.example.coffee.orderevent.dto.OrderEventCreated;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.infrastructure.json.OrderEventPayloadSerializer;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderTransactionService {

    private final UserRepository userRepository;
    private final MenuRepository menuRepository;
    private final OrderRepository orderRepository;
    private final PointHistoryRepository pointHistoryRepository;
    private final OrderEventRepository orderEventRepository;
    private final OrderEventPayloadSerializer payloadSerializer;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public OrderResponse placeOrder(Long userId, Long menuId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        Menu menu = menuRepository.findById(menuId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MENU_NOT_FOUND));

        menu.validateAvailable();
        user.usePoint(menu.getPrice());

        Order order = orderRepository.saveAndFlush(Order.create(user, menu));
        String payload = payloadSerializer.serialize(OrderCompletedEventPayload.from(order));

        pointHistoryRepository.save(PointHistory.use(user, order, order.getTotalPrice()));
        OrderEvent orderEvent = orderEventRepository.save(OrderEvent.pending(order, payload));
        applicationEventPublisher.publishEvent(new OrderEventCreated(orderEvent.getId()));

        return OrderResponse.from(order, user.getPoint());
    }
}
