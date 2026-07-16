package com.example.coffee.orderevent.service;

import com.example.coffee.orderevent.dto.OrderEventPublication;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OrderEventStatusService {

    private final OrderEventRepository orderEventRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<OrderEventPublication> claim(Long eventId) {
        if (orderEventRepository.claimForPublication(eventId) == 0) {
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
        event.markFailed();
    }

    private OrderEvent findEvent(Long eventId) {
        return orderEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Order event not found."));
    }
}
