package com.example.coffee.order.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.entity.Menu;
import com.example.coffee.user.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    @DisplayName("주문 가격은 생성 시점의 메뉴 가격을 스냅샷으로 유지한다")
    void keepsMenuPriceSnapshot() {
        User user = User.builder()
                .nickname("tester")
                .point(10_000L)
                .build();
        Menu menu = Menu.builder()
                .name("Americano")
                .price(4_000L)
                .available(true)
                .build();

        Order order = Order.create(user, menu);
        menu.changePrice(5_000L);

        assertThat(order.getTotalPrice()).isEqualTo(4_000L);
    }
}
