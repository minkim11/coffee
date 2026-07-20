package com.example.coffee.point.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.global.error.GlobalExceptionHandler;
import com.example.coffee.point.dto.PointChargeRequest;
import com.example.coffee.point.dto.PointChargeResponse;
import com.example.coffee.point.service.PointService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class PointControllerTest {

    private PointService pointService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        pointService = mock(PointService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PointController(pointService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    @DisplayName("포인트 충전 결과를 HTTP 200 공통 성공 응답으로 반환한다")
    void returnsChargeResultInCommonSuccessResponse() throws Exception {
        when(pointService.charge(any(PointChargeRequest.class)))
                .thenReturn(new PointChargeResponse(1L, 10_000L, 25_000L));

        mockMvc.perform(post("/api/points/charge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"amount\":10000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(1))
                .andExpect(jsonPath("$.data.chargedAmount").value(10_000))
                .andExpect(jsonPath("$.data.balance").value(25_000));
    }

    @Test
    @DisplayName("필수 요청 값이 null이면 INVALID_REQUEST를 반환한다")
    void returnsInvalidRequestWhenRequiredFieldIsNull() throws Exception {
        mockMvc.perform(post("/api/points/charge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"amount\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.error.message").value("요청 값이 올바르지 않습니다."));
    }

    @Test
    @DisplayName("충전 금액이 0 이하이면 INVALID_REQUEST를 반환한다")
    void returnsInvalidRequestWhenAmountIsNotPositive() throws Exception {
        mockMvc.perform(post("/api/points/charge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"amount\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("존재하지 않는 사용자는 USER_NOT_FOUND 공통 오류 응답을 반환한다")
    void returnsUserNotFoundError() throws Exception {
        when(pointService.charge(any(PointChargeRequest.class)))
                .thenThrow(new BusinessException(ErrorCode.USER_NOT_FOUND));

        mockMvc.perform(post("/api/points/charge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":99,\"amount\":10000}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("USER_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("사용자를 찾을 수 없습니다."));
    }
}
