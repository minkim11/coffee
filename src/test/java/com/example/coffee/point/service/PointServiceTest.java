package com.example.coffee.point.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.point.dto.PointChargeRequest;
import com.example.coffee.point.infrastructure.redis.UserLockManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PointServiceTest {

    @Mock
    private UserLockManager userLockManager;

    @Mock
    private PointChargeTransactionService transactionService;

    @InjectMocks
    private PointService pointService;

    @Test
    @DisplayName("0 이하의 충전 요청은 락 획득 전에 거부한다")
    void rejectsNonPositiveAmountBeforeLock() {
        PointChargeRequest request = new PointChargeRequest(1L, 0L);

        assertThatThrownBy(() -> pointService.charge(request))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode())
                                .isEqualTo(ErrorCode.INVALID_CHARGE_AMOUNT));
        verifyNoInteractions(userLockManager, transactionService);
    }
}
