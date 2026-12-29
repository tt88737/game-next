package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.member.dto.MemberBlacklistCreateReq;
import com.gamenext.member.dto.MemberBlacklistVO;
import com.gamenext.member.dto.MemberLoginLogVO;
import com.gamenext.member.dto.SameDeviceSummaryVO;
import com.gamenext.member.dto.SameIpSummaryVO;
import com.gamenext.member.entity.MemberBlacklist;
import com.gamenext.member.entity.MemberLoginLog;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberBlacklistMapper;
import com.gamenext.member.mapper.MemberLoginLogMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MemberRiskService {

    private static final Set<String> ALLOWED_BLOCK_TYPES = Set.of("BETTING", "ACTIVITY");

    private final MemberLoginLogMapper loginLogMapper;
    private final MemberBlacklistMapper blacklistMapper;
    private final MemberUserMapper memberUserMapper;

    public void recordLoginSuccess(Long userId, String username, String loginIp, String userAgent) {
        recordLoginSuccess(userId, username, loginIp, userAgent, null);
    }

    public void recordLoginSuccess(Long userId, String username, String loginIp, String userAgent, String deviceFp) {
        MemberLoginLog log = new MemberLoginLog();
        log.setUserId(userId);
        log.setUsername(username);
        log.setLoginIp(StringUtils.hasText(loginIp) ? truncate(loginIp.trim(), 64) : "unknown");
        log.setDeviceFp(StringUtils.hasText(deviceFp) ? truncate(deviceFp.trim(), 64) : "");
        log.setUserAgent(StringUtils.hasText(userAgent) ? truncate(userAgent.trim(), 512) : "");
        log.setLoginStatus("SUCCESS");
        log.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        loginLogMapper.insert(log);
    }

    public PageResult<MemberLoginLogVO> pageLoginLogs(String username, String ip, long page, long size) {
        long safePage = Math.max(page, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);
        Page<MemberLoginLog> pageResult = loginLogMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<MemberLoginLog>()
                        .like(StringUtils.hasText(username), MemberLoginLog::getUsername,
                                username == null ? null : username.trim())
                        .like(StringUtils.hasText(ip), MemberLoginLog::getLoginIp,
                                ip == null ? null : ip.trim())
                        .orderByDesc(MemberLoginLog::getId)
        );
        List<MemberLoginLogVO> vos = pageResult.getRecords().stream().map(this::toLoginLogVO).toList();
        return PageResult.of(vos, pageResult.getTotal(), pageResult.getCurrent(), pageResult.getSize());
    }

    public List<SameIpSummaryVO> listSameIpAccounts() {
        List<MemberLoginLog> logs = loginLogMapper.selectList(
                new LambdaQueryWrapper<MemberLoginLog>()
                        .select(MemberLoginLog::getLoginIp, MemberLoginLog::getUsername, MemberLoginLog::getCreatedAt)
                        .isNotNull(MemberLoginLog::getLoginIp)
                        .ne(MemberLoginLog::getLoginIp, "")
        );
        Map<String, Set<String>> ipUsers = new LinkedHashMap<>();
        Map<String, LocalDateTime> ipLastTime = new LinkedHashMap<>();
        for (MemberLoginLog log : logs) {
            if (!StringUtils.hasText(log.getLoginIp()) || !StringUtils.hasText(log.getUsername())) {
                continue;
            }
            String ip = log.getLoginIp();
            ipUsers.computeIfAbsent(ip, k -> new LinkedHashSet<>()).add(log.getUsername());
            if (log.getCreatedAt() != null) {
                ipLastTime.merge(ip, log.getCreatedAt(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        return ipUsers.entrySet().stream()
                .filter(e -> e.getValue().size() > 1)
                .map(e -> new SameIpSummaryVO(
                        e.getKey(),
                        e.getValue().size(),
                        new ArrayList<>(e.getValue()),
                        ipLastTime.get(e.getKey())
                ))
                .sorted(Comparator.comparingInt(SameIpSummaryVO::getAccountCount).reversed())
                .toList();
    }

    public List<SameDeviceSummaryVO> listSameDeviceAccounts() {
        List<MemberLoginLog> logs = loginLogMapper.selectList(
                new LambdaQueryWrapper<MemberLoginLog>()
                        .select(MemberLoginLog::getDeviceFp, MemberLoginLog::getUserId, MemberLoginLog::getUsername, MemberLoginLog::getCreatedAt)
                        .isNotNull(MemberLoginLog::getDeviceFp)
                        .ne(MemberLoginLog::getDeviceFp, "")
        );
        Map<String, Set<Long>> fpUserIds = new LinkedHashMap<>();
        Map<String, Set<String>> fpAccounts = new LinkedHashMap<>();
        Map<String, LocalDateTime> fpLastTime = new LinkedHashMap<>();
        for (MemberLoginLog log : logs) {
            if (!StringUtils.hasText(log.getDeviceFp()) || log.getUserId() == null) {
                continue;
            }
            String fp = log.getDeviceFp();
            fpUserIds.computeIfAbsent(fp, k -> new LinkedHashSet<>()).add(log.getUserId());
            if (StringUtils.hasText(log.getUsername())) {
                fpAccounts.computeIfAbsent(fp, k -> new LinkedHashSet<>()).add(log.getUsername());
            }
            if (log.getCreatedAt() != null) {
                fpLastTime.merge(fp, log.getCreatedAt(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        return fpUserIds.entrySet().stream()
                .filter(e -> e.getValue().size() >= 2)
                .map(e -> {
                    String fp = e.getKey();
                    return new SameDeviceSummaryVO(
                            fp,
                            e.getValue().size(),
                            new ArrayList<>(e.getValue()),
                            new ArrayList<>(fpAccounts.getOrDefault(fp, Set.of())),
                            fpLastTime.get(fp)
                    );
                })
                .sorted(Comparator.comparingInt(SameDeviceSummaryVO::getAccountCount).reversed()
                        .thenComparing(SameDeviceSummaryVO::getLastLoginTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public List<MemberBlacklistVO> listBlacklist(String username, String blockType) {
        String normType = StringUtils.hasText(blockType) ? blockType.trim().toUpperCase(Locale.ROOT) : null;
        return blacklistMapper.selectList(
                new LambdaQueryWrapper<MemberBlacklist>()
                        .eq(MemberBlacklist::getStatus, 1)
                        .like(StringUtils.hasText(username), MemberBlacklist::getUsername,
                                username == null ? null : username.trim())
                        .eq(normType != null, MemberBlacklist::getBlockType, normType)
                        .orderByDesc(MemberBlacklist::getId)
        ).stream().map(this::toBlacklistVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addBlacklist(MemberBlacklistCreateReq req) {
        String blockType = req.getBlockType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_BLOCK_TYPES.contains(blockType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "限制类型仅支持 BETTING 或 ACTIVITY");
        }
        MemberUser user = null;
        if (req.getUserId() != null && req.getUserId() > 0) {
            user = memberUserMapper.selectById(req.getUserId());
        } else if (StringUtils.hasText(req.getUsername())) {
            user = memberUserMapper.selectOne(
                    new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getAccount, req.getUsername().trim())
            );
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "请指定会员ID或会员账号");
        }
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }

        MemberBlacklist existing = blacklistMapper.selectOne(
                new LambdaQueryWrapper<MemberBlacklist>()
                        .eq(MemberBlacklist::getUserId, user.getId())
                        .eq(MemberBlacklist::getBlockType, blockType)
                        .eq(MemberBlacklist::getStatus, 1)
        );
        String reason = req.getReason() == null ? "" : req.getReason().trim();
        if (existing != null) {
            existing.setReason(reason);
            blacklistMapper.updateById(existing);
            return existing.getId();
        }

        MemberBlacklist entity = new MemberBlacklist();
        entity.setUserId(user.getId());
        entity.setUsername(user.getAccount());
        entity.setBlockType(blockType);
        entity.setReason(reason);
        entity.setStatus(1);
        entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        blacklistMapper.insert(entity);
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeBlacklist(Long id) {
        MemberBlacklist existing = blacklistMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "黑名单记录不存在");
        }
        existing.setStatus(0);
        blacklistMapper.updateById(existing);
    }

    public boolean isBlacklisted(Long userId, String blockType) {
        if (userId == null || !StringUtils.hasText(blockType)) {
            return false;
        }
        Long count = blacklistMapper.selectCount(
                new LambdaQueryWrapper<MemberBlacklist>()
                        .eq(MemberBlacklist::getUserId, userId)
                        .eq(MemberBlacklist::getBlockType, blockType.trim().toUpperCase(Locale.ROOT))
                        .eq(MemberBlacklist::getStatus, 1)
        );
        return count != null && count > 0;
    }

    private MemberLoginLogVO toLoginLogVO(MemberLoginLog e) {
        MemberLoginLogVO vo = new MemberLoginLogVO();
        vo.setId(e.getId());
        vo.setUserId(e.getUserId());
        vo.setUsername(e.getUsername());
        vo.setLoginIp(e.getLoginIp());
        vo.setDeviceFp(e.getDeviceFp());
        vo.setUserAgent(e.getUserAgent());
        vo.setLoginStatus(e.getLoginStatus());
        vo.setCreatedAt(e.getCreatedAt());
        return vo;
    }

    private MemberBlacklistVO toBlacklistVO(MemberBlacklist e) {
        MemberBlacklistVO vo = new MemberBlacklistVO();
        vo.setId(e.getId());
        vo.setUserId(e.getUserId());
        vo.setUsername(e.getUsername());
        vo.setBlockType(e.getBlockType());
        vo.setReason(e.getReason());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        return vo;
    }

    private String truncate(String s, int maxLen) {
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
