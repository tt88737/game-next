package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.gamenext.common.api.NotifySendApi;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.common.lock.DistributedLockHelper;
import com.gamenext.finance.dto.ChannelCircuitConfigDTO;
import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.mapper.FinancePayChannelMapper;
import com.gamenext.finance.mapper.FinanceRechargeOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 支付通道近 1 小时成功率巡检、自动降权熔断与恢复任务。
 * 统一使用 UTC 时间；TG 告警失败或未配置 token 时优雅降级，不阻断巡检流程。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinancePayChannelHealthJob {

    private final FinancePayChannelMapper payChannelMapper;
    private final FinanceRechargeOrderMapper rechargeOrderMapper;
    private final FinancePayChannelService payChannelService;
    private final NotifySendApi notifySendApi;
    private final DistributedLockHelper distributedLockHelper;

    @Scheduled(cron = "0 */5 * * * ?")
    public void scheduledCheck() {
        distributedLockHelper.tryExecuteWithLock("job:pay_channel_health", 240_000L, 30_000L, () -> {
            try {
                inspectChannels(LocalDateTime.now(ZoneOffset.UTC));
            } catch (Exception ex) {
                log.error("支付通道 1h 成功率巡检异常", ex);
            }
        });
    }

    /**
     * 执行一次巡检（支持传入当前 UTC 时间以便单测精确控制时间窗口）。
     */
    public int inspectChannels(LocalDateTime nowUtc) {
        ChannelCircuitConfigDTO cfg = payChannelService.getCircuitConfig();
        List<FinancePayChannel> channels = payChannelMapper.selectList(
                new LambdaQueryWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getStatus, 1)
                        .in(FinancePayChannel::getBizScene, List.of("RECHARGE", "BOTH"))
        );
        if (channels.isEmpty()) {
            return 0;
        }

        List<FinanceRechargeOrderMapper.ChannelOrderStats> statsList =
                rechargeOrderMapper.countRecentChannelStats(nowUtc.minusHours(1));
        Map<Long, FinanceRechargeOrderMapper.ChannelOrderStats> statsMap = new HashMap<>();
        if (statsList != null) {
            for (FinanceRechargeOrderMapper.ChannelOrderStats s : statsList) {
                if (s.getChannelId() != null) {
                    statsMap.put(s.getChannelId(), s);
                }
            }
        }

        boolean circuitEnabled = Boolean.TRUE.equals(cfg.getEnabled());
        BigDecimal minRate = cfg.getMinRate() == null ? new BigDecimal("60.00") : cfg.getMinRate();
        int minSamples = cfg.getMinSamples() == null ? 10 : cfg.getMinSamples();
        int cooldownMinutes = cfg.getCooldownMinutes() == null ? 30 : cfg.getCooldownMinutes();
        int trippedCount = 0;

        for (FinancePayChannel channel : channels) {
            FinanceRechargeOrderMapper.ChannelOrderStats stats = statsMap.get(channel.getId());
            long total = stats != null && stats.getTotalCount() != null ? stats.getTotalCount() : 0L;
            long success = stats != null && stats.getSuccessCount() != null ? stats.getSuccessCount() : 0L;
            BigDecimal rate = total > 0L
                    ? BigDecimal.valueOf(success).multiply(new BigDecimal("100"))
                            .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP)
                    : null;

            if (!circuitEnabled || total < minSamples || rate == null) {
                payChannelMapper.update(null, new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channel.getId())
                        .set(FinancePayChannel::getSuccessRate1h, rate)
                        .set(FinancePayChannel::getUpdateTime, nowUtc));
                continue;
            }

            if (rate.compareTo(minRate) < 0) {
                trippedCount++;
                Integer degradedFrom = channel.getDegradedFromWeight();
                if (degradedFrom == null && channel.getWeight() != null && channel.getWeight() > 1) {
                    degradedFrom = channel.getWeight();
                } else if (degradedFrom == null) {
                    degradedFrom = 100;
                }
                LocalDateTime openUntil = nowUtc.plusMinutes(cooldownMinutes);
                payChannelMapper.update(null, new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channel.getId())
                        .set(FinancePayChannel::getSuccessRate1h, rate)
                        .set(FinancePayChannel::getWeight, 1)
                        .set(FinancePayChannel::getDegradedFromWeight, degradedFrom)
                        .set(FinancePayChannel::getCircuitOpenUntil, openUntil)
                        .set(FinancePayChannel::getUpdateTime, nowUtc));

                if (Boolean.TRUE.equals(cfg.getTgAlertEnabled())) {
                    // 原子 CAS 抢占告警时间窗，保证多节点集群在冷却期内至多发送一次 TG 告警
                    LocalDateTime alertCooldownBefore = nowUtc.minusMinutes(cooldownMinutes);
                    int alertClaimed = payChannelMapper.update(null, new LambdaUpdateWrapper<FinancePayChannel>()
                            .eq(FinancePayChannel::getId, channel.getId())
                            .and(w -> w.isNull(FinancePayChannel::getLastAlertAt)
                                    .or()
                                    .le(FinancePayChannel::getLastAlertAt, alertCooldownBefore))
                            .set(FinancePayChannel::getLastAlertAt, nowUtc));
                    if (alertClaimed == 1) {
                        sendCircuitAlertGracefully(cfg.getTgChatId(), channel, rate, total, success, minRate, openUntil);
                    }
                }
            } else if (channel.getDegradedFromWeight() != null) {
                // 成功率已恢复且此前被自动降权：自动恢复原始权重并关闭熔断
                payChannelMapper.update(null, new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channel.getId())
                        .set(FinancePayChannel::getSuccessRate1h, rate)
                        .set(FinancePayChannel::getWeight, channel.getDegradedFromWeight())
                        .set(FinancePayChannel::getDegradedFromWeight, null)
                        .set(FinancePayChannel::getCircuitOpenUntil, null)
                        .set(FinancePayChannel::getConsecutiveFails, 0)
                        .set(FinancePayChannel::getUpdateTime, nowUtc));
                log.info("支付通道 {} ({}) 近1h成功率恢复至 {}%（样本 {}），已自动恢复权重 {}",
                        channel.getChannelCode(), channel.getChannelName(), rate, total, channel.getDegradedFromWeight());
            } else {
                payChannelMapper.update(null, new LambdaUpdateWrapper<FinancePayChannel>()
                        .eq(FinancePayChannel::getId, channel.getId())
                        .set(FinancePayChannel::getSuccessRate1h, rate)
                        .set(FinancePayChannel::getUpdateTime, nowUtc));
            }
        }
        return trippedCount;
    }

    private void sendCircuitAlertGracefully(String chatId,
                                            FinancePayChannel channel,
                                            BigDecimal rate,
                                            long total,
                                            long success,
                                            BigDecimal minRate,
                                            LocalDateTime openUntil) {
        String content = String.format(
                "[通道熔断告警] 通道 %s (%s) 近1小时成功率 %s%%（成功 %d / 总数 %d），低于阈值 %s%%。已自动降权至 1 并熔断至 %s UTC。",
                channel.getChannelCode(), channel.getChannelName(),
                rate.toPlainString(), success, total, minRate.toPlainString(), openUntil
        );
        if (!StringUtils.hasText(chatId)) {
            log.warn("支付通道熔断告警（未配置 pay_channel_circuit_tg_chat_id，优雅降级仅记录日志）：{}", content);
            return;
        }
        try {
            NotifySendResult result = notifySendApi.send("TG_BOT", chatId.trim(), content, "PAY_CHANNEL_CIRCUIT");
            if (result == null || !result.isSuccess()) {
                log.warn("支付通道熔断 TG 告警未成功送达（已优雅降级）：channel={}, status={}, error={}",
                        channel.getChannelCode(),
                        result == null ? "null" : result.getSendStatus(),
                        result == null ? "" : result.getErrorMsg());
            }
        } catch (Exception ex) {
            log.warn("支付通道熔断 TG 告警发送异常（已优雅降级，不影响熔断生效）：channel={}, err={}",
                    channel.getChannelCode(), ex.getMessage());
        }
    }
}
