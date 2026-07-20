package com.example.coffee.user.entity;

import com.example.coffee.global.entity.BaseEntity;
import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String nickname;

    @Column(nullable = false)
    private Long point;

    @Version
    @Column(nullable = false)
    private Long version;

    @Builder
    private User(String nickname, Long point) {
        if (point == null || point < 0) {
            throw new IllegalArgumentException("Initial point must be zero or greater.");
        }
        this.nickname = nickname;
        this.point = point;
    }

    public void charge(Long amount) {
        if (amount == null || amount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_CHARGE_AMOUNT);
        }
        try {
            point = Math.addExact(point, amount);
        } catch (ArithmeticException exception) {
            throw new BusinessException(ErrorCode.INVALID_CHARGE_AMOUNT);
        }
    }

    public void usePoint(Long amount) {
        if (amount == null || amount <= 0 || point < amount) {
            throw new BusinessException(ErrorCode.POINT_NOT_ENOUGH);
        }
        point -= amount;
    }
}
