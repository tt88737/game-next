package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysConfigQueryApiImpl implements SysConfigQueryApi {

    private final SysConfigMapper sysConfigMapper;

    @Override
    public String getString(String configKey, String defaultValue) {
        if (!StringUtils.hasText(configKey)) {
            return defaultValue;
        }
        try {
            SysConfig config = sysConfigMapper.selectOne(
                    new LambdaQueryWrapper<SysConfig>()
                            .eq(SysConfig::getConfigKey, configKey.trim())
                            .last("LIMIT 1")
            );
            if (config == null || !StringUtils.hasText(config.getConfigValue())) {
                return defaultValue;
            }
            return config.getConfigValue().trim();
        } catch (Exception ex) {
            log.warn("读取系统参数失败，已降级使用默认值。key={}, err={}", configKey, ex.getMessage());
            return defaultValue;
        }
    }

    @Override
    public BigDecimal getDecimal(String configKey, BigDecimal defaultValue) {
        String value = getString(configKey, null);
        if (!StringUtils.hasText(value)) {
            return defaultValue;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            log.warn("系统参数数值格式非法，已降级使用默认值。key={}, value={}", configKey, value);
            return defaultValue;
        }
    }
}
