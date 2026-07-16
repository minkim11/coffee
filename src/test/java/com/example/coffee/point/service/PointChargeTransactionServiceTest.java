package com.example.coffee.point.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.coffee.global.error.BusinessException;
import com.example.coffee.global.error.ErrorCode;
import com.example.coffee.point.dto.PointChargeResponse;
import com.example.coffee.point.entity.PointHistory;
import com.example.coffee.point.entity.PointHistoryType;
import com.example.coffee.point.repository.PointHistoryRepository;
import com.example.coffee.user.entity.User;
import com.example.coffee.user.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PointChargeTransactionServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PointHistoryRepository pointHistoryRepository;

    @InjectMocks
    private PointChargeTransactionService transactionService;

    @Test
    @DisplayName("포인트 충전 후 잔액과 CHARGE 이력을 저장한다")
    void chargesPointAndSavesHistory() {
        User user = User.builder()
                .nickname("tester")
                .point(5_000L)
                .build();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        PointChargeResponse response = transactionService.charge(1L, 1_000L);

        ArgumentCaptor<PointHistory> historyCaptor = ArgumentCaptor.forClass(PointHistory.class);
        verify(pointHistoryRepository).save(historyCaptor.capture());
        PointHistory history = historyCaptor.getValue();

        assertThat(response.chargedAmount()).isEqualTo(1_000L);
        assertThat(response.balance()).isEqualTo(6_000L);
        assertThat(history.getType()).isEqualTo(PointHistoryType.CHARGE);
        assertThat(history.getAmount()).isEqualTo(1_000L);
        assertThat(history.getBalanceAfter()).isEqualTo(6_000L);
        assertThat(history.getOrderId()).isNull();
    }

    @Test
    @DisplayName("존재하지 않는 사용자는 USER_NOT_FOUND 예외를 발생시킨다")
    void rejectsUnknownUser() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.charge(99L, 1_000L))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.USER_NOT_FOUND));
    }
}
