package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.api.SharePosterDTO;
import com.gamenext.common.api.SharePosterQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.OpsSharePosterSaveReq;
import com.gamenext.system.dto.OpsSharePosterVO;
import com.gamenext.system.entity.OpsSharePoster;
import com.gamenext.system.mapper.OpsSharePosterMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OpsSharePosterService implements SharePosterQueryApi {

    private final OpsSharePosterMapper posterMapper;

    public List<OpsSharePosterVO> listAll(String title, Integer status) {
        return posterMapper.selectList(
                new LambdaQueryWrapper<OpsSharePoster>()
                        .like(StringUtils.hasText(title), OpsSharePoster::getTitle, title == null ? null : title.trim())
                        .eq(status != null, OpsSharePoster::getStatus, status)
                        .orderByAsc(OpsSharePoster::getSortOrder)
                        .orderByDesc(OpsSharePoster::getId)
        ).stream().map(this::toVO).toList();
    }

    @Override
    public List<SharePosterDTO> listEnabledPosters() {
        return posterMapper.selectList(
                new LambdaQueryWrapper<OpsSharePoster>()
                        .eq(OpsSharePoster::getStatus, OpsSharePoster.STATUS_ENABLED)
                        .orderByAsc(OpsSharePoster::getSortOrder)
                        .orderByDesc(OpsSharePoster::getId)
        ).stream().map(p -> new SharePosterDTO(
                p.getId(),
                p.getTitle(),
                p.getImageUrl(),
                p.getSubtitle(),
                p.getSortOrder()
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(OpsSharePosterSaveReq req) {
        validateStatus(req.getStatus());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (req.getId() != null) {
            OpsSharePoster existing = posterMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "推广海报不存在");
            }
            existing.setTitle(req.getTitle().trim());
            existing.setImageUrl(req.getImageUrl().trim());
            existing.setSubtitle(req.getSubtitle() == null ? "" : req.getSubtitle().trim());
            existing.setSortOrder(req.getSortOrder());
            existing.setStatus(req.getStatus());
            existing.setUpdatedAt(now);
            posterMapper.updateById(existing);
            return existing.getId();
        }
        OpsSharePoster entity = new OpsSharePoster();
        entity.setTitle(req.getTitle().trim());
        entity.setImageUrl(req.getImageUrl().trim());
        entity.setSubtitle(req.getSubtitle() == null ? "" : req.getSubtitle().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        posterMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        OpsSharePoster existing = posterMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "推广海报不存在");
        }
        posterMapper.deleteById(id);
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != OpsSharePoster.STATUS_DISABLED && status != OpsSharePoster.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态值仅支持 0(停用) 或 1(启用)");
        }
    }

    private OpsSharePosterVO toVO(OpsSharePoster entity) {
        OpsSharePosterVO vo = new OpsSharePosterVO();
        vo.setId(entity.getId());
        vo.setTitle(entity.getTitle());
        vo.setImageUrl(entity.getImageUrl());
        vo.setSubtitle(entity.getSubtitle());
        vo.setSortOrder(entity.getSortOrder());
        vo.setStatus(entity.getStatus());
        vo.setCreatedAt(entity.getCreatedAt());
        vo.setUpdatedAt(entity.getUpdatedAt());
        return vo;
    }
}
