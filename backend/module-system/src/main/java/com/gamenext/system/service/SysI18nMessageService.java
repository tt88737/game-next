package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.I18nOverridesVO;
import com.gamenext.system.dto.SysI18nImportReq;
import com.gamenext.system.dto.SysI18nMessageSaveReq;
import com.gamenext.system.entity.SysI18nMessage;
import com.gamenext.system.mapper.SysI18nMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysI18nMessageService {

    public static final Pattern LOCALE_PATTERN = Pattern.compile("^[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})?$");
    private static final Pattern MSG_KEY_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]{2,120}$");
    private static final int MAX_IMPORT_ENTRIES = 2000;

    private final SysI18nMessageMapper sysI18nMessageMapper;
    private final ObjectMapper objectMapper;

    public PageResult<SysI18nMessage> pageMessages(String keyword, String moduleName, long pageNo, long pageSize) {
        long safePage = Math.max(1L, pageNo);
        long safeSize = Math.min(100L, Math.max(1L, pageSize));
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        String mod = StringUtils.hasText(moduleName) ? moduleName.trim() : null;

        LambdaQueryWrapper<SysI18nMessage> wrapper = new LambdaQueryWrapper<SysI18nMessage>()
                .eq(mod != null, SysI18nMessage::getModuleName, mod)
                .and(kw != null, w -> w
                        .like(SysI18nMessage::getMsgKey, kw)
                        .or()
                        .like(SysI18nMessage::getZhCn, kw)
                        .or()
                        .like(SysI18nMessage::getEnUs, kw)
                        .or()
                        .like(SysI18nMessage::getTranslationsJson, kw))
                .orderByDesc(SysI18nMessage::getId);

        Page<SysI18nMessage> page = sysI18nMessageMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(SysI18nMessageSaveReq req) {
        String key = req.getMsgKey().trim();
        Long dupCount = sysI18nMessageMapper.selectCount(
                new LambdaQueryWrapper<SysI18nMessage>()
                        .eq(SysI18nMessage::getMsgKey, key)
                        .ne(req.getId() != null, SysI18nMessage::getId, req.getId())
        );
        if (dupCount != null && dupCount > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "词条Key已存在: " + key);
        }

        String zhCn = req.getZhCn() != null ? req.getZhCn().trim() : "";
        String enUs = req.getEnUs() != null ? req.getEnUs().trim() : "";
        String mod = StringUtils.hasText(req.getModuleName()) ? req.getModuleName().trim() : "common";
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        Map<String, String> cleanTrans = sanitizeTranslations(req.getTranslations());
        if (cleanTrans.containsKey("zh-CN") && !StringUtils.hasText(zhCn)) {
            zhCn = cleanTrans.get("zh-CN");
        }
        if (cleanTrans.containsKey("en-US") && !StringUtils.hasText(enUs)) {
            enUs = cleanTrans.get("en-US");
        }
        if (StringUtils.hasText(zhCn)) {
            cleanTrans.remove("zh-CN");
        }
        if (StringUtils.hasText(enUs)) {
            cleanTrans.remove("en-US");
        }
        String transJson = cleanTrans.isEmpty() ? null : toJson(cleanTrans);

        if (req.getId() != null) {
            SysI18nMessage existing = sysI18nMessageMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "词条不存在");
            }
            existing.setMsgKey(key);
            existing.setZhCn(zhCn);
            existing.setEnUs(enUs);
            existing.setTranslationsJson(transJson);
            existing.setModuleName(mod);
            existing.setUpdatedAt(now);
            sysI18nMessageMapper.updateById(existing);
            return existing.getId();
        }

        SysI18nMessage msg = new SysI18nMessage();
        msg.setMsgKey(key);
        msg.setZhCn(zhCn);
        msg.setEnUs(enUs);
        msg.setTranslationsJson(transJson);
        msg.setModuleName(mod);
        msg.setUpdatedAt(now);
        sysI18nMessageMapper.insert(msg);
        return msg.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysI18nMessage existing = sysI18nMessageMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "词条不存在");
        }
        sysI18nMessageMapper.deleteById(id);
    }

    public I18nOverridesVO getI18nOverrides() {
        Map<String, Map<String, String>> bundles = getAllLocaleBundles(List.of("zh-CN", "en-US"));
        return new I18nOverridesVO(
                bundles.getOrDefault("zh-CN", Map.of()),
                bundles.getOrDefault("en-US", Map.of())
        );
    }

    public Map<String, Map<String, String>> getAllLocaleBundles(List<String> enabledLangs) {
        List<SysI18nMessage> all = sysI18nMessageMapper.selectList(
                new LambdaQueryWrapper<SysI18nMessage>().orderByAsc(SysI18nMessage::getId)
        );
        Map<String, Map<String, String>> bundles = new LinkedHashMap<>();
        if (enabledLangs != null) {
            for (String lang : enabledLangs) {
                if (StringUtils.hasText(lang)) {
                    bundles.put(lang.trim(), new LinkedHashMap<>());
                }
            }
        }
        bundles.computeIfAbsent("zh-CN", k -> new LinkedHashMap<>());
        bundles.computeIfAbsent("en-US", k -> new LinkedHashMap<>());

        for (SysI18nMessage m : all) {
            String key = m.getMsgKey();
            if (!StringUtils.hasText(key)) {
                continue;
            }
            if (StringUtils.hasText(m.getZhCn())) {
                bundles.get("zh-CN").put(key, m.getZhCn());
            }
            if (StringUtils.hasText(m.getEnUs())) {
                bundles.get("en-US").put(key, m.getEnUs());
            }
            Map<String, String> extra = parseTranslations(m.getTranslationsJson());
            for (Map.Entry<String, String> entry : extra.entrySet()) {
                if (StringUtils.hasText(entry.getValue())) {
                    if (enabledLangs == null || enabledLangs.isEmpty() || bundles.containsKey(entry.getKey())) {
                        bundles.computeIfAbsent(entry.getKey(), k -> new LinkedHashMap<>())
                                .put(key, entry.getValue());
                    }
                }
            }
        }
        return bundles;
    }

    public Map<String, String> exportLocaleJson(String locale) {
        String loc = validateLocale(locale);
        Map<String, Map<String, String>> all = getAllLocaleBundles(List.of(loc));
        return all.getOrDefault(loc, Map.of());
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importLocaleJson(SysI18nImportReq req) {
        String locale = validateLocale(req.getLocale());
        String moduleName = StringUtils.hasText(req.getModuleName()) ? req.getModuleName().trim() : "common";
        if (moduleName.length() > 64 || !moduleName.matches("^[A-Za-z0-9_.-]+$")) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法模块名称：" + moduleName);
        }
        if (req.getEntries().size() > MAX_IMPORT_ENTRIES) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次最多导入 " + MAX_IMPORT_ENTRIES + " 条词条");
        }

        Map<String, String> validEntries = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : req.getEntries().entrySet()) {
            String key = entry.getKey() == null ? "" : entry.getKey().trim();
            if (!MSG_KEY_PATTERN.matcher(key).matches()) {
                throw new BizException(ErrorCode.PARAM_ERROR, "非法词条 Key：" + key);
            }
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (!StringUtils.hasText(value)) {
                continue;
            }
            if (value.length() > 1000) {
                throw new BizException(ErrorCode.PARAM_ERROR, "词条值长度不能超过 1000 字符：" + key);
            }
            validEntries.put(key, value);
        }

        if (validEntries.isEmpty()) {
            return Map.of("locale", locale, "created", 0, "updated", 0, "imported", 0);
        }

        // 批量预查消除 N+1 SQL
        List<SysI18nMessage> existingList = sysI18nMessageMapper.selectList(
                new LambdaQueryWrapper<SysI18nMessage>().in(SysI18nMessage::getMsgKey, validEntries.keySet())
        );
        Map<String, SysI18nMessage> existingByKey = new LinkedHashMap<>();
        if (existingList != null) {
            for (SysI18nMessage item : existingList) {
                if (item != null && item.getMsgKey() != null) {
                    existingByKey.put(item.getMsgKey(), item);
                }
            }
        }

        int created = 0;
        int updated = 0;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        for (Map.Entry<String, String> entry : validEntries.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            SysI18nMessage existing = existingByKey.get(key);
            if (existing == null) {
                SysI18nMessage msg = new SysI18nMessage();
                msg.setMsgKey(key);
                msg.setModuleName(moduleName);
                msg.setZhCn("zh-CN".equals(locale) ? value : "");
                msg.setEnUs("en-US".equals(locale) ? value : "");
                if (!"zh-CN".equals(locale) && !"en-US".equals(locale)) {
                    msg.setTranslationsJson(toJson(Map.of(locale, value)));
                }
                msg.setUpdatedAt(now);
                sysI18nMessageMapper.insert(msg);
                created++;
            } else {
                if ("zh-CN".equals(locale)) {
                    existing.setZhCn(value);
                } else if ("en-US".equals(locale)) {
                    existing.setEnUs(value);
                } else {
                    Map<String, String> extra = new LinkedHashMap<>(parseTranslations(existing.getTranslationsJson()));
                    extra.put(locale, value);
                    existing.setTranslationsJson(toJson(extra));
                }
                existing.setUpdatedAt(now);
                sysI18nMessageMapper.updateById(existing);
                updated++;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("locale", locale);
        summary.put("created", created);
        summary.put("updated", updated);
        summary.put("imported", created + updated);
        return summary;
    }

    public String validateLocale(String locale) {
        if (!StringUtils.hasText(locale) || !LOCALE_PATTERN.matcher(locale.trim()).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法语种代码：" + locale);
        }
        return locale.trim();
    }

    private Map<String, String> sanitizeTranslations(Map<String, String> raw) {
        Map<String, String> clean = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) {
            return clean;
        }
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            String lang = validateLocale(entry.getKey());
            String text = entry.getValue() == null ? "" : entry.getValue().trim();
            if (StringUtils.hasText(text)) {
                if (text.length() > 1000) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "词条译文长度不能超过 1000 字符：" + lang);
                }
                clean.put(lang, text);
            }
        }
        return clean;
    }

    public Map<String, String> parseTranslations(String json) {
        if (!StringUtils.hasText(json)) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            log.warn("解析 translations_json 失败: {}", ex.getMessage());
            return Map.of();
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "多语言 JSON 序列化失败");
        }
    }
}
