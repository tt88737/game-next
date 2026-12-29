package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.gamenext.common.api.NotifySendApi;
import com.gamenext.common.api.NotifySendResult;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.system.dto.NotifyChannelSaveReq;
import com.gamenext.system.dto.NotifyChannelTestReq;
import com.gamenext.system.entity.SysNotifyChannel;
import com.gamenext.system.entity.SysNotifyLog;
import com.gamenext.system.mapper.SysNotifyChannelMapper;
import com.gamenext.system.mapper.SysNotifyLogMapper;
import com.gamenext.system.notify.NotifyChannelProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SysNotifyChannelService implements NotifySendApi {

    private static final Set<String> SECRET_KEYS = Set.of(
            "accessKeySecret", "authToken", "password", "botToken", "apiKey", "secret", "appSecret"
    );

    private final SysNotifyChannelMapper notifyChannelMapper;
    private final SysNotifyLogMapper notifyLogMapper;
    private final List<NotifyChannelProvider> providers;
    private final ObjectMapper objectMapper;

    public List<SysNotifyChannel> listAll() {
        List<SysNotifyChannel> list = notifyChannelMapper.selectList(
                new LambdaQueryWrapper<SysNotifyChannel>().orderByAsc(SysNotifyChannel::getId)
        );
        for (SysNotifyChannel channel : list) {
            channel.setEndpointConfig(maskEndpointConfig(channel.getEndpointConfig()));
        }
        return list;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveChannel(NotifyChannelSaveReq req) {
        String channelType = req.getChannelType().trim().toUpperCase();
        String channelName = req.getChannelName().trim();
        String endpointConfig = req.getEndpointConfig().trim();
        int status = req.getStatus() != null && req.getStatus() == 0 ? 0 : 1;
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        if (req.getId() != null && req.getId() > 0) {
            SysNotifyChannel existing = notifyChannelMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "消息通道不存在");
            }
            endpointConfig = mergeUnchangedSecrets(existing.getEndpointConfig(), endpointConfig);
            existing.setChannelType(channelType);
            existing.setChannelName(channelName);
            existing.setEndpointConfig(endpointConfig);
            existing.setStatus(status);
            existing.setUpdatedAt(now);
            notifyChannelMapper.updateById(existing);
            return existing.getId();
        }

        SysNotifyChannel entity = new SysNotifyChannel();
        entity.setChannelType(channelType);
        entity.setChannelName(channelName);
        entity.setEndpointConfig(endpointConfig);
        entity.setStatus(status);
        entity.setUpdatedAt(now);
        notifyChannelMapper.insert(entity);
        return entity.getId();
    }

    public SysNotifyLog testSend(NotifyChannelTestReq req) {
        String channelType = req.getChannelType().trim().toUpperCase();
        SysNotifyChannel activeChannel = findActiveChannel(channelType);
        if (activeChannel == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "消息通道不存在或未启用");
        }
        return dispatchAndLog(activeChannel, channelType, req.getTarget().trim(), req.getContent().trim(), "TEST");
    }

    @Override
    public NotifySendResult send(String channelType, String target, String content, String bizType) {
        String normalizedType = StringUtils.hasText(channelType) ? channelType.trim().toUpperCase() : "";
        String normalizedBiz = StringUtils.hasText(bizType) ? bizType.trim().toUpperCase() : "GENERAL";
        String safeTarget = target == null ? "" : target.trim();
        String safeContent = content == null ? "" : content.trim();

        SysNotifyChannel activeChannel = findActiveChannel(normalizedType);
        if (activeChannel == null) {
            NotifySendResult failResult = NotifySendResult.fail("消息通道不存在或未启用");
            insertLog(null, normalizedType, normalizedBiz, safeTarget, safeContent, failResult);
            return failResult;
        }

        SysNotifyLog logEntry = dispatchAndLog(activeChannel, normalizedType, safeTarget, safeContent, normalizedBiz);
        boolean ok = "SUCCESS".equals(logEntry.getSendStatus()) || "MOCK_SUCCESS".equals(logEntry.getSendStatus());
        return new NotifySendResult(ok, logEntry.getSendStatus(), logEntry.getProviderMsgId(), logEntry.getErrorMsg());
    }

    public PageResult<SysNotifyLog> pageLogs(long pageNo, long pageSize, String channelType, String target) {
        long safePage = Math.max(1, pageNo);
        long safeSize = Math.min(Math.max(1, pageSize), PageQuery.MAX_PAGE_SIZE);
        Page<SysNotifyLog> page = notifyLogMapper.selectPage(
                new Page<>(safePage, safeSize),
                new LambdaQueryWrapper<SysNotifyLog>()
                        .eq(StringUtils.hasText(channelType), SysNotifyLog::getChannelType,
                                channelType == null ? null : channelType.trim().toUpperCase())
                        .like(StringUtils.hasText(target), SysNotifyLog::getTarget,
                                target == null ? null : target.trim())
                        .orderByDesc(SysNotifyLog::getId)
        );
        return PageResult.of(page);
    }

    private SysNotifyChannel findActiveChannel(String channelType) {
        return notifyChannelMapper.selectOne(
                new LambdaQueryWrapper<SysNotifyChannel>()
                        .eq(SysNotifyChannel::getChannelType, channelType)
                        .eq(SysNotifyChannel::getStatus, 1)
                        .last("LIMIT 1")
        );
    }

    private SysNotifyLog dispatchAndLog(SysNotifyChannel channel, String channelType,
                                        String target, String content, String bizType) {
        NotifyChannelProvider matchedProvider = providers.stream()
                .filter(p -> p.supportedChannelType().equalsIgnoreCase(channelType))
                .findFirst()
                .orElse(null);

        NotifySendResult result;
        if (matchedProvider == null) {
            result = NotifySendResult.mockOk();
        } else {
            try {
                JsonNode configNode = objectMapper.readTree(channel.getEndpointConfig());
                result = matchedProvider.send(channel, configNode, target, content);
            } catch (Exception ex) {
                log.warn("Failed to parse endpointConfig for channelId={}: {}", channel.getId(), ex.getMessage());
                result = NotifySendResult.fail("通道配置 JSON 解析失败: " + ex.getMessage());
            }
        }
        return insertLog(channel.getId(), channelType, bizType, target, content, result);
    }

    private SysNotifyLog insertLog(Long channelId, String channelType, String bizType,
                                   String target, String content, NotifySendResult result) {
        SysNotifyLog logEntry = new SysNotifyLog();
        logEntry.setChannelId(channelId);
        logEntry.setChannelType(channelType);
        logEntry.setBizType(bizType);
        logEntry.setTarget(target);
        logEntry.setContent(content);
        logEntry.setSendStatus(result.getSendStatus());
        logEntry.setProviderMsgId(result.getProviderMsgId());
        logEntry.setErrorMsg(result.getErrorMsg());
        logEntry.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        notifyLogMapper.insert(logEntry);
        return logEntry;
    }

    private String maskEndpointConfig(String rawJson) {
        if (!StringUtils.hasText(rawJson)) {
            return rawJson;
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            if (!root.isObject()) {
                return rawJson;
            }
            ObjectNode obj = (ObjectNode) root;
            for (String key : SECRET_KEYS) {
                JsonNode val = obj.get(key);
                if (val != null && val.isTextual() && StringUtils.hasText(val.asText())) {
                    obj.put(key, maskSecret(val.asText()));
                }
            }
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return rawJson;
        }
    }

    private String mergeUnchangedSecrets(String existingJson, String incomingJson) {
        if (!StringUtils.hasText(existingJson) || !StringUtils.hasText(incomingJson)) {
            return incomingJson;
        }
        try {
            JsonNode existingNode = objectMapper.readTree(existingJson);
            JsonNode incomingNode = objectMapper.readTree(incomingJson);
            if (!existingNode.isObject() || !incomingNode.isObject()) {
                return incomingJson;
            }
            ObjectNode incomingObj = (ObjectNode) incomingNode;
            for (String key : SECRET_KEYS) {
                JsonNode inVal = incomingObj.get(key);
                JsonNode oldVal = existingNode.get(key);
                if (inVal != null && inVal.isTextual() && isMaskedValue(inVal.asText())
                        && oldVal != null && oldVal.isTextual() && StringUtils.hasText(oldVal.asText())) {
                    incomingObj.put(key, oldVal.asText());
                }
            }
            return objectMapper.writeValueAsString(incomingObj);
        } catch (Exception ex) {
            return incomingJson;
        }
    }

    private static String maskSecret(String secret) {
        String s = secret.trim();
        if (s.length() <= 6) {
            return "******";
        }
        return s.substring(0, 2) + "****" + s.substring(s.length() - 2);
    }

    private static boolean isMaskedValue(String val) {
        String s = val.trim();
        return "******".equals(s) || s.contains("****");
    }
}
