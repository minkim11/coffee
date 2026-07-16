package com.example.coffee.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.menu.entity.Menu;
import com.example.coffee.menu.repository.MenuRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@ActiveProfiles("test")
@Import({MySqlContainerConfig.class, RedisContainerConfig.class})
class OrderIntegrationTest {

    @Autowired
    private OrderService orderService;
    @Autowired
    private PointService pointService;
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
    private ObjectMapper objectMapper;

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
    @DisplayName("주문 성공 시 잔액과 주문, USE 이력, 완성된 PENDING Outbox를 저장한다")
    void placesOrderAndPersistsAllTransactionResults() {
        User user = saveUser(25_000L);
        Menu menu = saveMenu(4_500L, true);

        OrderResponse response = orderService.placeOrder(new OrderRequest(user.getId(), menu.getId()));

        User chargedUser = userRepository.findById(user.getId()).orElseThrow();
        Order order = orderRepository.findById(response.orderId()).orElseThrow();
        PointHistory history = pointHistoryRepository.findAll().get(0);
        OrderEvent event = orderEventRepository.findAll().get(0);
        OrderCompletedEventPayload payload = objectMapper.readValue(
                event.getPayload(),
                OrderCompletedEventPayload.class
        );

        assertThat(response.balance()).isEqualTo(20_500L);
        assertThat(response.totalPrice()).isEqualTo(4_500L);
        assertThat(chargedUser.getPoint()).isEqualTo(20_500L);
        assertThat(order.getTotalPrice()).isEqualTo(4_500L);
        assertThat(history.getType()).isEqualTo(PointHistoryType.USE);
        assertThat(history.getAmount()).isEqualTo(4_500L);
        assertThat(history.getBalanceAfter()).isEqualTo(20_500L);
        assertThat(history.getOrder().getId()).isEqualTo(order.getId());
        assertThat(event.getStatus()).isEqualTo(OrderEventStatus.PENDING);
        assertThat(event.getOrder().getId()).isEqualTo(order.getId());
        assertThat(event.getPayload()).doesNotStartWith("[");
        assertThat(payload.orderId()).isEqualTo(order.getId());
        assertThat(payload.userId()).isEqualTo(user.getId());
        assertThat(payload.menuId()).isEqualTo(menu.getId());
        assertThat(payload.totalPrice()).isEqualTo(order.getTotalPrice());
        assertThat(payload.createdAt()).isEqualTo(order.getCreatedAt());
    }

    @Test
    @DisplayName("5천 포인트로 4500원 주문을 동시에 10번 요청하면 한 건만 성공한다")
    void allowsOnlyOneOrderUnderConcurrentRequests() throws Exception {
        User user = saveUser(5_000L);
        Menu menu = saveMenu(4_500L, true);
        int requestCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        CountDownLatch startSignal = new CountDownLatch(1);
        List<Future<OrderResponse>> futures = new ArrayList<>();

        try {
            for (int index = 0; index < requestCount; index++) {
                futures.add(executor.submit(() -> {
                    startSignal.await();
                    return orderService.placeOrder(new OrderRequest(user.getId(), menu.getId()));
                }));
            }
            startSignal.countDown();

            int successCount = 0;
            int pointNotEnoughCount = 0;
            for (Future<OrderResponse> future : futures) {
                try {
                    future.get(20, TimeUnit.SECONDS);
                    successCount++;
                } catch (ExecutionException exception) {
                    assertThat(exception.getCause()).isInstanceOf(BusinessException.class);
                    BusinessException businessException = (BusinessException) exception.getCause();
                    assertThat(businessException.getErrorCode()).isEqualTo(ErrorCode.POINT_NOT_ENOUGH);
                    pointNotEnoughCount++;
                }
            }

            assertThat(successCount).isEqualTo(1);
            assertThat(pointNotEnoughCount).isEqualTo(9);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }

        assertThat(userRepository.findById(user.getId()).orElseThrow().getPoint()).isEqualTo(500L);
        assertThat(orderRepository.count()).isEqualTo(1L);
        assertThat(pointHistoryRepository.count()).isEqualTo(1L);
        assertThat(orderEventRepository.count()).isEqualTo(1L);
    }

    @Test
    @DisplayName("동일 사용자의 주문과 충전을 동시에 실행해도 공유 락으로 잔액을 정확히 갱신한다")
    void serializesOrderAndChargeWithSharedUserLock() throws Exception {
        User user = saveUser(5_000L);
        Menu menu = saveMenu(4_500L, true);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch startSignal = new CountDownLatch(1);

        try {
            Future<OrderResponse> orderFuture = executor.submit(() -> {
                startSignal.await();
                return orderService.placeOrder(new OrderRequest(user.getId(), menu.getId()));
            });
            Future<?> chargeFuture = executor.submit(() -> {
                startSignal.await();
                return pointService.charge(new PointChargeRequest(user.getId(), 1_000L));
            });

            startSignal.countDown();
            orderFuture.get(20, TimeUnit.SECONDS);
            chargeFuture.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }

        List<PointHistory> histories = pointHistoryRepository.findAll();
        assertThat(userRepository.findById(user.getId()).orElseThrow().getPoint()).isEqualTo(1_500L);
        assertThat(histories).extracting(PointHistory::getType)
                .containsExactlyInAnyOrder(PointHistoryType.CHARGE, PointHistoryType.USE);
        assertThat(orderRepository.count()).isEqualTo(1L);
        assertThat(orderEventRepository.count()).isEqualTo(1L);
    }

    private User saveUser(Long point) {
        return userRepository.saveAndFlush(User.builder()
                .nickname("order-user")
                .point(point)
                .build());
    }

    private Menu saveMenu(Long price, boolean available) {
        return menuRepository.saveAndFlush(Menu.builder()
                .name("Cafe Latte")
                .price(price)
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
