package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.system.dto.H5CustomerServiceVO;
import com.gamenext.system.dto.OpsCustomerServiceSaveReq;
import com.gamenext.system.entity.OpsCustomerService;
import com.gamenext.system.mapper.OpsCustomerServiceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OpsCustomerServiceService {

    private final OpsCustomerServiceMapper opsCustomerServiceMapper;

    public List<OpsCustomerService> listAll(String groupName, String channelType, Integer status) {
        return opsCustomerServiceMapper.selectList(
                new LambdaQueryWrapper<OpsCustomerService>()
                        .like(StringUtils.hasText(groupName), OpsCustomerService::getGroupName,
                                StringUtils.hasText(groupName) ? groupName.trim() : null)
                        .eq(StringUtils.hasText(channelType), OpsCustomerService::getChannelType,
                                StringUtils.hasText(channelType) ? channelType.trim().toUpperCase() : null)
                        .eq(status != null, OpsCustomerService::getStatus, status)
                        .orderByAsc(OpsCustomerService::getSortOrder)
                        .orderByAsc(OpsCustomerService::getId)
        );
    }

    public List<H5CustomerServiceVO> listEnabledForH5() {
        return opsCustomerServiceMapper.selectList(
                        new LambdaQueryWrapper<OpsCustomerService>()
                                .eq(OpsCustomerService::getStatus, 1)
                                .orderByAsc(OpsCustomerService::getSortOrder)
                                .orderByAsc(OpsCustomerService::getId)
                ).stream()
                .map(cs -> new H5CustomerServiceVO(
                        cs.getId(),
                        cs.getGroupName(),
                        cs.getServiceName(),
                        cs.getChannelType(),
                        cs.getContactUrl()
                ))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long save(OpsCustomerServiceSaveReq req) {
        if (req.getId() != null) {
            OpsCustomerService existing = opsCustomerServiceMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "客服配置不存在");
            }
            existing.setGroupName(req.getGroupName().trim());
            existing.setServiceName(req.getServiceName().trim());
            existing.setChannelType(req.getChannelType().trim().toUpperCase());
            existing.setContactUrl(req.getContactUrl().trim());
            existing.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 1);
            existing.setStatus(req.getStatus() != null ? req.getStatus() : 1);
            opsCustomerServiceMapper.updateById(existing);
            return existing.getId();
        }

        OpsCustomerService cs = new OpsCustomerService();
        cs.setGroupName(req.getGroupName().trim());
        cs.setServiceName(req.getServiceName().trim());
        cs.setChannelType(req.getChannelType().trim().toUpperCase());
        cs.setContactUrl(req.getContactUrl().trim());
        cs.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 1);
        cs.setStatus(req.getStatus() != null ? req.getStatus() : 1);
        cs.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        opsCustomerServiceMapper.insert(cs);
        return cs.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        OpsCustomerService existing = opsCustomerServiceMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "客服配置不存在");
        }
        opsCustomerServiceMapper.deleteById(id);
    }
}
