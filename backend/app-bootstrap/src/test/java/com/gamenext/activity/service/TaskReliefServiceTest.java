package com.gamenext.activity.service;

import com.gamenext.activity.dto.ActReliefConfigVO;
import com.gamenext.activity.dto.ActTaskConfigVO;
import com.gamenext.activity.dto.ReliefConfigSaveReq;
import com.gamenext.activity.dto.TaskConfigSaveReq;
import com.gamenext.activity.entity.ActReliefConfig;
import com.gamenext.activity.entity.ActTaskClaim;
import com.gamenext.activity.entity.ActTaskConfig;
import com.gamenext.activity.mapper.ActReliefConfigMapper;
import com.gamenext.activity.mapper.ActRewardClaimMapper;
import com.gamenext.activity.mapper.ActTaskClaimMapper;
import com.gamenext.activity.mapper.ActTaskConfigMapper;
import com.gamenext.common.api.GameStatsQueryApi;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.security.SecurityUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskReliefServiceTest {

    @Mock
    private ActTaskConfigMapper taskConfigMapper;
    @Mock
    private ActTaskClaimMapper taskClaimMapper;
    @Mock
    private ActReliefConfigMapper reliefConfigMapper;
    @Mock
    private ActRewardClaimMapper rewardClaimMapper;
    @Mock
    private GameStatsQueryApi gameStatsQueryApi;
    @Mock
    private WalletMutationApi walletMutationApi;
    @Mock
    private MemberQueryApi memberQueryApi;

    @InjectMocks
    private TaskReliefService service;

    @Test
    void createTask_shouldSaveTurnoverMultiplierAndDailyBudgetLimit() {
        TaskConfigSaveReq req = new TaskConfigSaveReq();
        req.setTaskCode("DAILY_100");
        req.setTaskType("daily");
        req.setTitle("每日打码100");
        req.setTargetBet(new BigDecimal("100.00"));
        req.setRewardAmount(new BigDecimal("10.00"));
        req.setTurnoverMultiplier(new BigDecimal("3.00"));
        req.setDailyBudgetLimit(new BigDecimal("500.0000"));

        ActTaskConfigVO vo = service.createTask(req);
        assertEquals(new BigDecimal("3.00"), vo.getTurnoverMultiplier());
        assertEquals(new BigDecimal("500.0000"), vo.getDailyBudgetLimit());
        verify(taskConfigMapper).insert(any(ActTaskConfig.class));
    }

    @Test
    void claimTask_shouldRejectWhenDailyBudgetLimitExceeded() {
        ActTaskConfig task = new ActTaskConfig();
        task.setId(10L);
        task.setTaskCode("DAILY_100");
        task.setTaskType("DAILY");
        task.setTitle("每日打码100");
        task.setTargetBet(new BigDecimal("100.00"));
        task.setRewardAmount(new BigDecimal("20.00"));
        task.setTurnoverMultiplier(new BigDecimal("2.00"));
        task.setDailyBudgetLimit(new BigDecimal("100.0000"));
        task.setStatus(1);

        when(taskConfigMapper.selectById(10L)).thenReturn(task);
        when(gameStatsQueryApi.getValidBetBetween(eq(1001L), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("200.00"));
        when(taskClaimMapper.sumRewardBetween(eq(10L), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("90.00"));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(1001L);

            BizException ex = assertThrows(BizException.class, () -> service.claimTask(10L));
            assertTrue(ex.getMessage().contains("预算"));
            verify(taskClaimMapper, never()).insert(any(ActTaskClaim.class));
            verify(walletMutationApi, never()).creditBonus(anyLong(), anyString(), anyString(), any(), any(), anyString());
        }
    }

    @Test
    void claimTask_shouldPassTurnoverMultiplierToWalletCreditBonus() {
        ActTaskConfig task = new ActTaskConfig();
        task.setId(11L);
        task.setTaskCode("DAILY_200");
        task.setTaskType("DAILY");
        task.setTitle("每日打码200");
        task.setTargetBet(new BigDecimal("200.00"));
        task.setRewardAmount(new BigDecimal("15.00"));
        task.setTurnoverMultiplier(new BigDecimal("3.50"));
        task.setDailyBudgetLimit(new BigDecimal("100.0000"));
        task.setStatus(1);

        when(taskConfigMapper.selectById(11L)).thenReturn(task);
        when(gameStatsQueryApi.getValidBetBetween(eq(1001L), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("300.00"));
        when(taskClaimMapper.sumRewardBetween(eq(11L), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(new BigDecimal("50.00"));

        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::getCurrentUserId).thenReturn(1001L);

            Map<String, Object> res = service.claimTask(11L);
            assertEquals(new BigDecimal("15.00"), res.get("rewardAmount"));
            verify(walletMutationApi).creditBonus(
                    eq(1001L),
                    eq("ACT_TASK"),
                    anyString(),
                    eq(new BigDecimal("15.00")),
                    eq(new BigDecimal("3.50")),
                    contains("每日打码200")
            );
        }
    }

    @Test
    void saveAndDeleteReliefConfig_shouldWorkForCreateAndDelete() {
        ReliefConfigSaveReq req = new ReliefConfigSaveReq();
        req.setMinLossAmount(new BigDecimal("500.00"));
        req.setRewardAmount(new BigDecimal("25.00"));
        req.setSortOrder(1);
        req.setStatus(1);

        ActReliefConfigVO vo = service.saveReliefConfig(req);
        assertEquals(new BigDecimal("500.00"), vo.getMinLossAmount());
        verify(reliefConfigMapper).insert(any(ActReliefConfig.class));

        ActReliefConfig existing = new ActReliefConfig();
        existing.setId(9L);
        when(reliefConfigMapper.selectById(9L)).thenReturn(existing);
        service.deleteReliefConfig(9L);
        verify(reliefConfigMapper).deleteById(9L);
    }
}
