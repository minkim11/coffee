package com.example.coffee.orderevent.entity;

import com.example.coffee.global.entity.BaseEntity;
import com.example.coffee.order.entity.Order;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "order_events")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderEventStatus status;

    private OrderEvent(Order order, String payload, OrderEventStatus status) {
        this.order = order;
        this.payload = payload;
        this.status = status;
    }

    public static OrderEvent pending(Order order, String payload) {
        return new OrderEvent(order, payload, OrderEventStatus.PENDING);
    }

    public void markSent() {
        validateProcessingStatus();
        status = OrderEventStatus.SENT;
    }

    public void markFailed() {
        validateProcessingStatus();
        status = OrderEventStatus.FAILED;
    }

    private void validateProcessingStatus() {
        if (status != OrderEventStatus.PROCESSING) {
            throw new IllegalStateException("Order event must be processing.");
        }
    }
}
