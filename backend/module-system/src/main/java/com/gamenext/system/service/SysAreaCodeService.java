package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.SysAreaCodeSaveReq;
import com.gamenext.system.dto.SysAreaCodeVO;
import com.gamenext.system.entity.SysAreaCode;
import com.gamenext.system.mapper.SysAreaCodeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysAreaCodeService {

    private final SysAreaCodeMapper areaCodeMapper;

    public List<SysAreaCodeVO> listAll(String countryName, String dialCode, Integer status) {
        return areaCodeMapper.selectList(
                new LambdaQueryWrapper<SysAreaCode>()
                        .like(StringUtils.hasText(countryName), SysAreaCode::getCountryName, countryName == null ? null : countryName.trim())
                        .like(StringUtils.hasText(dialCode), SysAreaCode::getDialCode, dialCode == null ? null : dialCode.trim())
                        .eq(status != null, SysAreaCode::getStatus, status)
                        .orderByAsc(SysAreaCode::getSortOrder)
                        .orderByAsc(SysAreaCode::getId)
        ).stream().map(this::toVO).toList();
    }

    public List<SysAreaCodeVO> listEnabled() {
        return areaCodeMapper.selectList(
                new LambdaQueryWrapper<SysAreaCode>()
                        .eq(SysAreaCode::getStatus, SysAreaCode.STATUS_ENABLED)
                        .orderByAsc(SysAreaCode::getSortOrder)
                        .orderByAsc(SysAreaCode::getId)
        ).stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(SysAreaCodeSaveReq req) {
        validateStatus(req.getStatus());
        String dialCode = req.getDialCode().trim();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        SysAreaCode dup = areaCodeMapper.selectOne(
                new LambdaQueryWrapper<SysAreaCode>()
                        .eq(SysAreaCode::getDialCode, dialCode)
                        .ne(req.getId() != null, SysAreaCode::getId, req.getId())
                        .last("LIMIT 1")
        );
        if (dup != null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "国际区号已存在: " + dialCode);
        }

        if (req.getId() != null) {
            SysAreaCode existing = areaCodeMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "区号配置不存在");
            }
            existing.setCountryName(req.getCountryName().trim());
            existing.setDialCode(dialCode);
            existing.setLangCode(req.getLangCode().trim());
            existing.setSortOrder(req.getSortOrder());
            existing.setStatus(req.getStatus());
            existing.setUpdatedAt(now);
            areaCodeMapper.updateById(existing);
            return existing.getId();
        }

        SysAreaCode entity = new SysAreaCode();
        entity.setCountryName(req.getCountryName().trim());
        entity.setDialCode(dialCode);
        entity.setLangCode(req.getLangCode().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        areaCodeMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysAreaCode existing = areaCodeMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "区号配置不存在");
        }
        areaCodeMapper.deleteById(id);
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != SysAreaCode.STATUS_DISABLED && status != SysAreaCode.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态值仅支持 0(停用) 或 1(启用)");
        }
    }

    private SysAreaCodeVO toVO(SysAreaCode entity) {
        SysAreaCodeVO vo = new SysAreaCodeVO();
        vo.setId(entity.getId());
        vo.setCountryName(entity.getCountryName());
        vo.setDialCode(entity.getDialCode());
        vo.setLangCode(entity.getLangCode());
        vo.setSortOrder(entity.getSortOrder());
        vo.setStatus(entity.getStatus());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
