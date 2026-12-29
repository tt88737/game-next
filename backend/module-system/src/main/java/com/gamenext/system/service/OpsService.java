package com.gamenext.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.OpsWorkOrderConfig;
import com.gamenext.system.entity.SysNotice;
import com.gamenext.system.entity.SysSiteMessage;
import com.gamenext.system.entity.SysWorkOrder;
import com.gamenext.system.mapper.OpsWorkOrderConfigMapper;
import com.gamenext.system.mapper.SysNoticeMapper;
import com.gamenext.system.mapper.SysSiteMessageMapper;
import com.gamenext.system.mapper.SysWorkOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OpsService {

    private final SysNoticeMapper noticeMapper;
    private final SysSiteMessageMapper messageMapper;
    private final SysWorkOrderMapper workOrderMapper;
    private final OpsWorkOrderConfigMapper workOrderConfigMapper;
    private final MemberQueryApi memberQueryApi;

    // ========== 公告 ==========

    public PageResult<SysNotice> adminPageNotices(PageQuery query, Integer status, String title) {
        LambdaQueryWrapper<SysNotice> wrapper = new LambdaQueryWrapper<SysNotice>()
                .eq(status != null, SysNotice::getStatus, status)
                .like(StringUtils.hasText(title), SysNotice::getTitle, title != null ? title.trim() : null)
                .orderByAsc(SysNotice::getSortOrder)
                .orderByDesc(SysNotice::getId);
        Page<SysNotice> page = noticeMapper.selectPage(new Page<>(query.getPageNo(), query.getPageSize()), wrapper);
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createNotice(NoticeCreateReq req) {
        String noticeType = normalizeNoticeType(req.getNoticeType());
        SysNotice notice = new SysNotice();
        notice.setTitle(req.getTitle().trim());
        notice.setContent(req.getContent().trim());
        notice.setStatus(req.getStatus() != null ? req.getStatus() : 1);
        notice.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 0);
        notice.setNoticeType(noticeType);
        notice.setImageUrl(StringUtils.hasText(req.getImageUrl()) ? req.getImageUrl().trim() : null);
        notice.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        noticeMapper.insert(notice);
        return notice.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateNotice(Long id, NoticeCreateReq req) {
        SysNotice notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        String noticeType = normalizeNoticeType(req.getNoticeType());
        notice.setTitle(req.getTitle().trim());
        notice.setContent(req.getContent().trim());
        notice.setNoticeType(noticeType);
        notice.setImageUrl(StringUtils.hasText(req.getImageUrl()) ? req.getImageUrl().trim() : null);
        if (req.getStatus() != null) {
            notice.setStatus(req.getStatus());
        }
        if (req.getSortOrder() != null) {
            notice.setSortOrder(req.getSortOrder());
        }
        noticeMapper.updateById(notice);
    }

    private String normalizeNoticeType(String rawNoticeType) {
        String noticeType = StringUtils.hasText(rawNoticeType) ? rawNoticeType.trim().toUpperCase() : "NORMAL";
        if (!Set.of("NORMAL", "POPUP_IMAGE", "MARQUEE").contains(noticeType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "公告类型仅支持 NORMAL / POPUP_IMAGE / MARQUEE");
        }
        return noticeType;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateNoticeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "公告状态仅支持 0 或 1");
        }
        SysNotice notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "公告不存在");
        }
        notice.setStatus(status);
        noticeMapper.updateById(notice);
    }

    public List<SysNotice> listPublicNotices() {
        return noticeMapper.selectList(new LambdaQueryWrapper<SysNotice>()
                .eq(SysNotice::getStatus, 1)
                .orderByAsc(SysNotice::getSortOrder)
                .orderByDesc(SysNotice::getId));
    }

    // ========== 站内信 ==========

    public PageResult<SiteMessageVO> adminPageMessages(PageQuery query, String account, String title) {
        List<Long> matchedUserIds = null;
        if (StringUtils.hasText(account)) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(account.trim());
            if (matchedUserIds.isEmpty()) {
                return PageResult.of(List.of(), 0, query.getPageNo(), query.getPageSize());
            }
        }
        LambdaQueryWrapper<SysSiteMessage> wrapper = new LambdaQueryWrapper<SysSiteMessage>()
                .in(matchedUserIds != null, SysSiteMessage::getUserId, matchedUserIds)
                .like(StringUtils.hasText(title), SysSiteMessage::getTitle, title != null ? title.trim() : null)
                .orderByDesc(SysSiteMessage::getId);
        Page<SysSiteMessage> page = messageMapper.selectPage(new Page<>(query.getPageNo(), query.getPageSize()), wrapper);
        return toMessagePageResult(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long sendMessage(MessageSendReq req) {
        Long targetUserId = 0L;
        if (StringUtils.hasText(req.getAccount())) {
            String targetAccount = req.getAccount().trim();
            List<Long> candidateIds = memberQueryApi.findUserIdsByAccountLike(targetAccount);
            Long memberId = null;
            if (!candidateIds.isEmpty()) {
                Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(candidateIds);
                memberId = memberMap.values().stream()
                        .filter(m -> targetAccount.equals(m.getAccount()))
                        .map(MemberBriefDTO::getId)
                        .findFirst()
                        .orElse(null);
            }
            if (memberId == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "目标会员账号不存在: " + targetAccount);
            }
            targetUserId = memberId;
        } else if (req.getUserId() != null && req.getUserId() > 0) {
            memberQueryApi.getRequiredActiveMember(req.getUserId());
            targetUserId = req.getUserId();
        }

        SysSiteMessage msg = new SysSiteMessage();
        msg.setUserId(targetUserId);
        msg.setTitle(req.getTitle().trim());
        msg.setContent(req.getContent().trim());
        msg.setIsRead(0);
        msg.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        messageMapper.insert(msg);
        return msg.getId();
    }

    public PageResult<SiteMessageVO> h5PageMessages(PageQuery query) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        LambdaQueryWrapper<SysSiteMessage> wrapper = new LambdaQueryWrapper<SysSiteMessage>()
                .in(SysSiteMessage::getUserId, Arrays.asList(0L, currentUserId))
                .orderByDesc(SysSiteMessage::getId);
        Page<SysSiteMessage> page = messageMapper.selectPage(new Page<>(query.getPageNo(), query.getPageSize()), wrapper);
        return toMessagePageResult(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markMessageRead(Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        SysSiteMessage msg = messageMapper.selectById(id);
        if (msg == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "站内信不存在");
        }
        if (msg.getUserId() != 0L && !msg.getUserId().equals(currentUserId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作他人站内信");
        }
        if (msg.getIsRead() == null || msg.getIsRead() == 0) {
            msg.setIsRead(1);
            messageMapper.updateById(msg);
        }
    }

    // ========== 工单客服 ==========

    public PageResult<WorkOrderVO> adminPageWorkOrders(PageQuery query, Integer status, String orderNo, String account) {
        List<Long> matchedUserIds = null;
        if (StringUtils.hasText(account)) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(account.trim());
            if (matchedUserIds.isEmpty()) {
                return PageResult.of(List.of(), 0, query.getPageNo(), query.getPageSize());
            }
        }
        LambdaQueryWrapper<SysWorkOrder> wrapper = new LambdaQueryWrapper<SysWorkOrder>()
                .eq(status != null, SysWorkOrder::getStatus, status)
                .like(StringUtils.hasText(orderNo), SysWorkOrder::getOrderNo, orderNo != null ? orderNo.trim() : null)
                .in(matchedUserIds != null, SysWorkOrder::getUserId, matchedUserIds)
                .orderByAsc(SysWorkOrder::getStatus)
                .orderByDesc(SysWorkOrder::getId);
        Page<SysWorkOrder> page = workOrderMapper.selectPage(new Page<>(query.getPageNo(), query.getPageSize()), wrapper);
        return toWorkOrderPageResult(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public void replyWorkOrder(Long id, WorkOrderReplyReq req) {
        String replyBy = SecurityUtils.getCurrentAccount();
        int updated = workOrderMapper.replyIfPending(
                id, req.getReplyContent().trim(), replyBy, LocalDateTime.now(ZoneOffset.UTC));
        if (updated == 0) {
            SysWorkOrder existing = workOrderMapper.selectById(id);
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
            }
            throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "该工单已回复，请勿重复处理");
        }
    }

    public PageResult<WorkOrderVO> h5PageWorkOrders(PageQuery query) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        LambdaQueryWrapper<SysWorkOrder> wrapper = new LambdaQueryWrapper<SysWorkOrder>()
                .eq(SysWorkOrder::getUserId, currentUserId)
                .orderByDesc(SysWorkOrder::getId);
        Page<SysWorkOrder> page = workOrderMapper.selectPage(new Page<>(query.getPageNo(), query.getPageSize()), wrapper);
        return toWorkOrderPageResult(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public WorkOrderVO createWorkOrder(WorkOrderCreateReq req) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String categoryCode = StringUtils.hasText(req.getCategoryCode())
                ? req.getCategoryCode().trim().toUpperCase()
                : "GENERAL";
        OpsWorkOrderConfig config = workOrderConfigMapper.selectOne(
                new LambdaQueryWrapper<OpsWorkOrderConfig>()
                        .eq(OpsWorkOrderConfig::getCategoryCode, categoryCode)
                        .eq(OpsWorkOrderConfig::getStatus, 1)
                        .last("LIMIT 1")
        );

        SysWorkOrder wo = new SysWorkOrder();
        wo.setOrderNo(generateOrderNo());
        wo.setUserId(currentUserId);
        wo.setCategory(req.getCategory().trim());
        wo.setCategoryCode(categoryCode);
        wo.setContent(req.getContent().trim());
        wo.setStatus(0);
        if (config != null) {
            if (config.getSlaMinutes() != null && config.getSlaMinutes() > 0) {
                wo.setSlaDeadline(now.plusMinutes(config.getSlaMinutes()));
            }
            if (StringUtils.hasText(config.getAutoReply())) {
                wo.setReplyContent(config.getAutoReply().trim());
                wo.setReplyBy("SYSTEM");
                wo.setReplyTime(now);
            }
        }
        wo.setCreateTime(now);
        workOrderMapper.insert(wo);
        return toWorkOrderVO(wo, Map.of());
    }

    public WorkOrderVO getH5WorkOrderDetail(Long id) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        SysWorkOrder wo = workOrderMapper.selectById(id);
        if (wo == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        if (!wo.getUserId().equals(currentUserId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看他人工单");
        }
        return toWorkOrderVO(wo, Map.of());
    }

    private PageResult<SiteMessageVO> toMessagePageResult(Page<SysSiteMessage> page) {
        List<SysSiteMessage> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Set<Long> userIds = records.stream()
                .map(SysSiteMessage::getUserId)
                .filter(uid -> uid != null && uid > 0)
                .collect(Collectors.toSet());
        Map<Long, MemberBriefDTO> memberMap = userIds.isEmpty() ? Map.of() : memberQueryApi.batchGetMembers(userIds);
        List<SiteMessageVO> vos = records.stream().map(m -> {
            SiteMessageVO vo = new SiteMessageVO();
            vo.setId(m.getId());
            vo.setUserId(m.getUserId());
            if (m.getUserId() == 0L) {
                vo.setAccount("全员");
            } else {
                MemberBriefDTO member = memberMap.get(m.getUserId());
                vo.setAccount(member != null ? member.getAccount() : "");
            }
            vo.setTitle(m.getTitle());
            vo.setContent(m.getContent());
            vo.setIsRead(m.getIsRead());
            vo.setCreateTime(m.getCreateTime());
            return vo;
        }).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private PageResult<WorkOrderVO> toWorkOrderPageResult(Page<SysWorkOrder> page) {
        List<SysWorkOrder> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }
        Set<Long> userIds = records.stream().map(SysWorkOrder::getUserId).collect(Collectors.toSet());
        Map<Long, MemberBriefDTO> memberMap = memberQueryApi.batchGetMembers(userIds);
        List<WorkOrderVO> vos = records.stream().map(wo -> toWorkOrderVO(wo, memberMap)).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private WorkOrderVO toWorkOrderVO(SysWorkOrder wo, Map<Long, MemberBriefDTO> memberMap) {
        WorkOrderVO vo = new WorkOrderVO();
        vo.setId(wo.getId());
        vo.setOrderNo(wo.getOrderNo());
        vo.setUserId(wo.getUserId());
        MemberBriefDTO member = memberMap.get(wo.getUserId());
        vo.setAccount(member != null ? member.getAccount() : "");
        vo.setCategory(wo.getCategory());
        vo.setCategoryCode(wo.getCategoryCode());
        vo.setContent(wo.getContent());
        vo.setReplyContent(wo.getReplyContent());
        vo.setStatus(wo.getStatus());
        vo.setReplyBy(wo.getReplyBy());
        vo.setReplyTime(wo.getReplyTime());
        vo.setSlaDeadline(wo.getSlaDeadline());
        vo.setCreateTime(wo.getCreateTime());
        return vo;
    }

    private String generateOrderNo() {
        return "WO" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(1000, 9999);
    }
}
