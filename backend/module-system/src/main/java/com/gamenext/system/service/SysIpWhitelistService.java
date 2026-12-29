package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.SysIpWhitelistSaveReq;
import com.gamenext.system.dto.SysIpWhitelistVO;
import com.gamenext.system.entity.SysIpWhitelist;
import com.gamenext.system.mapper.SysIpWhitelistMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysIpWhitelistService {

    private final SysIpWhitelistMapper ipWhitelistMapper;

    public List<SysIpWhitelistVO> listAll(String ipAddress, Integer status) {
        return ipWhitelistMapper.selectList(
                new LambdaQueryWrapper<SysIpWhitelist>()
                        .like(StringUtils.hasText(ipAddress), SysIpWhitelist::getIpAddress,
                                ipAddress == null ? null : ipAddress.trim())
                        .eq(status != null, SysIpWhitelist::getStatus, status)
                        .orderByDesc(SysIpWhitelist::getId)
        ).stream().map(this::toVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(SysIpWhitelistSaveReq req) {
        String ip = req.getIpAddress().trim();
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        String remark = req.getRemark() == null ? "" : req.getRemark().trim();

        if (req.getId() != null && req.getId() > 0) {
            SysIpWhitelist existing = ipWhitelistMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "白名单记录不存在");
            }
            existing.setIpAddress(ip);
            existing.setRemark(remark);
            existing.setStatus(status);
            try {
                ipWhitelistMapper.updateById(existing);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "该IP地址已在白名单中");
            }
            return existing.getId();
        }

        SysIpWhitelist entity = new SysIpWhitelist();
        entity.setIpAddress(ip);
        entity.setRemark(remark);
        entity.setStatus(status);
        entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        try {
            ipWhitelistMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该IP地址已在白名单中");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        SysIpWhitelist existing = ipWhitelistMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "白名单记录不存在");
        }
        ipWhitelistMapper.deleteById(id);
    }

    /**
     * 校验管理端请求 IP 是否允许访问：
     * 当存在 status=1 的启用白名单记录时，仅放行命中记录的 IP；
     * 若表内无任何启用记录，默认放行以避免首次开箱锁死。
     */
    public boolean isAdminIpAllowed(String clientIp) {
        List<SysIpWhitelist> enabledList = ipWhitelistMapper.selectList(
                new LambdaQueryWrapper<SysIpWhitelist>()
                        .eq(SysIpWhitelist::getStatus, 1)
        );
        if (enabledList.isEmpty()) {
            return true;
        }
        if (!StringUtils.hasText(clientIp)) {
            return false;
        }
        String normalizedClient = normalizeLocalIp(clientIp.trim());
        for (SysIpWhitelist item : enabledList) {
            if (!StringUtils.hasText(item.getIpAddress())) {
                continue;
            }
            String allowed = normalizeLocalIp(item.getIpAddress().trim());
            if ("*".equals(allowed) || allowed.equalsIgnoreCase(normalizedClient)) {
                return true;
            }
        }
        return false;
    }

    private String normalizeLocalIp(String ip) {
        return "0:0:0:0:0:0:0:1".equals(ip) || "::1".equals(ip) ? "127.0.0.1" : ip;
    }

    private SysIpWhitelistVO toVO(SysIpWhitelist e) {
        SysIpWhitelistVO vo = new SysIpWhitelistVO();
        vo.setId(e.getId());
        vo.setIpAddress(e.getIpAddress());
        vo.setRemark(e.getRemark());
        vo.setStatus(e.getStatus());
        vo.setCreatedAt(e.getCreatedAt());
        return vo;
    }
}
