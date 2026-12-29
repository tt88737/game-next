package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.OpsAppDownloadSaveReq;
import com.gamenext.system.dto.OpsDomainCheckRespVO;
import com.gamenext.system.dto.OpsDomainSaveReq;
import com.gamenext.system.dto.PromotionEffectVO;
import com.gamenext.system.entity.OpsAppDownload;
import com.gamenext.system.entity.OpsChannel;
import com.gamenext.system.entity.OpsDomainPool;
import com.gamenext.system.mapper.OpsAppDownloadMapper;
import com.gamenext.system.mapper.OpsChannelMapper;
import com.gamenext.system.mapper.OpsDomainPoolMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OpsPromotionHubService {

    private static final Set<String> VALID_DOMAIN_TYPES = Set.of("H5_MAIN", "LANDING", "DOWNLOAD", "API");
    private static final Set<String> VALID_DOMAIN_STATUSES = Set.of("ACTIVE", "STANDBY", "BLOCKED");
    private static final Set<String> VALID_PLATFORMS = Set.of("ANDROID", "IOS", "PWA");
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal ZERO_MONEY = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final int CHECK_TIMEOUT_MS = 3000;

    private final OpsDomainPoolMapper opsDomainPoolMapper;
    private final OpsAppDownloadMapper opsAppDownloadMapper;
    private final OpsChannelMapper opsChannelMapper;

    // ==================== 多域名防封池 ====================

    public List<OpsDomainPool> listDomains(String domainType, String channelCode, String status, String keyword) {
        String normalizedType = normalizeUpper(domainType);
        String normalizedStatus = normalizeUpper(status);
        String kw = StringUtils.hasText(keyword) ? keyword.trim() : null;
        String ch = StringUtils.hasText(channelCode) ? channelCode.trim() : null;

        return opsDomainPoolMapper.selectList(
                new LambdaQueryWrapper<OpsDomainPool>()
                        .eq(normalizedType != null, OpsDomainPool::getDomainType, normalizedType)
                        .eq(ch != null, OpsDomainPool::getChannelCode, ch)
                        .eq(normalizedStatus != null, OpsDomainPool::getStatus, normalizedStatus)
                        .and(kw != null, w -> w.like(OpsDomainPool::getDomainUrl, kw)
                                .or().like(OpsDomainPool::getChannelCode, kw)
                                .or().like(OpsDomainPool::getRemark, kw))
                        .orderByDesc(OpsDomainPool::getIsPrimary)
                        .orderByAsc(OpsDomainPool::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveDomain(OpsDomainSaveReq req) {
        String domainUrl = req.getDomainUrl().trim();
        validateHttpUrl(domainUrl, "域名地址必须以 http:// 或 https:// 开头");

        String domainType = normalizeUpper(req.getDomainType());
        if (domainType == null) {
            domainType = "H5_MAIN";
        }
        if (!VALID_DOMAIN_TYPES.contains(domainType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的域名类型：" + domainType);
        }

        String channelCode = req.getChannelCode() == null ? "" : req.getChannelCode().trim();
        String remark = req.getRemark() == null ? "" : req.getRemark().trim();
        int isPrimary = req.getIsPrimary() != null && req.getIsPrimary() == 1 ? 1 : 0;

        String status = normalizeUpper(req.getStatus());
        if (status == null) {
            status = isPrimary == 1 ? "ACTIVE" : "STANDBY";
        }
        if (!VALID_DOMAIN_STATUSES.contains(status)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的域名状态：" + status);
        }
        if (isPrimary == 1) {
            status = "ACTIVE";
            opsDomainPoolMapper.demotePrimaryByType(domainType);
        }

        if (req.getId() != null && req.getId() > 0) {
            OpsDomainPool existing = opsDomainPoolMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "域名记录不存在");
            }
            existing.setDomainUrl(domainUrl);
            existing.setDomainType(domainType);
            existing.setChannelCode(channelCode);
            existing.setStatus(status);
            existing.setIsPrimary(isPrimary);
            existing.setRemark(remark);
            try {
                opsDomainPoolMapper.updateById(existing);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "域名地址已存在");
            }
            return existing.getId();
        }

        OpsDomainPool entity = new OpsDomainPool();
        entity.setDomainUrl(domainUrl);
        entity.setDomainType(domainType);
        entity.setChannelCode(channelCode);
        entity.setStatus(status);
        entity.setIsPrimary(isPrimary);
        entity.setRemark(remark);
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            opsDomainPoolMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "域名地址已存在");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDomain(Long id) {
        OpsDomainPool existing = opsDomainPoolMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "域名记录不存在");
        }
        opsDomainPoolMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsDomainPool switchPrimaryDomain(Long id) {
        OpsDomainPool target = opsDomainPoolMapper.selectById(id);
        if (target == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "域名记录不存在");
        }
        opsDomainPoolMapper.demotePrimaryByType(target.getDomainType());
        opsDomainPoolMapper.promoteToPrimary(id);
        return opsDomainPoolMapper.selectById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsDomainCheckRespVO checkDomain(Long id) {
        OpsDomainPool target = opsDomainPoolMapper.selectById(id);
        if (target == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "域名记录不存在");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        OpsDomainCheckRespVO resp = new OpsDomainCheckRespVO();
        resp.setId(target.getId());
        resp.setDomainUrl(target.getDomainUrl());
        resp.setLastCheckTime(now);

        URI uri;
        try {
            uri = URI.create(target.getDomainUrl().trim());
        } catch (IllegalArgumentException ex) {
            return finishDomainCheck(target, resp, now, false, null, "INVALID_URL", "域名 URL 格式不合法");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if ((!"http".equals(scheme) && !"https".equals(scheme)) || !StringUtils.hasText(host)) {
            return finishDomainCheck(target, resp, now, false, null, "INVALID_URL", "域名须为有效的 http/https 地址");
        }

        if ("example".equals(host) || host.endsWith(".example")) {
            return finishDomainCheck(target, resp, now, true, 200, "MOCK_OK", "演示域名规范校验通过（已跳过公网探测）");
        }

        if (isDisallowedInternalHost(host)) {
            return finishDomainCheck(target, resp, now, false, null, "BLOCKED_INTERNAL", "禁止探测内网或本机地址");
        }

        HttpURLConnection conn = null;
        try {
            URL url = uri.toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("HEAD");
            conn.setConnectTimeout(CHECK_TIMEOUT_MS);
            conn.setReadTimeout(CHECK_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            int code = conn.getResponseCode();
            boolean ok = code >= 200 && code < 400;
            String msg = ok ? "域名连通性正常（HTTP " + code + "）" : "域名响应异常（HTTP " + code + "）";
            return finishDomainCheck(target, resp, now, ok, code, ok ? "OK" : "HTTP_ERROR", msg);
        } catch (IOException ex) {
            log.warn("Domain health check failed for id={}, url={}, err={}", id, target.getDomainUrl(), ex.getMessage());
            return finishDomainCheck(target, resp, now, false, null, "UNREACHABLE", "域名连接失败：" + ex.getMessage());
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    public OpsDomainPool getActiveDomain(String domainType, String channelCode) {
        String normalizedType = normalizeUpper(domainType);
        if (normalizedType == null) {
            normalizedType = "H5_MAIN";
        }
        String ch = StringUtils.hasText(channelCode) ? channelCode.trim() : null;

        if (ch != null) {
            OpsDomainPool byChannel = opsDomainPoolMapper.selectOne(
                    new LambdaQueryWrapper<OpsDomainPool>()
                            .eq(OpsDomainPool::getDomainType, normalizedType)
                            .eq(OpsDomainPool::getChannelCode, ch)
                            .eq(OpsDomainPool::getStatus, "ACTIVE")
                            .orderByDesc(OpsDomainPool::getIsPrimary)
                            .orderByAsc(OpsDomainPool::getId)
                            .last("LIMIT 1")
            );
            if (byChannel != null) {
                return byChannel;
            }
        }

        OpsDomainPool globalActive = opsDomainPoolMapper.selectOne(
                new LambdaQueryWrapper<OpsDomainPool>()
                        .eq(OpsDomainPool::getDomainType, normalizedType)
                        .eq(OpsDomainPool::getChannelCode, "")
                        .eq(OpsDomainPool::getStatus, "ACTIVE")
                        .orderByDesc(OpsDomainPool::getIsPrimary)
                        .orderByAsc(OpsDomainPool::getId)
                        .last("LIMIT 1")
        );
        if (globalActive != null) {
            return globalActive;
        }

        OpsDomainPool anyActive = opsDomainPoolMapper.selectOne(
                new LambdaQueryWrapper<OpsDomainPool>()
                        .eq(OpsDomainPool::getDomainType, normalizedType)
                        .eq(OpsDomainPool::getStatus, "ACTIVE")
                        .orderByDesc(OpsDomainPool::getIsPrimary)
                        .orderByAsc(OpsDomainPool::getId)
                        .last("LIMIT 1")
        );
        if (anyActive != null) {
            return anyActive;
        }

        return opsDomainPoolMapper.selectOne(
                new LambdaQueryWrapper<OpsDomainPool>()
                        .eq(OpsDomainPool::getDomainType, normalizedType)
                        .eq(OpsDomainPool::getStatus, "STANDBY")
                        .orderByDesc(OpsDomainPool::getIsPrimary)
                        .orderByAsc(OpsDomainPool::getId)
                        .last("LIMIT 1")
        );
    }

    // ==================== APK 分包管理 ====================

    public List<OpsAppDownload> listAppDownloads(String channelCode, String platform, Integer status) {
        String ch = StringUtils.hasText(channelCode) ? channelCode.trim() : null;
        String plat = normalizeUpper(platform);
        return opsAppDownloadMapper.selectList(
                new LambdaQueryWrapper<OpsAppDownload>()
                        .eq(ch != null, OpsAppDownload::getChannelCode, ch)
                        .eq(plat != null, OpsAppDownload::getPlatform, plat)
                        .eq(status != null, OpsAppDownload::getStatus, status)
                        .orderByDesc(OpsAppDownload::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveAppDownload(OpsAppDownloadSaveReq req) {
        String channelCode = StringUtils.hasText(req.getChannelCode()) ? req.getChannelCode().trim() : "default";
        String platform = normalizeUpper(req.getPlatform());
        if (platform == null) {
            platform = "ANDROID";
        }
        if (!VALID_PLATFORMS.contains(platform)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的平台类型：" + platform);
        }

        String versionName = StringUtils.hasText(req.getVersionName()) ? req.getVersionName().trim() : "1.0.0";
        String downloadUrl = req.getDownloadUrl().trim();
        validateSafeUrlOrPath(downloadUrl, "下载地址须为 http/https 或以 / 开头的相对路径");

        int forceUpdate = req.getForceUpdate() != null && req.getForceUpdate() == 1 ? 1 : 0;
        String releaseNotes = req.getReleaseNotes() == null ? "" : req.getReleaseNotes().trim();
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (req.getId() != null && req.getId() > 0) {
            OpsAppDownload existing = opsAppDownloadMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "安装包记录不存在");
            }
            existing.setChannelCode(channelCode);
            existing.setPlatform(platform);
            existing.setVersionName(versionName);
            existing.setDownloadUrl(downloadUrl);
            existing.setForceUpdate(forceUpdate);
            existing.setReleaseNotes(releaseNotes);
            existing.setStatus(status);
            existing.setUpdateTime(now);
            opsAppDownloadMapper.updateById(existing);
            return existing.getId();
        }

        OpsAppDownload entity = new OpsAppDownload();
        entity.setChannelCode(channelCode);
        entity.setPlatform(platform);
        entity.setVersionName(versionName);
        entity.setDownloadUrl(downloadUrl);
        entity.setForceUpdate(forceUpdate);
        entity.setReleaseNotes(releaseNotes);
        entity.setDownloadCount(0L);
        entity.setStatus(status);
        entity.setUpdateTime(now);
        opsAppDownloadMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteAppDownload(Long id) {
        OpsAppDownload existing = opsAppDownloadMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "安装包记录不存在");
        }
        opsAppDownloadMapper.deleteById(id);
    }

    public OpsAppDownload getPublicAppDownload(String channelCode, String platform) {
        String plat = normalizeUpper(platform);
        if (plat == null) {
            plat = "ANDROID";
        }
        String ch = StringUtils.hasText(channelCode) ? channelCode.trim() : null;

        if (ch != null) {
            OpsAppDownload byChannel = opsAppDownloadMapper.selectOne(
                    new LambdaQueryWrapper<OpsAppDownload>()
                            .eq(OpsAppDownload::getChannelCode, ch)
                            .eq(OpsAppDownload::getPlatform, plat)
                            .eq(OpsAppDownload::getStatus, 1)
                            .orderByDesc(OpsAppDownload::getId)
                            .last("LIMIT 1")
            );
            if (byChannel != null) {
                return byChannel;
            }
        }

        OpsAppDownload defaultPkg = opsAppDownloadMapper.selectOne(
                new LambdaQueryWrapper<OpsAppDownload>()
                        .eq(OpsAppDownload::getChannelCode, "default")
                        .eq(OpsAppDownload::getPlatform, plat)
                        .eq(OpsAppDownload::getStatus, 1)
                        .orderByDesc(OpsAppDownload::getId)
                        .last("LIMIT 1")
        );
        if (defaultPkg != null) {
            return defaultPkg;
        }

        return opsAppDownloadMapper.selectOne(
                new LambdaQueryWrapper<OpsAppDownload>()
                        .eq(OpsAppDownload::getPlatform, plat)
                        .eq(OpsAppDownload::getStatus, 1)
                        .orderByDesc(OpsAppDownload::getId)
                        .last("LIMIT 1")
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public OpsAppDownload trackAppDownload(Long id) {
        int updated = opsAppDownloadMapper.incrementDownloadCount(id);
        if (updated == 0) {
            throw new BizException(ErrorCode.NOT_FOUND, "安装包不存在或已停用");
        }
        return opsAppDownloadMapper.selectById(id);
    }

    // ==================== 推广效果转化报表 ====================

    public List<PromotionEffectVO> getPromotionEffect(String channelCode, String keyword) {
        String chFilter = StringUtils.hasText(channelCode) ? channelCode.trim() : null;
        String kw = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase(Locale.ROOT) : null;

        List<OpsChannel> channels = opsChannelMapper.selectList(
                new LambdaQueryWrapper<OpsChannel>().orderByAsc(OpsChannel::getId)
        );
        Map<String, OpsChannel> channelMap = new LinkedHashMap<>();
        for (OpsChannel c : channels) {
            if (StringUtils.hasText(c.getChannelCode())) {
                channelMap.put(c.getChannelCode(), c);
            }
        }

        Map<String, Long> downloadMap = new HashMap<>();
        for (OpsAppDownloadMapper.ChannelDownloadRow row : opsAppDownloadMapper.sumDownloadsByChannel()) {
            if (StringUtils.hasText(row.getChannelCode())) {
                downloadMap.put(row.getChannelCode(), row.getDownloadCount() == null ? 0L : row.getDownloadCount());
            }
        }

        Map<String, Long> registerMap = new HashMap<>();
        for (OpsChannelMapper.ChannelRegisterRow row : opsChannelMapper.countRegistersByChannel()) {
            if (StringUtils.hasText(row.getChannelCode())) {
                registerMap.put(row.getChannelCode(), row.getRegisterCount() == null ? 0L : row.getRegisterCount());
            }
        }

        Map<String, OpsAppDownloadMapper.ChannelRechargeEffectRow> rechargeMap = new HashMap<>();
        for (OpsAppDownloadMapper.ChannelRechargeEffectRow row : opsAppDownloadMapper.aggregateRechargeEffectByChannel()) {
            if (StringUtils.hasText(row.getChannelCode())) {
                rechargeMap.put(row.getChannelCode(), row);
            }
        }

        Map<String, BigDecimal> withdrawMap = new HashMap<>();
        for (OpsAppDownloadMapper.ChannelWithdrawRow row : opsAppDownloadMapper.sumWithdrawByChannel()) {
            if (StringUtils.hasText(row.getChannelCode())) {
                withdrawMap.put(row.getChannelCode(), safeMoney(row.getWithdrawTotal()));
            }
        }

        Map<String, String> allCodes = new LinkedHashMap<>();
        channelMap.forEach((code, ch) -> allCodes.put(code, ch.getChannelName()));
        downloadMap.keySet().forEach(code -> allCodes.putIfAbsent(code, code));
        registerMap.keySet().forEach(code -> allCodes.putIfAbsent(code, code));
        rechargeMap.keySet().forEach(code -> allCodes.putIfAbsent(code, code));
        withdrawMap.keySet().forEach(code -> allCodes.putIfAbsent(code, code));

        List<PromotionEffectVO> result = new ArrayList<>();
        for (Map.Entry<String, String> entry : allCodes.entrySet()) {
            String code = entry.getKey();
            String name = entry.getValue();
            if (chFilter != null && !chFilter.equals(code)) {
                continue;
            }
            if (kw != null
                    && !code.toLowerCase(Locale.ROOT).contains(kw)
                    && !name.toLowerCase(Locale.ROOT).contains(kw)) {
                continue;
            }

            OpsChannel ch = channelMap.get(code);
            BigDecimal adCost = ch == null ? ZERO_MONEY : safeMoney(ch.getAdCost());
            OpsAppDownloadMapper.ChannelRechargeEffectRow rc = rechargeMap.get(code);

            long firstUsers = rc != null && rc.getFirstRechargeUsers() != null ? rc.getFirstRechargeUsers() : 0L;
            BigDecimal firstAmount = rc == null ? ZERO_MONEY : safeMoney(rc.getFirstRechargeAmount());
            long repeatUsers = rc != null && rc.getRepeatRechargeUsers() != null ? rc.getRepeatRechargeUsers() : 0L;
            BigDecimal repeatAmount = rc == null ? ZERO_MONEY : safeMoney(rc.getRepeatRechargeAmount());
            BigDecimal totalRecharge = rc == null ? ZERO_MONEY : safeMoney(rc.getTotalRechargeAmount());
            BigDecimal withdrawTotal = withdrawMap.getOrDefault(code, ZERO_MONEY);
            BigDecimal netProfit = totalRecharge.subtract(withdrawTotal).setScale(2, RoundingMode.HALF_UP);

            BigDecimal roi = ZERO_MONEY;
            if (adCost.compareTo(BigDecimal.ZERO) > 0) {
                roi = totalRecharge.subtract(adCost)
                        .divide(adCost, 4, RoundingMode.HALF_UP)
                        .multiply(HUNDRED)
                        .setScale(2, RoundingMode.HALF_UP);
            }

            PromotionEffectVO vo = new PromotionEffectVO();
            vo.setChannelCode(code);
            vo.setChannelName(name);
            vo.setAdCost(adCost);
            vo.setDownloadCount(downloadMap.getOrDefault(code, 0L));
            vo.setRegisterCount(registerMap.getOrDefault(code, 0L));
            vo.setFirstRechargeUsers(firstUsers);
            vo.setFirstRechargeAmount(firstAmount);
            vo.setRepeatRechargeUsers(repeatUsers);
            vo.setRepeatRechargeAmount(repeatAmount);
            vo.setTotalRechargeAmount(totalRecharge);
            vo.setWithdrawTotal(withdrawTotal);
            vo.setNetProfit(netProfit);
            vo.setRoiPercent(roi);
            result.add(vo);
        }
        return result;
    }

    // ==================== 辅助方法 ====================

    private OpsDomainCheckRespVO finishDomainCheck(OpsDomainPool target,
                                                   OpsDomainCheckRespVO resp,
                                                   LocalDateTime now,
                                                   boolean ok,
                                                   Integer httpStatus,
                                                   String status,
                                                   String message) {
        int checkOkFlag = ok ? 1 : 0;
        target.setLastCheckTime(now);
        target.setLastCheckOk(checkOkFlag);
        opsDomainPoolMapper.updateById(target);

        resp.setOk(ok);
        resp.setLastCheckOk(checkOkFlag);
        resp.setHttpStatus(httpStatus);
        resp.setStatus(status);
        resp.setMessage(message);
        return resp;
    }

    private void validateHttpUrl(String url, String msg) {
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

    private void validateSafeUrlOrPath(String url, String msg) {
        if (url.startsWith("/") && !url.startsWith("//")) {
            return;
        }
        validateHttpUrl(url, msg);
    }

    private boolean isDisallowedInternalHost(String host) {
        if ("localhost".equals(host) || host.endsWith(".local") || host.endsWith(".internal")) {
            return true;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress addr : addresses) {
                if (addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                        || addr.isAnyLocalAddress() || addr.isSiteLocalAddress()
                        || addr.isMulticastAddress()) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    private String normalizeUpper(String value) {
        return StringUtils.hasText(value) ? value.trim().toUpperCase(Locale.ROOT) : null;
    }

    private BigDecimal safeMoney(BigDecimal value) {
        return value == null ? ZERO_MONEY : value.setScale(2, RoundingMode.HALF_UP);
    }
}
