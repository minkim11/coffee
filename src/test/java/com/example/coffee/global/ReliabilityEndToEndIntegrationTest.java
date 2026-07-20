package com.example.coffee.global;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.menu.dto.PopularMenuResponse;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.menu.service.PopularMenuAggregationService;
import com.example.coffee.menu.service.PopularMenuQueryService;
import com.example.coffee.order.dto.OrderRequest;
import com.example.coffee.order.dto.OrderResponse;
import com.example.coffee.order.entity.Order;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.order.service.OrderService;
import com.example.coffee.orderevent.dto.OrderCompletedEventPayload;
import com.example.coffee.orderevent.entity.OrderEvent;
import com.example.coffee.orderevent.entity.OrderEventStatus;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.orderevent.service.OrderEventPublicationService;
import com.example.coffee.point.dto.PointChargeRequest;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.entity.PointHistoryType;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.point.service.PointService;
import com.example.coffee.support.MySqlContainerConfig;
import com.example.coffee.support.RedisContainerConfig;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class ReliabilityEndToEndIntegrationTest {

    @Autowired
    private PointService pointService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private PopularMenuAggregationService aggregationService;
    @Autowired
    private PopularMenuQueryService queryService;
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
    @Autowired
    private RedissonClient redissonClient;
    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderEventPublicationService publicationService;

    @BeforeEach
    void setUp() {
        clearState();
    }

    @AfterEach
    void tearDown() {
        clearState();
    }

    @Test
    @DisplayName("포인트 충전부터 주문과 잔액 및 Outbox 저장까지 하나의 흐름으로 완료한다")
    void completesChargeAndOrderFlow() {
        User user = saveUser("flow-user", 0L);
        Menu menu = saveMenu("Cafe Latte", 4_500L);

        pointService.charge(new PointChargeRequest(user.getId(), 10_000L));
        OrderResponse response = orderService.placeOrder(
                new OrderRequest(user.getId(), menu.getId())
        );

        User updatedUser = userRepository.findById(user.getId()).orElseThrow();
        Order order = orderRepository.findById(response.orderId()).orElseThrow();
        List<PointHistory> histories = pointHistoryRepository.findAll().stream()
                .sorted(Comparator.comparing(PointHistory::getId))
                .toList();
        OrderEvent event = findEvent(response.orderId());
        OrderCompletedEventPayload payload = readPayload(event);

        assertThat(updatedUser.getPoint()).isEqualTo(5_500L);
        assertThat(response.balance()).isEqualTo(5_500L);
        assertThat(order.getTotalPrice()).isEqualTo(4_500L);
        assertThat(histories).extracting(PointHistory::getType)
                .containsExactly(PointHistoryType.CHARGE, PointHistoryType.USE);
        assertThat(histories).extracting(PointHistory::getBalanceAfter)
                .containsExactly(10_000L, 5_500L);
        assertThat(event.getStatus()).isEqualTo(OrderEventStatus.PENDING);
        assertThat(payload.orderId()).isEqualTo(order.getId());
        assertThat(payload.userId()).isEqualTo(user.getId());
        assertThat(payload.menuId()).isEqualTo(menu.getId());
        assertThat(payload.totalPrice()).isEqualTo(4_500L);
    }

    @Test
    @DisplayName("실제 주문 Outbox를 집계하면 인기 메뉴 순위까지 연결되고 중복 주문은 제외된다")
    void connectsOrderOutboxToPopularMenuRanking() {
        Menu latte = saveMenu("Cafe Latte", 4_500L);
        Menu americano = saveMenu("Americano", 4_000L);

        OrderEvent firstLatteEvent = placeAndFindEvent("latte-user-1", latte);
        aggregate(firstLatteEvent);
        aggregate(placeAndFindEvent("latte-user-2", latte));
        aggregate(placeAndFindEvent("latte-user-3", latte));
        aggregate(placeAndFindEvent("americano-user-1", americano));
        aggregate(placeAndFindEvent("americano-user-2", americano));
        aggregate(firstLatteEvent);

        List<PopularMenuResponse> result = queryService.getPopularMenus();

        assertThat(result).containsExactly(
                new PopularMenuResponse(1, latte.getId(), "Cafe Latte", 3L),
                new PopularMenuResponse(2, americano.getId(), "Americano", 2L)
        );
    }

    private OrderEvent placeAndFindEvent(String nickname, Menu menu) {
        User user = saveUser(nickname, 10_000L);
        OrderResponse response = orderService.placeOrder(
                new OrderRequest(user.getId(), menu.getId())
        );
        return findEvent(response.orderId());
    }

    private void aggregate(OrderEvent event) {
        aggregationService.aggregate(event.getId(), readPayload(event));
    }

    private OrderEvent findEvent(Long orderId) {
        return orderEventRepository.findAll().stream()
                .filter(event -> event.getOrder().getId().equals(orderId))
                .findFirst()
                .orElseThrow();
    }

    private OrderCompletedEventPayload readPayload(OrderEvent event) {
        return objectMapper.readValue(event.getPayload(), OrderCompletedEventPayload.class);
    }

    private User saveUser(String nickname, Long point) {
        return userRepository.saveAndFlush(User.builder()
                .nickname(nickname)
                .point(point)
                .build());
    }

    private Menu saveMenu(String name, Long price) {
        return menuRepository.saveAndFlush(Menu.builder()
                .name(name)
                .price(price)
                .available(true)
                .build());
    }

    private void clearState() {
        redissonClient.getKeys().deleteByPattern("popular:menu:*");
        orderEventRepository.deleteAllInBatch();
        pointHistoryRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
