package com.example.coffee.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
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

    @Test
    @DisplayName("존재하지 않는 사용자로 주문하면 어떤 영속 상태도 변경하지 않는다")
    void changesNothingWhenUserDoesNotExist() {
        Menu menu = saveMenu(true);

        assertBusinessError(
                () -> orderService.placeOrder(new OrderRequest(Long.MAX_VALUE, menu.getId())),
                ErrorCode.USER_NOT_FOUND
        );

        assertNoOrderChanges();
    }

    @Test
    @DisplayName("존재하지 않는 메뉴로 주문하면 사용자 잔액과 영속 상태를 변경하지 않는다")
    void changesNothingWhenMenuDoesNotExist() {
        User user = saveUser(5_000L);

        assertBusinessError(
                () -> orderService.placeOrder(new OrderRequest(user.getId(), Long.MAX_VALUE)),
                ErrorCode.MENU_NOT_FOUND
        );

        assertThat(reloadPoint(user)).isEqualTo(5_000L);
        assertNoOrderChanges();
    }

    @Test
    @DisplayName("판매 불가능한 메뉴를 주문하면 사용자 잔액과 영속 상태를 변경하지 않는다")
    void changesNothingWhenMenuIsUnavailable() {
        User user = saveUser(5_000L);
        Menu menu = saveMenu(false);

        assertBusinessError(
                () -> orderService.placeOrder(new OrderRequest(user.getId(), menu.getId())),
                ErrorCode.MENU_NOT_AVAILABLE
        );

        assertThat(reloadPoint(user)).isEqualTo(5_000L);
        assertNoOrderChanges();
    }

    @Test
    @DisplayName("포인트가 부족한 주문은 사용자 잔액과 영속 상태를 변경하지 않는다")
    void changesNothingWhenPointIsNotEnough() {
        User user = saveUser(4_000L);
        Menu menu = saveMenu(true);

        assertBusinessError(
                () -> orderService.placeOrder(new OrderRequest(user.getId(), menu.getId())),
                ErrorCode.POINT_NOT_ENOUGH
        );

        assertThat(reloadPoint(user)).isEqualTo(4_000L);
        assertNoOrderChanges();
    }

    private void assertBusinessError(Runnable action, ErrorCode errorCode) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(errorCode));
    }

    private void assertNoOrderChanges() {
        assertThat(orderRepository.count()).isZero();
        assertThat(pointHistoryRepository.count()).isZero();
        assertThat(orderEventRepository.count()).isZero();
    }

    private Long reloadPoint(User user) {
        return userRepository.findById(user.getId()).orElseThrow().getPoint();
    }

    private User saveUser(Long point) {
        return userRepository.saveAndFlush(User.builder()
                .nickname("rollback-user")
                .point(point)
                .build());
    }

    private Menu saveMenu(boolean available) {
        return menuRepository.saveAndFlush(Menu.builder()
                .name("Cafe Latte")
                .price(4_500L)
                .available(available)
                .build());
    }

    private void clearDatabase() {
        orderEventRepository.deleteAllInBatch();
        pointHistoryRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }
}
