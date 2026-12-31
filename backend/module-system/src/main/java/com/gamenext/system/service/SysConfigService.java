package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.SysConfigCreateReq;
import com.gamenext.system.dto.SysConfigPageQuery;
import com.gamenext.system.dto.SysConfigUpdateReq;
import com.gamenext.system.dto.SysConfigVO;
import com.gamenext.system.entity.SysConfig;
import com.gamenext.system.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SysConfigService implements ConfigRollbackHandler {

    private static final Set<String> MANAGED_SITE_GROUPS = Set.of(
            "brand", "currency", "theme", "feature", "locale", "storage", "layout"
    );
    private static final Set<String> MANAGED_SITE_KEYS = Set.of(
            "site_name", "site_brand_tagline", "site_logo_url", "site_favicon_url", "site_copyright",
            "pwa_app_name", "pwa_short_name", "pwa_theme_color", "pwa_bg_color",
            "pwa_icon_192_url", "pwa_icon_512_url",
            "site_currency_code", "site_currency_symbol", "site_currency_decimals", "site_currency_position",
            "site_quick_recharge_amounts", "site_quick_bet_amounts",
            "site_usdt_exchange_rate", "site_usdt_rate_updated_at",
            "site_theme_preset", "site_theme_tokens_json", "site_feature_flags_json",
            "site_default_lang", "site_enabled_langs", "site_timezone", "site_h5_base_url",
            "storage_provider", "storage_s3_endpoint", "storage_s3_bucket", "storage_s3_region",
            "storage_s3_access_key", "storage_s3_secret_key", "storage_cdn_base_url",
            "site_home_layout_json"
    );

    private final SysConfigMapper sysConfigMapper;
    private final ObjectMapper objectMapper;

    public PageResult<SysConfigVO> pageConfigs(SysConfigPageQuery query) {
        String keyword = StringUtils.hasText(query.getKeyword()) ? query.getKeyword().trim() : null;
        String group = StringUtils.hasText(query.getConfigGroup()) ? query.getConfigGroup().trim() : null;

        LambdaQueryWrapper<SysConfig> wrapper = new LambdaQueryWrapper<SysConfig>()
                .and(keyword != null, w -> w
                        .like(SysConfig::getConfigKey, keyword)
                        .or()
                        .like(SysConfig::getConfigName, keyword))
                .eq(group != null, SysConfig::getConfigGroup, group)
                .orderByAsc(SysConfig::getId);

        Page<SysConfig> page = sysConfigMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<SysConfigVO> vos = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    public Long createConfig(SysConfigCreateReq req) {
        String key = req.getConfigKey().trim();
        String group = StringUtils.hasText(req.getConfigGroup()) ? req.getConfigGroup().trim() : "general";
        rejectManagedSiteConfig(key, group);
        Long count = sysConfigMapper.selectCount(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key)
        );
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "参数键已存在：" + key);
        }
        SysConfig config = new SysConfig();
        config.setConfigKey(key);
        config.setConfigName(req.getConfigName().trim());
        config.setConfigValue(req.getConfigValue().trim());
        config.setConfigGroup(group);
        config.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        config.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysConfigMapper.insert(config);
        return config.getId();
    }

    public void updateConfig(Long id, SysConfigUpdateReq req) {
        SysConfig config = sysConfigMapper.selectById(id);
        if (config == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "系统参数不存在");
        }
        String newGroup = StringUtils.hasText(req.getConfigGroup()) ? req.getConfigGroup().trim() : "general";
        rejectManagedSiteConfig(config.getConfigKey(), config.getConfigGroup());
        rejectManagedSiteConfig(config.getConfigKey(), newGroup);
        String beforeJson = snapshotConfig(config);
        config.setConfigName(req.getConfigName().trim());
        String incomingVal = req.getConfigValue().trim();
        if (!(AuditSnapshotSanitizer.isSensitiveKey(config.getConfigKey())
                && AuditSnapshotSanitizer.isMaskedPlaceholder(incomingVal))) {
            config.setConfigValue(incomingVal);
        }
        config.setConfigGroup(newGroup);
        config.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        config.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysConfigMapper.updateById(config);
        AuditSnapshotContext.record("SYS_CONFIG", String.valueOf(id), beforeJson, snapshotConfig(config));
    }

    @Override
    public String targetType() {
        return "SYS_CONFIG";
    }

    @Override
    public String captureSnapshot(String targetId) {
        Long id = parseId(targetId);
        SysConfig config = sysConfigMapper.selectById(id);
        return config == null ? null : snapshotConfig(config);
    }

    @Override
    public RollbackResult rollback(String targetId, String beforeJson) {
        Long id = parseId(targetId);
        SysConfig config = sysConfigMapper.selectById(id);
        if (config == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "系统参数不存在");
        }
        String currentSnapshot = snapshotConfig(config);
        List<String> preservedSecretFields = new ArrayList<>();
        try {
            JsonNode node = objectMapper.readTree(beforeJson);
            if (node.hasNonNull("configName")) {
                config.setConfigName(node.get("configName").asText());
            }
            if (node.hasNonNull("configGroup")) {
                config.setConfigGroup(node.get("configGroup").asText());
            }
            if (node.hasNonNull("remark")) {
                config.setRemark(node.get("remark").asText());
            }
            if (node.has("configValue") && !node.get("configValue").isNull()) {
                String targetVal = node.get("configValue").asText();
                if (AuditSnapshotSanitizer.isMaskedPlaceholder(targetVal)
                        || (AuditSnapshotSanitizer.isSensitiveKey(config.getConfigKey()) && AuditSnapshotSanitizer.isMaskedPlaceholder(targetVal))) {
                    preservedSecretFields.add("configValue");
                } else {
                    config.setConfigValue(targetVal);
                }
            }
            config.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            sysConfigMapper.updateById(config);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "解析系统参数快照失败: " + ex.getMessage());
        }
        return new RollbackResult(currentSnapshot, snapshotConfig(config), preservedSecretFields);
    }

    private Long parseId(String targetId) {
        try {
            return Long.parseLong(targetId.trim());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法系统参数 ID: " + targetId);
        }
    }

    private String snapshotConfig(SysConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", config.getId());
        map.put("configKey", config.getConfigKey());
        map.put("configName", config.getConfigName());
        String key = config.getConfigKey() == null ? "" : config.getConfigKey().trim().toLowerCase(Locale.ROOT);
        boolean isSecret = AuditSnapshotSanitizer.isSensitiveKey(key);
        if (isSecret && StringUtils.hasText(config.getConfigValue())) {
            map.put("configValue", AuditSnapshotSanitizer.MASK);
        } else {
            map.put("configValue", config.getConfigValue());
        }
        map.put("configGroup", config.getConfigGroup());
        map.put("remark", config.getRemark());
        return AuditSnapshotSanitizer.sanitizeToJson(objectMapper, map);
    }

    private void rejectManagedSiteConfig(String key, String group) {
        String normKey = key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
        String normGroup = group == null ? "" : group.trim().toLowerCase(Locale.ROOT);
        if (MANAGED_SITE_GROUPS.contains(normGroup) || MANAGED_SITE_KEYS.contains(normKey)) {
            throw new BizException(ErrorCode.FORBIDDEN, "白标品牌/币种/皮肤/功能开关/地区语言/存储/首页布局参数受保护，请前往「站点配置中心」修改");
        }
    }

    private SysConfigVO toVO(SysConfig entity) {
        SysConfigVO vo = new SysConfigVO();
        vo.setId(entity.getId());
        vo.setConfigKey(entity.getConfigKey());
        vo.setConfigName(entity.getConfigName());
        String key = entity.getConfigKey() == null ? "" : entity.getConfigKey().trim().toLowerCase(Locale.ROOT);
        String rawVal = entity.getConfigValue();
        if ("storage_s3_secret_key".equals(key) || "storage_s3_access_key".equals(key)) {
            if (!StringUtils.hasText(rawVal)) {
                vo.setConfigValue("");
            } else {
                vo.setConfigValue(rawVal.length() <= 4 ? "****" : "****" + rawVal.substring(rawVal.length() - 4));
            }
        } else {
            vo.setConfigValue(rawVal);
        }
        vo.setConfigGroup(entity.getConfigGroup());
        vo.setRemark(entity.getRemark());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
