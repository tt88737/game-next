package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.OpsFeedback;
import com.gamenext.system.entity.OpsHelpArticle;
import com.gamenext.system.mapper.OpsFeedbackMapper;
import com.gamenext.system.mapper.OpsHelpArticleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class OpsHelpFeedbackService {

    private static final Set<String> ALLOWED_CATEGORIES = Set.of("GUIDE", "ABOUT", "PRIVACY");

    private final OpsHelpArticleMapper helpArticleMapper;
    private final OpsFeedbackMapper feedbackMapper;

    public List<OpsHelpArticleVO> listEnabledArticles(String category) {
        String normCat = StringUtils.hasText(category) ? category.trim().toUpperCase(Locale.ROOT) : null;
        return helpArticleMapper.selectList(
                new LambdaQueryWrapper<OpsHelpArticle>()
                        .eq(OpsHelpArticle::getStatus, 1)
                        .eq(normCat != null, OpsHelpArticle::getCategory, normCat)
                        .orderByAsc(OpsHelpArticle::getSortOrder)
                        .orderByAsc(OpsHelpArticle::getId)
        ).stream().map(this::toArticleVO).toList();
    }

    public List<OpsHelpArticleVO> listAdminArticles(String category, Integer status, String title) {
        String normCat = StringUtils.hasText(category) ? category.trim().toUpperCase(Locale.ROOT) : null;
        return helpArticleMapper.selectList(
                new LambdaQueryWrapper<OpsHelpArticle>()
                        .eq(normCat != null, OpsHelpArticle::getCategory, normCat)
                        .eq(status != null, OpsHelpArticle::getStatus, status)
                        .like(StringUtils.hasText(title), OpsHelpArticle::getTitle,
                                title == null ? null : title.trim())
                        .orderByAsc(OpsHelpArticle::getSortOrder)
                        .orderByDesc(OpsHelpArticle::getId)
        ).stream().map(this::toArticleVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveArticle(OpsHelpArticleSaveReq req) {
        String category = req.getCategory().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_CATEGORIES.contains(category)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "文章分类仅支持 GUIDE/ABOUT/PRIVACY");
        }
        int sortOrder = req.getSortOrder() == null ? 0 : req.getSortOrder();
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (req.getId() != null && req.getId() > 0) {
            OpsHelpArticle existing = helpArticleMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "帮助文章不存在");
            }
            existing.setCategory(category);
            existing.setTitle(req.getTitle().trim());
            existing.setContent(req.getContent().trim());
            existing.setSortOrder(sortOrder);
            existing.setStatus(status);
            existing.setUpdatedAt(now);
            helpArticleMapper.updateById(existing);
            return existing.getId();
        }

        OpsHelpArticle entity = new OpsHelpArticle();
        entity.setCategory(category);
        entity.setTitle(req.getTitle().trim());
        entity.setContent(req.getContent().trim());
        entity.setSortOrder(sortOrder);
        entity.setStatus(status);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        helpArticleMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteArticle(Long id) {
        OpsHelpArticle existing = helpArticleMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "帮助文章不存在");
        }
        helpArticleMapper.deleteById(id);
    }

    public List<OpsFeedbackVO> listH5Feedbacks() {
        Long userId = SecurityUtils.getCurrentUserId();
        return feedbackMapper.selectList(
                new LambdaQueryWrapper<OpsFeedback>()
                        .eq(OpsFeedback::getUserId, userId)
                        .orderByDesc(OpsFeedback::getId)
        ).stream().map(this::toFeedbackVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsFeedbackVO createFeedback(OpsFeedbackCreateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        String username = SecurityUtils.getCurrentAccount();
        OpsFeedback entity = new OpsFeedback();
        entity.setUserId(userId);
        entity.setUsername(username);
        entity.setTitle(req.getTitle().trim());
        entity.setContent(req.getContent().trim());
        entity.setStatus("PENDING");
        entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        feedbackMapper.insert(entity);
        return toFeedbackVO(entity);
    }

    public List<OpsFeedbackVO> listAdminFeedbacks(String status, String username) {
        return feedbackMapper.selectList(
                new LambdaQueryWrapper<OpsFeedback>()
                        .eq(StringUtils.hasText(status), OpsFeedback::getStatus,
                                status == null ? null : status.trim().toUpperCase(Locale.ROOT))
                        .like(StringUtils.hasText(username), OpsFeedback::getUsername,
                                username == null ? null : username.trim())
                        .orderByDesc(OpsFeedback::getId)
        ).stream().map(this::toFeedbackVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void replyFeedback(Long id, OpsFeedbackReplyReq req) {
        OpsFeedback existing = feedbackMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "意见反馈不存在");
        }
        existing.setReplyContent(req.getReplyContent().trim());
        existing.setStatus("REPLIED");
        existing.setRepliedAt(LocalDateTime.now(ZoneOffset.UTC));
        feedbackMapper.updateById(existing);
    }

    private OpsHelpArticleVO toArticleVO(OpsHelpArticle e) {
        OpsHelpArticleVO vo = new OpsHelpArticleVO();
        vo.setId(e.getId());
        vo.setCategory(e.getCategory());
        vo.setTitle(e.getTitle());
        vo.setContent(e.getContent());
        vo.setSortOrder(e.getSortOrder());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        vo.setUpdatedAt(e.getUpdatedAt());
        return vo;
    }

    private OpsFeedbackVO toFeedbackVO(OpsFeedback e) {
        OpsFeedbackVO vo = new OpsFeedbackVO();
        vo.setId(e.getId());
        vo.setUserId(e.getUserId());
        vo.setUsername(e.getUsername());
        vo.setTitle(e.getTitle());
        vo.setContent(e.getContent());
        vo.setReplyContent(e.getReplyContent());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        vo.setRepliedAt(e.getRepliedAt());
        return vo;
    }
}
