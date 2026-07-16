package com.example.coffee.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.order.dto.OrderRequest;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.order.service.OrderService;
import com.example.coffee.orderevent.infrastructure.json.OrderEventPayloadSerializer;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class OrderRollbackIntegrationTest {

    @Autowired
    private OrderService orderService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private MenuRepository menuRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private PointHistoryRepository pointHistoryRepository;
    @Autowired
    private OrderEventRepository orderEventRepository;

    @MockitoBean
    private OrderEventPayloadSerializer payloadSerializer;

    @BeforeEach
    void setUp() {
        clearDatabase();
    }

    @AfterEach
    void tearDown() {
        clearDatabase();
    }

    @Test
    @DisplayName("Outbox Payload 직렬화 실패 시 잔액과 주문 및 이력을 모두 롤백한다")
    void rollsBackAllChangesWhenPayloadSerializationFails() {
        User user = userRepository.saveAndFlush(User.builder()
                .nickname("rollback-user")
                .point(5_000L)
                .build());
        Menu menu = menuRepository.saveAndFlush(Menu.builder()
                .name("Cafe Latte")
                .price(4_500L)
                .available(true)
                .build());
        when(payloadSerializer.serialize(any()))
                .thenThrow(new IllegalStateException("serialization failure"));

        assertThatThrownBy(() ->
                orderService.placeOrder(new OrderRequest(user.getId(), menu.getId())))
                .isInstanceOf(IllegalStateException.class);

        assertThat(userRepository.findById(user.getId()).orElseThrow().getPoint()).isEqualTo(5_000L);
        assertThat(orderRepository.count()).isZero();
        assertThat(pointHistoryRepository.count()).isZero();
        assertThat(orderEventRepository.count()).isZero();
    }

    private void clearDatabase() {
        orderEventRepository.deleteAllInBatch();
        pointHistoryRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
