package com.example.coffee.orderevent.repository;

import com.example.coffee.orderevent.entity.OrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {
}
