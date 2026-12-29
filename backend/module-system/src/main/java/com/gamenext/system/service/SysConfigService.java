package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysConfigService {

    private final SysConfigMapper sysConfigMapper;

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
        config.setConfigGroup(StringUtils.hasText(req.getConfigGroup()) ? req.getConfigGroup().trim() : "general");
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
        config.setConfigName(req.getConfigName().trim());
        config.setConfigValue(req.getConfigValue().trim());
        config.setConfigGroup(StringUtils.hasText(req.getConfigGroup()) ? req.getConfigGroup().trim() : "general");
        config.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        config.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        sysConfigMapper.updateById(config);
    }

    private SysConfigVO toVO(SysConfig entity) {
        SysConfigVO vo = new SysConfigVO();
        vo.setId(entity.getId());
        vo.setConfigKey(entity.getConfigKey());
        vo.setConfigName(entity.getConfigName());
        vo.setConfigValue(entity.getConfigValue());
        vo.setConfigGroup(entity.getConfigGroup());
        vo.setRemark(entity.getRemark());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
