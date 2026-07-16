package com.example.coffee.point.entity;

import com.example.coffee.global.entity.BaseEntity;
import com.example.coffee.order.entity.Order;
import com.example.coffee.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "point_histories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointHistory extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PointHistoryType type;

    @Column(nullable = false)
    private Long amount;

    @Column(nullable = false)
    private Long balanceAfter;

    private PointHistory(
            User user,
            Order order,
            PointHistoryType type,
            Long amount,
            Long balanceAfter
    ) {
        this.user = user;
        this.order = order;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
    }

    public static PointHistory charge(User user, Long amount) {
        return new PointHistory(
                user,
                null,
                PointHistoryType.CHARGE,
                amount,
                user.getPoint()
        );
    }

    public static PointHistory use(User user, Order order, Long amount) {
        return new PointHistory(
                user,
                order,
                PointHistoryType.USE,
                amount,
                user.getPoint()
        );
    }
}
