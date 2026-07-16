package com.example.coffee.menu.entity;

import com.example.coffee.global.entity.BaseEntity;
import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "menus")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Menu extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private Long price;

    @Column(nullable = false)
    private boolean available;

    @Builder
    private Menu(String name, Long price, boolean available) {
        this.name = name;
        this.price = price;
        this.available = available;
    }

    public void changePrice(Long price) {
        this.price = price;
    }

    public void changeAvailability(boolean available) {
        this.available = available;
    }

    public void validateAvailable() {
        if (!available) {
            throw new BusinessException(ErrorCode.MENU_NOT_AVAILABLE);
        }
    }
}
