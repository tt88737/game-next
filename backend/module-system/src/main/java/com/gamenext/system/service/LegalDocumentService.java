package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.LegalConsentApi;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.system.dto.LegalConsentReq;
import com.gamenext.system.dto.LegalDocumentSaveReq;
import com.gamenext.system.dto.LegalDocumentVO;
import com.gamenext.system.entity.MemberLegalConsent;
import com.gamenext.system.entity.SysLegalDocument;
import com.gamenext.system.mapper.MemberLegalConsentMapper;
import com.gamenext.system.mapper.SysLegalDocumentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LegalDocumentService implements LegalConsentApi {

    public static final Set<String> ALLOWED_DOC_TYPES = Set.of(
            "TERMS", "PRIVACY", "RESPONSIBLE_GAMING", "COOKIE"
    );
    public static final Set<String> ALLOWED_LOCALES = Set.of(
            "zh-CN", "en-US", "pt-BR", "vi-VN", "hi-IN"
    );
    private static final List<String> ORDERED_DOC_TYPES = List.of(
            "TERMS", "PRIVACY", "RESPONSIBLE_GAMING", "COOKIE"
    );

    private final SysLegalDocumentMapper legalDocumentMapper;
    private final MemberLegalConsentMapper legalConsentMapper;
    private final ObjectMapper objectMapper;

    public List<LegalDocumentVO> listAdminDocuments(String docType, String locale) {
        String normType = StringUtils.hasText(docType) ? docType.trim().toUpperCase(Locale.ROOT) : null;
        String normLocale = StringUtils.hasText(locale) ? locale.trim() : null;
        return legalDocumentMapper.selectList(
                new LambdaQueryWrapper<SysLegalDocument>()
                        .eq(normType != null, SysLegalDocument::getDocType, normType)
                        .eq(normLocale != null, SysLegalDocument::getLocale, normLocale)
                        .orderByAsc(SysLegalDocument::getDocType)
                        .orderByAsc(SysLegalDocument::getLocale)
        ).stream().map(e -> toVO(e, normLocale)).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public LegalDocumentVO saveDocument(LegalDocumentSaveReq req) {
        String docType = normalizeDocType(req.getDocType());
        String locale = normalizeLocale(req.getLocale());
        String version = req.getVersion().trim();
        String title = req.getTitle().trim();
        String contentMd = req.getContentMd();

        SysLegalDocument existing = legalDocumentMapper.selectOne(
                new LambdaQueryWrapper<SysLegalDocument>()
                        .eq(SysLegalDocument::getDocType, docType)
                        .eq(SysLegalDocument::getLocale, locale)
        );
        String beforeJson = existing == null ? null : AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toVO(existing, locale));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (existing == null) {
            existing = new SysLegalDocument();
            existing.setDocType(docType);
            existing.setLocale(locale);
            existing.setVersion(version);
            existing.setTitle(title);
            existing.setContentMd(contentMd);
            existing.setContentHtml(null);
            existing.setRequireReconsent(Boolean.TRUE.equals(req.getRequireReconsent()) ? 1 : 0);
            existing.setPublished(req.getPublished() == null || req.getPublished() ? 1 : 0);
            existing.setUpdateTime(now);
            legalDocumentMapper.insert(existing);
        } else {
            existing.setVersion(version);
            existing.setTitle(title);
            existing.setContentMd(contentMd);
            existing.setContentHtml(null);
            if (req.getRequireReconsent() != null) {
                existing.setRequireReconsent(req.getRequireReconsent() ? 1 : 0);
            }
            if (req.getPublished() != null) {
                existing.setPublished(req.getPublished() ? 1 : 0);
            }
            existing.setUpdateTime(now);
            legalDocumentMapper.updateById(existing);
        }
        LegalDocumentVO vo = toVO(existing, locale);
        AuditSnapshotContext.record(
                "LEGAL_DOCUMENT",
                docType + ":" + locale,
                beforeJson,
                AuditSnapshotSanitizer.sanitizeToJson(objectMapper, vo)
        );
        return vo;
    }

    public List<LegalDocumentVO> listPublicDocuments(String docType, String locale) {
        String reqLocale = StringUtils.hasText(locale) ? locale.trim() : "zh-CN";
        List<String> types = StringUtils.hasText(docType)
                ? List.of(normalizeDocType(docType))
                : ORDERED_DOC_TYPES;

        List<LegalDocumentVO> result = new ArrayList<>();
        for (String type : types) {
            SysLegalDocument doc = resolveWithFallback(type, reqLocale);
            if (doc != null) {
                result.add(toVO(doc, reqLocale));
            }
        }
        return result;
    }

    public List<LegalDocumentVO> listPendingReconsent(String locale) {
        Long userId = SecurityUtils.getCurrentUserId();
        String reqLocale = StringUtils.hasText(locale) ? locale.trim() : "zh-CN";

        Set<String> consentedKeys = legalConsentMapper.selectList(
                new LambdaQueryWrapper<MemberLegalConsent>()
                        .eq(MemberLegalConsent::getUserId, userId)
        ).stream().map(c -> c.getDocType() + "::" + c.getVersion()).collect(Collectors.toSet());

        List<LegalDocumentVO> pending = new ArrayList<>();
        for (String type : ORDERED_DOC_TYPES) {
            SysLegalDocument doc = resolveWithFallback(type, reqLocale);
            if (doc == null || !Integer.valueOf(1).equals(doc.getRequireReconsent())) {
                continue;
            }
            if (!consentedKeys.contains(doc.getDocType() + "::" + doc.getVersion())) {
                pending.add(toVO(doc, reqLocale));
            }
        }
        return pending;
    }

    @Transactional(rollbackFor = Exception.class)
    public void submitConsent(LegalConsentReq req, String clientIp) {
        Long userId = SecurityUtils.getCurrentUserId();
        String docType = normalizeDocType(req.getDocType());
        recordConsent(userId, docType, req.getVersion().trim(), clientIp);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordConsent(Long userId, String docType, String version, String clientIp) {
        if (userId == null || !StringUtils.hasText(docType) || !StringUtils.hasText(version)) {
            return;
        }
        String normType = docType.trim().toUpperCase(Locale.ROOT);
        String normVer = version.trim();
        Long count = legalConsentMapper.selectCount(
                new LambdaQueryWrapper<MemberLegalConsent>()
                        .eq(MemberLegalConsent::getUserId, userId)
                        .eq(MemberLegalConsent::getDocType, normType)
                        .eq(MemberLegalConsent::getVersion, normVer)
        );
        if (count != null && count > 0) {
            return;
        }
        MemberLegalConsent entity = new MemberLegalConsent();
        entity.setUserId(userId);
        entity.setDocType(normType);
        entity.setVersion(normVer);
        entity.setConsentIp(clientIp == null ? "" : (clientIp.length() > 64 ? clientIp.substring(0, 64) : clientIp));
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            legalConsentMapper.insert(entity);
        } catch (DuplicateKeyException ignored) {
            // 并发幂等忽略
        }
    }

    @Override
    public String getPublishedVersion(String docType, String locale) {
        if (!StringUtils.hasText(docType)) {
            return null;
        }
        SysLegalDocument doc = resolveWithFallback(docType.trim().toUpperCase(Locale.ROOT), locale);
        return doc != null ? doc.getVersion() : null;
    }

    private SysLegalDocument resolveWithFallback(String docType, String locale) {
        List<String> candidates = new ArrayList<>();
        if (StringUtils.hasText(locale)) {
            candidates.add(locale.trim());
        }
        if (!candidates.contains("en-US")) {
            candidates.add("en-US");
        }
        if (!candidates.contains("zh-CN")) {
            candidates.add("zh-CN");
        }
        for (String loc : candidates) {
            SysLegalDocument doc = legalDocumentMapper.selectOne(
                    new LambdaQueryWrapper<SysLegalDocument>()
                            .eq(SysLegalDocument::getDocType, docType)
                            .eq(SysLegalDocument::getLocale, loc)
                            .eq(SysLegalDocument::getPublished, 1)
            );
            if (doc != null) {
                return doc;
            }
        }
        return null;
    }

    private String normalizeDocType(String raw) {
        String norm = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_DOC_TYPES.contains(norm)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的协议类型: " + raw);
        }
        return norm;
    }

    private String normalizeLocale(String raw) {
        String norm = raw == null ? "" : raw.trim();
        if (!ALLOWED_LOCALES.contains(norm)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的协议语种: " + raw);
        }
        return norm;
    }

    private LegalDocumentVO toVO(SysLegalDocument e, String requestedLocale) {
        return LegalDocumentVO.builder()
                .id(e.getId())
                .docType(e.getDocType())
                .locale(e.getLocale())
                .requestedLocale(StringUtils.hasText(requestedLocale) ? requestedLocale : e.getLocale())
                .version(e.getVersion())
                .title(e.getTitle())
                .contentMd(e.getContentMd())
                .requireReconsent(Integer.valueOf(1).equals(e.getRequireReconsent()))
                .published(Integer.valueOf(1).equals(e.getPublished()))
                .updateTime(e.getUpdateTime())
                .build();
    }
}
