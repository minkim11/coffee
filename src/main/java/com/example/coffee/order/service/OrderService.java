package com.example.coffee.order.service;

import com.example.coffee.order.dto.OrderRequest;
import com.example.coffee.order.dto.OrderResponse;
import com.example.coffee.user.infrastructure.redis.UserLockManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderService {

    private final UserLockManager userLockManager;
    private final OrderTransactionService transactionService;

    public OrderResponse placeOrder(OrderRequest request) {
        return userLockManager.executeWithLock(
                request.userId(),
                () -> transactionService.placeOrder(request.userId(), request.menuId())
        );
    }
}
