package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.OpsBannerSaveReq;
import com.gamenext.system.dto.OpsBannerVO;
import com.gamenext.system.entity.OpsBanner;
import com.gamenext.system.mapper.OpsBannerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OpsBannerService {

    private final OpsBannerMapper bannerMapper;

    public List<OpsBannerVO> listAll() {
        return listAll(null, null);
    }

    public List<OpsBannerVO> listAll(String title, Integer status) {
        return bannerMapper.selectList(
                new LambdaQueryWrapper<OpsBanner>()
                        .like(StringUtils.hasText(title), OpsBanner::getTitle, title == null ? null : title.trim())
                        .eq(status != null, OpsBanner::getStatus, status)
                        .orderByAsc(OpsBanner::getSortOrder)
                        .orderByDesc(OpsBanner::getId)
        ).stream().map(this::toVO).toList();
    }

    public List<OpsBannerVO> listEnabled() {
        return bannerMapper.selectList(
                new LambdaQueryWrapper<OpsBanner>()
                        .eq(OpsBanner::getStatus, OpsBanner.STATUS_ENABLED)
                        .orderByAsc(OpsBanner::getSortOrder)
                        .orderByDesc(OpsBanner::getId)
        ).stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(OpsBannerSaveReq req) {
        validateStatus(req.getStatus());
        OpsBanner entity = new OpsBanner();
        entity.setTitle(req.getTitle().trim());
        entity.setImageUrl(req.getImageUrl().trim());
        entity.setLinkUrl(req.getLinkUrl() == null ? "" : req.getLinkUrl().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        bannerMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long id, OpsBannerSaveReq req) {
        validateStatus(req.getStatus());
        OpsBanner entity = bannerMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Banner不存在");
        }
        entity.setTitle(req.getTitle().trim());
        entity.setImageUrl(req.getImageUrl().trim());
        entity.setLinkUrl(req.getLinkUrl() == null ? "" : req.getLinkUrl().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        bannerMapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        OpsBanner entity = bannerMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "Banner不存在");
        }
        bannerMapper.deleteById(id);
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != OpsBanner.STATUS_DISABLED && status != OpsBanner.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态值仅支持 0(停用) 或 1(启用)");
        }
    }

    private OpsBannerVO toVO(OpsBanner entity) {
        OpsBannerVO vo = new OpsBannerVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setImageUrl(entity.getImageUrl());
        vo.setLinkUrl(entity.getLinkUrl());
        vo.setSortOrder(entity.getSortOrder());
        vo.setStatus(entity.getStatus());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }
}
