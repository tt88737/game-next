package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.OpsLandingPageSaveReq;
import com.gamenext.system.dto.OpsLandingPageVO;
import com.gamenext.system.dto.OpsSitePartnerSaveReq;
import com.gamenext.system.entity.OpsLandingPage;
import com.gamenext.system.entity.OpsSitePartner;
import com.gamenext.system.mapper.OpsLandingPageMapper;
import com.gamenext.system.mapper.OpsSitePartnerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class OpsLandingPageService {

    private static final Pattern PAGE_CODE_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{2,64}$");
    private static final Set<String> VALID_TEMPLATE_TYPES = Set.of("APP_STORE_IMITATION", "BONUS_CLAIM", "VIP_PROMO");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_RATE = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal DEFAULT_RATING = new BigDecimal("4.9");

    private final OpsLandingPageMapper opsLandingPageMapper;
    private final OpsSitePartnerMapper opsSitePartnerMapper;

    // ==================== 落地页模板 ====================

    public List<OpsLandingPageVO> listLandingPages(String templateType, String channelCode, Integer status, String keyword) {
        String tpl = normalizeUpper(templateType);
        String ch = StringUtils.hasText(channelCode) ? channelCode.trim() : null;
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;

        return opsLandingPageMapper.selectList(
                        new LambdaQueryWrapper<OpsLandingPage>()
                                .eq(tpl != null, OpsLandingPage::getTemplateType, tpl)
                                .eq(ch != null, OpsLandingPage::getChannelCode, ch)
                                .eq(status != null, OpsLandingPage::getStatus, status)
                                .and(kw != null, w -> w.like(OpsLandingPage::getPageCode, kw)
                                        .or().like(OpsLandingPage::getPageName, kw)
                                        .or().like(OpsLandingPage::getTitle, kw))
                                .orderByDesc(OpsLandingPage::getId)
                ).stream()
                .map(this::toVO)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveLandingPage(OpsLandingPageSaveReq req) {
        String pageCode = req.getPageCode().trim();
        if (!PAGE_CODE_PATTERN.matcher(pageCode).matches()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "落地页编码仅支持 2-64 位字母、数字、下划线或中划线");
        }

        String templateType = normalizeUpper(req.getTemplateType());
        if (templateType == null) {
            templateType = "APP_STORE_IMITATION";
        }
        if (!VALID_TEMPLATE_TYPES.contains(templateType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的落地页模板类型：" + templateType);
        }

        String channelCode = StringUtils.hasText(req.getChannelCode()) ? req.getChannelCode().trim() : "default";
        String targetUrl = StringUtils.hasText(req.getTargetUrl()) ? req.getTargetUrl().trim() : "/login?tab=register";
        validateSafeUrlOrPath(targetUrl, "跳转目标地址须为 http/https 或以 / 开头的相对路径");

        String appIconUrl = req.getAppIconUrl() == null ? "" : req.getAppIconUrl().trim();
        if (StringUtils.hasText(appIconUrl)) {
            validateSafeUrlOrPath(appIconUrl, "应用图标地址须为 http/https 或以 / 开头的相对路径");
        }

        BigDecimal ratingScore = req.getRatingScore() == null
                ? DEFAULT_RATING
                : req.getRatingScore().setScale(1, RoundingMode.HALF_UP);
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        String screenshotsJson = StringUtils.hasText(req.getScreenshotsJson()) ? req.getScreenshotsJson().trim() : "[]";
        String reviewsJson = StringUtils.hasText(req.getReviewsJson()) ? req.getReviewsJson().trim() : "[]";
        String subtitle = req.getSubtitle() == null ? "" : req.getSubtitle().trim();
        String downloadText = StringUtils.hasText(req.getDownloadText()) ? req.getDownloadText().trim() : "500K+ 下载";
        String developerName = StringUtils.hasText(req.getDeveloperName()) ? req.getDeveloperName().trim() : "Game Next Studio";
        String ctaText = StringUtils.hasText(req.getCtaText()) ? req.getCtaText().trim() : "免费安装 · 立即开玩";

        if (req.getId() != null && req.getId() > 0) {
            OpsLandingPage existing = opsLandingPageMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在");
            }
            existing.setPageCode(pageCode);
            existing.setPageName(req.getPageName().trim());
            existing.setTemplateType(templateType);
            existing.setChannelCode(channelCode);
            existing.setTitle(req.getTitle().trim());
            existing.setSubtitle(subtitle);
            existing.setAppIconUrl(appIconUrl);
            existing.setRatingScore(ratingScore);
            existing.setDownloadText(downloadText);
            existing.setDeveloperName(developerName);
            existing.setScreenshotsJson(screenshotsJson);
            existing.setReviewsJson(reviewsJson);
            existing.setCtaText(ctaText);
            existing.setTargetUrl(targetUrl);
            existing.setStatus(status);
            existing.setUpdateTime(now);
            try {
                opsLandingPageMapper.updateById(existing);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "落地页编码已存在");
            }
            return existing.getId();
        }

        OpsLandingPage entity = new OpsLandingPage();
        entity.setPageCode(pageCode);
        entity.setPageName(req.getPageName().trim());
        entity.setTemplateType(templateType);
        entity.setChannelCode(channelCode);
        entity.setTitle(req.getTitle().trim());
        entity.setSubtitle(subtitle);
        entity.setAppIconUrl(appIconUrl);
        entity.setRatingScore(ratingScore);
        entity.setDownloadText(downloadText);
        entity.setDeveloperName(developerName);
        entity.setScreenshotsJson(screenshotsJson);
        entity.setReviewsJson(reviewsJson);
        entity.setCtaText(ctaText);
        entity.setTargetUrl(targetUrl);
        entity.setPvCount(0L);
        entity.setClickCount(0L);
        entity.setStatus(status);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        try {
            opsLandingPageMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "落地页编码已存在");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteLandingPage(Long id) {
        OpsLandingPage existing = opsLandingPageMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在");
        }
        opsLandingPageMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsLandingPageVO getPublicLandingPage(String pageCode) {
        String code = pageCode == null ? "" : pageCode.trim();
        int updated = opsLandingPageMapper.incrementPvCount(code);
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在或已停用");
        }
        OpsLandingPage page = opsLandingPageMapper.selectOne(
                new LambdaQueryWrapper<OpsLandingPage>()
                        .eq(OpsLandingPage::getPageCode, code)
                        .eq(OpsLandingPage::getStatus, 1)
                        .last("LIMIT 1")
        );
        if (page == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在或已停用");
        }
        return toVO(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsLandingPageVO trackLandingClick(String pageCode) {
        String code = pageCode == null ? "" : pageCode.trim();
        int updated = opsLandingPageMapper.incrementClickCount(code);
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在或已停用");
        }
        OpsLandingPage page = opsLandingPageMapper.selectOne(
                new LambdaQueryWrapper<OpsLandingPage>()
                        .eq(OpsLandingPage::getPageCode, code)
                        .eq(OpsLandingPage::getStatus, 1)
                        .last("LIMIT 1")
        );
        if (page == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "落地页不存在或已停用");
        }
        return toVO(page);
    }

    // ==================== 首页合作伙伴徽标 ====================

    public List<OpsSitePartner> listSitePartners(String name, Integer status) {
        String kw = StringUtils.hasText(name) ? name.trim() : null;
        return opsSitePartnerMapper.selectList(
                new LambdaQueryWrapper<OpsSitePartner>()
                        .like(kw != null, OpsSitePartner::getName, kw)
                        .eq(status != null, OpsSitePartner::getStatus, status)
                        .orderByAsc(OpsSitePartner::getSortOrder)
                        .orderByAsc(OpsSitePartner::getId)
        );
    }

    public List<OpsSitePartner> listEnabledPartners() {
        return opsSitePartnerMapper.selectList(
                new LambdaQueryWrapper<OpsSitePartner>()
                        .eq(OpsSitePartner::getStatus, 1)
                        .orderByAsc(OpsSitePartner::getSortOrder)
                        .orderByAsc(OpsSitePartner::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveSitePartner(OpsSitePartnerSaveReq req) {
        String name = req.getName().trim();
        String logoUrl = req.getLogoUrl() == null ? "" : req.getLogoUrl().trim();
        String linkUrl = req.getLinkUrl() == null ? "" : req.getLinkUrl().trim();
        if (StringUtils.hasText(logoUrl)) {
            validateSafeUrlOrPath(logoUrl, "Logo 地址须为 http/https 或以 / 开头的相对路径");
        }
        if (StringUtils.hasText(linkUrl)) {
            validateSafeUrlOrPath(linkUrl, "跳转链接须为 http/https 或以 / 开头的相对路径");
        }
        int sortOrder = req.getSortOrder() == null ? 0 : req.getSortOrder();
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;

        if (req.getId() != null && req.getId() > 0) {
            OpsSitePartner existing = opsSitePartnerMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "合作伙伴记录不存在");
            }
            existing.setName(name);
            existing.setLogoUrl(logoUrl);
            existing.setLinkUrl(linkUrl);
            existing.setSortOrder(sortOrder);
            existing.setStatus(status);
            opsSitePartnerMapper.updateById(existing);
            return existing.getId();
        }

        OpsSitePartner entity = new OpsSitePartner();
        entity.setName(name);
        entity.setLogoUrl(logoUrl);
        entity.setLinkUrl(linkUrl);
        entity.setSortOrder(sortOrder);
        entity.setStatus(status);
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        opsSitePartnerMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteSitePartner(Long id) {
        OpsSitePartner existing = opsSitePartnerMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "合作伙伴记录不存在");
        }
        opsSitePartnerMapper.deleteById(id);
    }

    // ==================== 辅助方法 ====================

    private OpsLandingPageVO toVO(OpsLandingPage entity) {
        OpsLandingPageVO vo = new OpsLandingPageVO();
        vo.setId(entity.getId());
        vo.setPageCode(entity.getPageCode());
        vo.setPageName(entity.getPageName());
        vo.setTemplateType(entity.getTemplateType());
        vo.setChannelCode(entity.getChannelCode());
        vo.setTitle(entity.getTitle());
        vo.setSubtitle(entity.getSubtitle());
        vo.setAppIconUrl(entity.getAppIconUrl());
        vo.setRatingScore(entity.getRatingScore());
        vo.setDownloadText(entity.getDownloadText());
        vo.setDeveloperName(entity.getDeveloperName());
        vo.setScreenshotsJson(entity.getScreenshotsJson());
        vo.setReviewsJson(entity.getReviewsJson());
        vo.setCtaText(entity.getCtaText());
        vo.setTargetUrl(entity.getTargetUrl());
        vo.setSharePath("/lp/" + entity.getPageCode());
        long pv = entity.getPvCount() == null ? 0L : entity.getPvCount();
        long clicks = entity.getClickCount() == null ? 0L : entity.getClickCount();
        vo.setPvCount(pv);
        vo.setClickCount(clicks);
        vo.setCtrPercent(pv > 0
                ? BigDecimal.valueOf(clicks).multiply(HUNDRED).divide(BigDecimal.valueOf(pv), 2, RoundingMode.HALF_UP)
                : ZERO_RATE);
        vo.setStatus(entity.getStatus());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }

    private void validateSafeUrlOrPath(String url, String msg) {
        if (url.startsWith("/") && !url.startsWith("//")) {
            return;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new BizException(ErrorCode.PARAM_ERROR, msg);
        }
        try {
            URI uri = URI.create(url);
            if (!StringUtils.hasText(uri.getHost())) {
                throw new BizException(ErrorCode.PARAM_ERROR, msg);
            }
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, msg);
        }
    }

    private String normalizeUpper(String value) {
        return StringUtils.hasText(value) ? value.trim().toUpperCase(Locale.ROOT) : null;
    }
}
