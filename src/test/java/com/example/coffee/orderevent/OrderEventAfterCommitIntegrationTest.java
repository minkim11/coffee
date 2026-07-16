package com.example.coffee.orderevent;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
import com.example.coffee.order.dto.OrderRequest;
import com.example.coffee.order.repository.OrderRepository;
import com.example.coffee.order.service.OrderService;
import com.example.coffee.orderevent.repository.OrderEventRepository;
import com.example.coffee.orderevent.service.OrderEventPublicationService;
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
class OrderEventAfterCommitIntegrationTest {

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
    private OrderEventPublicationService publicationService;

    @BeforeEach
    void setUp() {
        clearDatabase();
    }

    @AfterEach
    void tearDown() {
        clearDatabase();
    }

    @Test
    @DisplayName("주문 트랜잭션이 커밋되면 비동기로 Outbox 발행을 요청한다")
    void publishesOutboxAfterOrderCommit() {
        User user = saveUser();
        Menu menu = saveMenu(true);

        orderService.placeOrder(new OrderRequest(user.getId(), menu.getId()));

        verify(publicationService, timeout(5_000)).publish(anyLong());
    }

    @Test
    @DisplayName("주문 트랜잭션이 롤백되면 Outbox 발행을 요청하지 않는다")
    void doesNotPublishOutboxAfterOrderRollback() {
        User user = saveUser();
        Menu menu = saveMenu(false);

        assertThatThrownBy(() ->
                orderService.placeOrder(new OrderRequest(user.getId(), menu.getId())))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        org.assertj.core.api.Assertions.assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.MENU_NOT_AVAILABLE));

        verify(publicationService, after(500).never()).publish(anyLong());
    }

    private User saveUser() {
        return userRepository.saveAndFlush(User.builder()
                .nickname("event-user")
                .point(5_000L)
                .build());
    }

    private Menu saveMenu(boolean available) {
        return menuRepository.saveAndFlush(Menu.builder()
                .name("Americano")
                .price(4_000L)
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
