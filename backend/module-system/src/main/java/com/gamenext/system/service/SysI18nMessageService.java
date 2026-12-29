package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.I18nOverridesVO;
import com.gamenext.system.dto.SysI18nMessageSaveReq;
import com.gamenext.system.entity.SysI18nMessage;
import com.gamenext.system.mapper.SysI18nMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SysI18nMessageService {

    private final SysI18nMessageMapper sysI18nMessageMapper;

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
                        .like(SysI18nMessage::getEnUs, kw))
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

        if (req.getId() != null) {
            SysI18nMessage existing = sysI18nMessageMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "词条不存在");
            }
            existing.setMsgKey(key);
            existing.setZhCn(zhCn);
            existing.setEnUs(enUs);
            existing.setModuleName(mod);
            existing.setUpdatedAt(now);
            sysI18nMessageMapper.updateById(existing);
            return existing.getId();
        }

        SysI18nMessage msg = new SysI18nMessage();
        msg.setMsgKey(key);
        msg.setZhCn(zhCn);
        msg.setEnUs(enUs);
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
        List<SysI18nMessage> all = sysI18nMessageMapper.selectList(
                new LambdaQueryWrapper<SysI18nMessage>().orderByAsc(SysI18nMessage::getId)
        );
        Map<String, String> zhCn = new LinkedHashMap<>();
        Map<String, String> enUs = new LinkedHashMap<>();
        for (SysI18nMessage m : all) {
            if (!StringUtils.hasText(m.getMsgKey())) {
                continue;
            }
            if (StringUtils.hasText(m.getZhCn())) {
                zhCn.put(m.getMsgKey(), m.getZhCn());
            }
            if (StringUtils.hasText(m.getEnUs())) {
                enUs.put(m.getMsgKey(), m.getEnUs());
            }
        }
        return new I18nOverridesVO(zhCn, enUs);
    }
}
