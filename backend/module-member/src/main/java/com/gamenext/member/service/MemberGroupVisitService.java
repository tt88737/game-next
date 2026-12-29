package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.MemberGroupSaveReq;
import com.gamenext.member.dto.MemberReturnVisitCreateReq;
import com.gamenext.member.entity.MemberGroup;
import com.gamenext.member.entity.MemberReturnVisit;
import com.gamenext.member.entity.MemberUser;
import com.gamenext.member.mapper.MemberGroupMapper;
import com.gamenext.member.mapper.MemberReturnVisitMapper;
import com.gamenext.member.mapper.MemberUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MemberGroupVisitService {

    private final MemberGroupMapper memberGroupMapper;
    private final MemberReturnVisitMapper memberReturnVisitMapper;
    private final MemberUserMapper memberUserMapper;

    public List<MemberGroup> listGroups() {
        return memberGroupMapper.selectList(
                new LambdaQueryWrapper<MemberGroup>()
                        .orderByAsc(MemberGroup::getSortOrder)
                        .orderByAsc(MemberGroup::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveGroup(MemberGroupSaveReq req) {
        String name = req.getGroupName().trim();
        Long dupCount = memberGroupMapper.selectCount(
                new LambdaQueryWrapper<MemberGroup>()
                        .eq(MemberGroup::getGroupName, name)
                        .ne(req.getId() != null, MemberGroup::getId, req.getId())
        );
        if (dupCount != null && dupCount > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "分组名称已存在: " + name);
        }

        if (req.getId() != null) {
            MemberGroup existing = memberGroupMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员分组不存在");
            }
            existing.setGroupName(name);
            existing.setRemark(req.getRemark() != null ? req.getRemark().trim() : "");
            existing.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 1);
            existing.setStatus(req.getStatus() != null ? req.getStatus() : 1);
            memberGroupMapper.updateById(existing);
            return existing.getId();
        }

        MemberGroup group = new MemberGroup();
        group.setGroupName(name);
        group.setRemark(req.getRemark() != null ? req.getRemark().trim() : "");
        group.setSortOrder(req.getSortOrder() != null ? req.getSortOrder() : 1);
        group.setStatus(req.getStatus() != null ? req.getStatus() : 1);
        group.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        memberGroupMapper.insert(group);
        return group.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteGroup(Long id) {
        MemberGroup existing = memberGroupMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员分组不存在");
        }
        Long boundUsers = memberUserMapper.selectCount(
                new LambdaQueryWrapper<MemberUser>().eq(MemberUser::getGroupId, id)
        );
        if (boundUsers != null && boundUsers > 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "已有会员绑定该分组，请先调整会员分组后再删除");
        }
        memberGroupMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignMemberGroup(Long userId, Long groupId) {
        MemberUser user = memberUserMapper.selectById(userId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        MemberGroup group = memberGroupMapper.selectById(groupId);
        if (group == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "目标分组不存在");
        }
        user.setGroupId(groupId);
        user.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberUserMapper.updateById(user);
    }

    public PageResult<MemberReturnVisit> pageVisits(String username, long pageNo, long pageSize) {
        long safePage = Math.max(1L, pageNo);
        long safeSize = Math.min(100L, Math.max(1L, pageSize));
        LambdaQueryWrapper<MemberReturnVisit> wrapper = new LambdaQueryWrapper<MemberReturnVisit>()
                .like(StringUtils.hasText(username), MemberReturnVisit::getUsername,
                        StringUtils.hasText(username) ? username.trim() : null)
                .orderByDesc(MemberReturnVisit::getId);
        Page<MemberReturnVisit> page = memberReturnVisitMapper.selectPage(new Page<>(safePage, safeSize), wrapper);
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createVisit(MemberReturnVisitCreateReq req) {
        MemberUser user = memberUserMapper.selectById(req.getUserId());
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员不存在");
        }
        MemberReturnVisit visit = new MemberReturnVisit();
        visit.setUserId(user.getId());
        visit.setUsername(user.getAccount());
        visit.setVisitResult(req.getVisitResult().trim());
        visit.setRemark(req.getRemark() != null ? req.getRemark().trim() : "");
        visit.setOperatorName(SecurityUtils.getCurrentAccount());
        visit.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        memberReturnVisitMapper.insert(visit);
        return visit.getId();
    }
}
