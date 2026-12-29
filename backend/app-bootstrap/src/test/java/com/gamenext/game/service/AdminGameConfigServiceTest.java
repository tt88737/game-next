package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.game.dto.AdminLotteryPlayBatchUpdateReq;
import com.gamenext.game.dto.AdminLotteryPlaySaveReq;
import com.gamenext.game.dto.AdminLotteryPlaySyncKindReq;
import com.gamenext.game.entity.GameLotteryPlayConfig;
import com.gamenext.game.mapper.GameCategoryMapper;
import com.gamenext.game.mapper.GameLotteryPlayConfigMapper;
import com.gamenext.game.mapper.GameLotteryRoomConfigMapper;
import com.gamenext.game.mapper.GameLotteryWinRateConfigMapper;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.ThirdApiErrorLogMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminGameConfigServiceTest {

    @Mock
    private GameCategoryMapper categoryMapper;
    @Mock
    private GameProviderMapper providerMapper;
    @Mock
    private GameLotteryRoomConfigMapper roomConfigMapper;
    @Mock
    private GameLotteryPlayConfigMapper playConfigMapper;
    @Mock
    private GameLotteryWinRateConfigMapper winRateConfigMapper;
    @Mock
    private ThirdApiErrorLogMapper thirdApiErrorLogMapper;

    @InjectMocks
    private AdminGameConfigService service;

    @Test
    void updateLotteryPlay_shouldRejectWhenMaxBetExceedsPeriodMaxBet() {
        AdminLotteryPlaySaveReq req = new AdminLotteryPlaySaveReq();
        req.setPlayName("大小");
        req.setOdds(new BigDecimal("2.00"));
        req.setMinBet(new BigDecimal("1.00"));
        req.setMaxBet(new BigDecimal("5000.00"));
        req.setPeriodMaxBet(new BigDecimal("2000.00"));
        req.setStatus(1);
        req.setSortOrder(1);

        BizException ex = assertThrows(BizException.class, () -> service.updateLotteryPlay(1L, req));
        assertTrue(ex.getMessage().contains("单注最大金额不能超过单期累计限红"));
        verify(playConfigMapper, never()).updateById(any(GameLotteryPlayConfig.class));
    }

    @Test
    void updateLotteryPlay_shouldAllowWhenPeriodMaxBetIsZero() {
        GameLotteryPlayConfig existing = new GameLotteryPlayConfig();
        existing.setId(1L);
        when(playConfigMapper.selectById(1L)).thenReturn(existing);

        AdminLotteryPlaySaveReq req = new AdminLotteryPlaySaveReq();
        req.setPlayName("大小");
        req.setOdds(new BigDecimal("2.00"));
        req.setMinBet(new BigDecimal("1.00"));
        req.setMaxBet(new BigDecimal("5000.00"));
        req.setPeriodMaxBet(BigDecimal.ZERO);
        req.setStatus(1);
        req.setSortOrder(1);

        service.updateLotteryPlay(1L, req);
        verify(playConfigMapper).updateById(existing);
        assertEquals(BigDecimal.ZERO, existing.getPeriodMaxBet());
    }

    @Test
    void batchUpdateLotteryPlays_shouldUpdateSelectedEntities() {
        GameLotteryPlayConfig p1 = new GameLotteryPlayConfig();
        p1.setId(1L);
        p1.setPlayName("颜色-绿/红");
        p1.setMinBet(new BigDecimal("1.00"));
        p1.setMaxBet(new BigDecimal("1000.00"));
        p1.setPeriodMaxBet(new BigDecimal("5000.00"));
        p1.setStatus(1);

        GameLotteryPlayConfig p2 = new GameLotteryPlayConfig();
        p2.setId(2L);
        p2.setPlayName("颜色-紫");
        p2.setMinBet(new BigDecimal("1.00"));
        p2.setMaxBet(new BigDecimal("1000.00"));
        p2.setPeriodMaxBet(new BigDecimal("5000.00"));
        p2.setStatus(1);

        when(playConfigMapper.selectBatchIds(List.of(1L, 2L))).thenReturn(List.of(p1, p2));

        AdminLotteryPlayBatchUpdateReq req = new AdminLotteryPlayBatchUpdateReq();
        req.setIds(List.of(1L, 2L));
        req.setMinBet(new BigDecimal("5.00"));
        req.setMaxBet(new BigDecimal("2000.00"));
        req.setPeriodMaxBet(new BigDecimal("10000.00"));
        req.setStatus(0);

        Map<String, Object> result = service.batchUpdateLotteryPlays(req);
        assertEquals(2, result.get("updatedCount"));
        assertEquals(new BigDecimal("5.00"), p1.getMinBet());
        assertEquals(new BigDecimal("2000.00"), p2.getMaxBet());
        assertEquals(0, p2.getStatus());
        verify(playConfigMapper, times(2)).updateById(any(GameLotteryPlayConfig.class));
    }

    @Test
    void syncLotteryPlayKind_shouldSyncOddsLimitsAndStatus() {
        GameLotteryPlayConfig src = new GameLotteryPlayConfig();
        src.setId(1L);
        src.setGameKind("WINGO");
        src.setPlayCode("COLOR");
        src.setBetOption("GREEN_RED");
        src.setOdds(new BigDecimal("2.1000"));
        src.setMinBet(new BigDecimal("2.00"));
        src.setMaxBet(new BigDecimal("3000.00"));
        src.setPeriodMaxBet(new BigDecimal("9000.00"));
        src.setStatus(1);

        GameLotteryPlayConfig dst = new GameLotteryPlayConfig();
        dst.setId(5L);
        dst.setGameKind("TRX_WINGO");
        dst.setPlayCode("COLOR");
        dst.setBetOption("GREEN_RED");
        dst.setOdds(new BigDecimal("2.0000"));
        dst.setMinBet(new BigDecimal("1.00"));
        dst.setMaxBet(new BigDecimal("1000.00"));
        dst.setPeriodMaxBet(new BigDecimal("5000.00"));
        dst.setStatus(0);

        when(playConfigMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of(src))
                .thenReturn(List.of(dst));

        AdminLotteryPlaySyncKindReq req = new AdminLotteryPlaySyncKindReq();
        req.setSourceGameKind("wingo");
        req.setTargetGameKind("trx_wingo");

        Map<String, Object> result = service.syncLotteryPlayKind(req);
        assertEquals(1, result.get("syncedCount"));
        assertEquals(new BigDecimal("2.1000"), dst.getOdds());
        assertEquals(new BigDecimal("2.00"), dst.getMinBet());
        assertEquals(new BigDecimal("3000.00"), dst.getMaxBet());
        assertEquals(new BigDecimal("9000.00"), dst.getPeriodMaxBet());
        assertEquals(1, dst.getStatus());
        verify(playConfigMapper).updateById(dst);
    }
}
