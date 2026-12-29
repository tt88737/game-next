package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.activity.dto.ActGiftCodeVO;
import com.gamenext.activity.dto.GiftCodeCreateReq;
import com.gamenext.activity.entity.ActGiftClaim;
import com.gamenext.activity.entity.ActGiftCode;
import com.gamenext.activity.mapper.ActGiftClaimMapper;
import com.gamenext.activity.mapper.ActGiftCodeMapper;
import com.gamenext.common.api.AgentGiftCodeApi;
import com.gamenext.common.api.AgentGiftCodeDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GiftCodeService implements AgentGiftCodeApi {

    private final ActGiftCodeMapper giftCodeMapper;
    private final ActGiftClaimMapper giftClaimMapper;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;

    public PageResult<ActGiftCodeVO> pageAdminGiftCodes(PageQuery query, String code, String batchNo, Integer status) {
        Page<ActGiftCode> page = giftCodeMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<ActGiftCode>()
                        .like(StringUtils.hasText(code), ActGiftCode::getCode, code == null ? null : code.trim().toUpperCase(Locale.ROOT))
                        .like(StringUtils.hasText(batchNo), ActGiftCode::getBatchNo, batchNo == null ? null : batchNo.trim())
                        .eq(status != null, ActGiftCode::getStatus, status)
                        .orderByDesc(ActGiftCode::getId)
        );
        List<ActGiftCodeVO> vos = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ActGiftCodeVO> createGiftCodes(GiftCodeCreateReq req) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (req.getExpireTime().isBefore(now)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "过期时间不能早于当前时间");
        }
        String batchNo = StringUtils.hasText(req.getBatchNo())
                ? req.getBatchNo().trim()
                : ActivityNoGenerator.nextNo("BATCH");
        int status = req.getStatus() == null ? 1 : req.getStatus();

        int count = (req.getBatchCount() != null && req.getBatchCount() > 1 && !StringUtils.hasText(req.getCode()))
                ? Math.min(req.getBatchCount(), 100)
                : 1;

        List<ActGiftCodeVO> created = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String rawCode = StringUtils.hasText(req.getCode())
                    ? req.getCode().trim().toUpperCase(Locale.ROOT)
                    : "GN" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);

            ActGiftCode entity = new ActGiftCode();
            entity.setBatchNo(batchNo);
            entity.setCode(rawCode);
            entity.setTitle(req.getTitle().trim());
            entity.setRewardAmount(req.getRewardAmount());
            entity.setTotalCount(req.getTotalCount());
            entity.setRemainingCount(req.getTotalCount());
            entity.setExpireTime(req.getExpireTime());
            entity.setStatus(status);
            entity.setCreatorUserId(0L);
            entity.setCreateTime(now);
            try {
                giftCodeMapper.insert(entity);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.DUPLICATE_DATA, "口令兑换码已存在: " + rawCode);
            }
            created.add(toVO(entity));
        }
        return created;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateGiftCodeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态仅支持 0(停用) 或 1(启用)");
        }
        ActGiftCode entity = giftCodeMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "口令红包不存在");
        }
        entity.setStatus(status);
        giftCodeMapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> redeemGiftCode(String rawCode) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.checkNotBlacklisted(userId, "ACTIVITY", "您已被限制参与活动领奖");
        if (!StringUtils.hasText(rawCode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请输入口令兑换码");
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT);
        ActGiftCode giftCode = giftCodeMapper.selectOne(
                new LambdaQueryWrapper<ActGiftCode>().eq(ActGiftCode::getCode, code)
        );
        if (giftCode == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "口令兑换码不存在");
        }
        if (giftCode.getStatus() == null || giftCode.getStatus() != 1) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该口令红包已停用");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (giftCode.getExpireTime() != null && giftCode.getExpireTime().isBefore(now)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该口令红包已过期");
        }

        // 先校验/插入唯一防重记录，再原子扣减库存（同一事务内，任一失败全部回滚）
        String orderNo = ActivityNoGenerator.nextNo("GFT");
        ActGiftClaim claim = new ActGiftClaim();
        claim.setCodeId(giftCode.getId());
        claim.setCode(giftCode.getCode());
        claim.setUserId(userId);
        claim.setRewardAmount(giftCode.getRewardAmount());
        claim.setOrderNo(orderNo);
        claim.setCreateTime(now);
        try {
            giftClaimMapper.insert(claim);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "您已领取过该口令红包");
        }

        int updated = giftCodeMapper.decrementRemainingIfAvailable(giftCode.getId(), now);
        if (updated == 0) {
            throw new BizException(ErrorCode.BIZ_ERROR, "口令红包已被抢光或已失效");
        }

        walletMutationApi.creditBonus(
                userId,
                "ACT_GIFT_CODE",
                orderNo,
                giftCode.getRewardAmount(),
                BigDecimal.ONE,
                "口令红包兑换：" + giftCode.getCode()
        );

        return Map.of(
                "code", giftCode.getCode(),
                "title", giftCode.getTitle(),
                "rewardAmount", giftCode.getRewardAmount(),
                "orderNo", orderNo
        );
    }

    @Override
    public List<AgentGiftCodeDTO> listAgentGiftCodes(Long creatorUserId) {
        return giftCodeMapper.selectList(
                new LambdaQueryWrapper<ActGiftCode>()
                        .eq(ActGiftCode::getCreatorUserId, creatorUserId)
                        .orderByDesc(ActGiftCode::getId)
        ).stream().map(this::toAgentDTO).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AgentGiftCodeDTO createAgentGiftCode(Long creatorUserId, BigDecimal totalAmount, Integer maxCount) {
        if (creatorUserId == null || creatorUserId <= 0) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "总金额必须大于 0");
        }
        if (maxCount == null || maxCount < 1) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最大领取人数至少为 1");
        }
        BigDecimal scaledTotal = totalAmount.setScale(4, java.math.RoundingMode.HALF_UP);
        BigDecimal rewardAmount = scaledTotal.divide(BigDecimal.valueOf(maxCount), 4, java.math.RoundingMode.DOWN);
        if (rewardAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单个礼包金额不能为 0");
        }

        String batchNo = ActivityNoGenerator.nextNo("AGCODE");
        String code = "AG" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        walletMutationApi.deductBalance(
                creatorUserId,
                "AGENT_GIFT_CODE",
                batchNo,
                scaledTotal,
                "代理自建礼包码：" + code
        );

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ActGiftCode entity = new ActGiftCode();
        entity.setBatchNo(batchNo);
        entity.setCode(code);
        entity.setTitle("代理专属礼包码");
        entity.setRewardAmount(rewardAmount);
        entity.setTotalCount(maxCount);
        entity.setRemainingCount(maxCount);
        entity.setExpireTime(now.plusDays(30));
        entity.setStatus(1);
        entity.setCreatorUserId(creatorUserId);
        entity.setCreateTime(now);
        giftCodeMapper.insert(entity);
        return toAgentDTO(entity);
    }

    private AgentGiftCodeDTO toAgentDTO(ActGiftCode e) {
        return new AgentGiftCodeDTO(
                e.getId(),
                e.getBatchNo(),
                e.getCode(),
                e.getTitle(),
                e.getRewardAmount(),
                e.getTotalCount(),
                e.getRemainingCount(),
                e.getStatus(),
                e.getExpireTime(),
                e.getCreateTime()
        );
    }

    private ActGiftCodeVO toVO(ActGiftCode e) {
        ActGiftCodeVO vo = new ActGiftCodeVO();
        vo.setId(e.getId());
        vo.setBatchNo(e.getBatchNo());
        vo.setCode(e.getCode());
        vo.setTitle(e.getTitle());
        vo.setRewardAmount(e.getRewardAmount());
        vo.setTotalCount(e.getTotalCount());
        vo.setRemainingCount(e.getRemainingCount());
        vo.setExpireTime(e.getExpireTime());
        vo.setStatus(e.getStatus());
        vo.setCreateTime(e.getCreateTime());
        return vo;
    }
}
