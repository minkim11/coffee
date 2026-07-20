package com.example.coffee.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.global.error.GlobalExceptionHandler;
import com.example.coffee.order.dto.OrderRequest;
import com.example.coffee.order.dto.OrderResponse;
import com.example.coffee.order.service.OrderService;
import com.example.coffee.user.entity.User;
import java.time.LocalDateTime;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class OrderControllerTest {

    private OrderService orderService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        orderService = mock(OrderService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new OrderController(orderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    @DisplayName("주문 결과를 HTTP 201 공통 성공 응답으로 반환한다")
    void returnsOrderInCommonSuccessResponse() throws Exception {
        when(orderService.placeOrder(any(OrderRequest.class))).thenReturn(new OrderResponse(
                100L, 1L, 2L, "Cafe Latte", 4_500L, 20_500L,
                LocalDateTime.of(2026, 7, 13, 10, 15)
        ));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"menuId\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.orderId").value(100))
                .andExpect(jsonPath("$.data.userId").value(1))
                .andExpect(jsonPath("$.data.menuId").value(2))
                .andExpect(jsonPath("$.data.menuName").value("Cafe Latte"))
                .andExpect(jsonPath("$.data.totalPrice").value(4_500))
                .andExpect(jsonPath("$.data.balance").value(20_500))
                .andExpect(jsonPath("$.data.createdAt").value("2026-07-13T10:15:00"));
    }

    @Test
    @DisplayName("필수 주문 값이 null이면 INVALID_REQUEST를 반환한다")
    void returnsInvalidRequestWhenRequiredFieldIsNull() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"menuId\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @MethodSource("businessErrors")
    @DisplayName("주문 Business 예외를 ErrorCode의 HTTP 상태와 공통 오류 응답으로 반환한다")
    void returnsBusinessError(ErrorCode errorCode, int expectedStatus) throws Exception {
        when(orderService.placeOrder(any(OrderRequest.class)))
                .thenThrow(new BusinessException(errorCode));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"menuId\":2}"))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value(errorCode.getCode()))
                .andExpect(jsonPath("$.error.message").value(errorCode.getMessage()));
    }

    @Test
    @DisplayName("포인트 낙관적 락 충돌은 CONCURRENT_POINT_UPDATE를 반환한다")
    void returnsConcurrentPointUpdateWhenOptimisticLockFails() throws Exception {
        when(orderService.placeOrder(any(OrderRequest.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(User.class, 1L));

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"menuId\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_POINT_UPDATE"));
    }

    private static Stream<Arguments> businessErrors() {
        return Stream.of(
                Arguments.of(ErrorCode.USER_NOT_FOUND, 404),
                Arguments.of(ErrorCode.MENU_NOT_FOUND, 404),
                Arguments.of(ErrorCode.MENU_NOT_AVAILABLE, 409),
                Arguments.of(ErrorCode.POINT_NOT_ENOUGH, 422),
                Arguments.of(ErrorCode.LOCK_TIMEOUT, 503)
        );
    }
}
