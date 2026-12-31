package com.gamenext.common.audit;

import java.util.List;

/**
 * 高危配置快照与回滚处理器 SPI（由各业务模块实现并注册为 Spring Bean）。
 */
public interface ConfigRollbackHandler {

    /**
     * 配置目标类型标识，如 SITE_CONFIG / SYS_CONFIG / GAME_PLAY_ODDS / PAY_CHANNEL / ACTIVITY_FIRST_LOSS。
     */
    String targetType();

    /**
     * 捕获指定目标当前已脱敏的配置快照 JSON。
     */
    String captureSnapshot(String targetId);

    /**
     * 将目标配置回滚至 beforeJson（脱敏快照），遇 "***" / "****" 占位符严禁覆盖数据库真实密钥。
     *
     * @param targetId 目标标识
     * @param beforeJson 回滚目标状态（脱敏 JSON）
     * @return 回滚结果（包含回滚前/后脱敏快照以及被保留的密钥字段列表）
     */
    RollbackResult rollback(String targetId, String beforeJson);

    record RollbackResult(
            String beforeJson,
            String afterJson,
            List<String> preservedSecretFields
    ) {
    }
}
