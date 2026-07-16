package com.example.coffee.orderevent;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.order.entity.Order;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.orderevent.dto.OrderEventPublication;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.entity.OrderEventStatus;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.orderevent.service.OrderEventStatusService;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class OrderEventStatusIntegrationTest {

    @Autowired
    private OrderEventStatusService statusService;
    @Autowired
    private OrderEventRepository orderEventRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private PointHistoryRepository pointHistoryRepository;
    @Autowired
    private MenuRepository menuRepository;
    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        clearDatabase();
    }

    @AfterEach
    void tearDown() {
        clearDatabase();
    }

    @Test
    @DisplayName("PENDING 이벤트를 조건부 선점하고 Kafka Ack 후 SENT로 변경한다")
    void claimsPendingEventAndMarksItAsSent() {
        OrderEvent event = savePendingEvent();

        Optional<OrderEventPublication> claimed = statusService.claim(event.getId());
        Optional<OrderEventPublication> duplicatedClaim = statusService.claim(event.getId());
        statusService.markSent(event.getId());

        assertThat(claimed).isPresent();
        assertThat(claimed.orElseThrow().payload()).isEqualTo("{\"orderId\":100}");
        assertThat(duplicatedClaim).isEmpty();
        assertThat(orderEventRepository.findById(event.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderEventStatus.SENT);
    }

    @Test
    @DisplayName("PENDING 이벤트를 조건부 선점하고 Kafka 실패 후 FAILED로 변경한다")
    void claimsPendingEventAndMarksItAsFailed() {
        OrderEvent event = savePendingEvent();

        statusService.claim(event.getId());
        statusService.markFailed(event.getId());

        assertThat(orderEventRepository.findById(event.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderEventStatus.FAILED);
        OrderEvent failedEvent = orderEventRepository.findById(event.getId()).orElseThrow();
        assertThat(failedEvent.getRetryCount()).isEqualTo(1);
        assertThat(failedEvent.getNextRetryAt()).isNotNull();
        assertThat(statusService.claim(event.getId())).isEmpty();
    }

    private OrderEvent savePendingEvent() {
        User user = userRepository.saveAndFlush(User.builder()
                .nickname("event-user")
                .point(5_000L)
                .build());
        Menu menu = menuRepository.saveAndFlush(Menu.builder()
                .name("Americano")
                .price(4_000L)
                .available(true)
                .build());
        Order order = orderRepository.saveAndFlush(Order.create(user, menu));
        return orderEventRepository.saveAndFlush(
                OrderEvent.pending(order, "{\"orderId\":100}")
        );
    }

    private void clearDatabase() {
        orderEventRepository.deleteAllInBatch();
        pointHistoryRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
