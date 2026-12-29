package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.api.SysConfigMutationApi;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class SysConfigMutationApiImpl implements SysConfigMutationApi {

    private final SysConfigMapper sysConfigMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void upsertValue(String configKey, String configName, String configValue, String configGroup, String remark) {
        String key = configKey.trim();
        SysConfig existing = sysConfigMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>()
                        .eq(SysConfig::getConfigKey, key)
                        .last("LIMIT 1")
        );
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (existing != null) {
            existing.setConfigValue(configValue);
            existing.setUpdateTime(now);
            sysConfigMapper.updateById(existing);
            return;
        }
        SysConfig created = new SysConfig();
        created.setConfigKey(key);
        created.setConfigName(StringUtils.hasText(configName) ? configName.trim() : key);
        created.setConfigValue(configValue);
        created.setConfigGroup(StringUtils.hasText(configGroup) ? configGroup.trim() : "general");
        created.setRemark(remark == null ? "" : remark.trim());
        created.setUpdateTime(now);
        sysConfigMapper.insert(created);
    }
}
