package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.finance.dto.BatchGrantDiscountReq;
import com.gamenext.finance.dto.BatchGrantDiscountResp;
import com.gamenext.finance.dto.DiscountGiftPageQuery;
import com.gamenext.finance.entity.FinanceDiscountGiftRecord;
import com.gamenext.finance.mapper.FinanceDiscountGiftRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminDiscountGiftService {

    public static final String BIZ_MANUAL_DISCOUNT = "MANUAL_DISCOUNT";

    private final FinanceDiscountGiftRecordMapper discountGiftRecordMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletMutationApi walletMutationApi;

    public PageResult<FinanceDiscountGiftRecord> pageDiscounts(DiscountGiftPageQuery query) {
        LambdaQueryWrapper<FinanceDiscountGiftRecord> wrapper = new LambdaQueryWrapper<FinanceDiscountGiftRecord>()
                .eq(StringUtils.hasText(query.getBatchNo()), FinanceDiscountGiftRecord::getBatchNo,
                        query.getBatchNo() == null ? null : query.getBatchNo().trim())
                .eq(query.getUserId() != null, FinanceDiscountGiftRecord::getUserId, query.getUserId())
                .like(StringUtils.hasText(query.getUsername()), FinanceDiscountGiftRecord::getUsername,
                        query.getUsername() == null ? null : query.getUsername().trim())
                .eq(StringUtils.hasText(query.getDiscountType()), FinanceDiscountGiftRecord::getDiscountType,
                        query.getDiscountType() == null ? null : query.getDiscountType().trim().toUpperCase())
                .orderByDesc(FinanceDiscountGiftRecord::getId);

        Page<FinanceDiscountGiftRecord> page = discountGiftRecordMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        return PageResult.of(page);
    }

    @Transactional(rollbackFor = Exception.class)
    public BatchGrantDiscountResp batchGrant(BatchGrantDiscountReq req) {
        if (req == null || req.getItems() == null || req.getItems().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "发放明细列表不能为空");
        }
        String discountType = StringUtils.hasText(req.getDiscountType())
                ? req.getDiscountType().trim().toUpperCase()
                : "MANUAL_BONUS";
        BigDecimal multiplier = req.getTurnoverMultiplier() != null
                ? req.getTurnoverMultiplier().setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
        if (multiplier.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "打码倍数不能为负数");
        }
        String baseRemark = StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : "后台批量优惠发放";

        String batchNo = FinanceNoGenerator.nextNo("DSC");
        String operator = resolveOperator();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        // 预批量查询所有指定了 userId 的会员
        List<Long> reqUserIds = req.getItems().stream()
                .map(BatchGrantDiscountReq.Item::getUserId)
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        Map<Long, MemberBriefDTO> userByIdMap = memberQueryApi.batchGetMembers(reqUserIds);

        int successCount = 0;
        List<BatchGrantDiscountResp.FailureItem> failures = new ArrayList<>();

        for (int i = 0; i < req.getItems().size(); i++) {
            BatchGrantDiscountReq.Item item = req.getItems().get(i);
            if (item == null) {
                failures.add(new BatchGrantDiscountResp.FailureItem(i, null, null, null, "明细项为空"));
                continue;
            }
            if (item.getAmount() == null || item.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
                failures.add(new BatchGrantDiscountResp.FailureItem(
                        i, item.getUserId(), item.getUsername(), item.getAmount(), "发放金额必须大于 0"));
                continue;
            }

            MemberBriefDTO member = null;
            if (item.getUserId() != null && item.getUserId() > 0) {
                member = userByIdMap.get(item.getUserId());
            }
            if (member == null && StringUtils.hasText(item.getUsername())) {
                member = memberQueryApi.findByAccount(item.getUsername().trim());
            }
            if (member == null) {
                failures.add(new BatchGrantDiscountResp.FailureItem(
                        i, item.getUserId(), item.getUsername(), item.getAmount(), "会员不存在"));
                continue;
            }

            BigDecimal scaledAmount = item.getAmount().setScale(4, RoundingMode.HALF_UP);
            BigDecimal requiredTurnover = scaledAmount.multiply(multiplier).setScale(4, RoundingMode.HALF_UP);
            String bizOrderNo = batchNo + "_" + (i + 1);

            walletMutationApi.creditBonus(
                    member.getId(),
                    BIZ_MANUAL_DISCOUNT,
                    bizOrderNo,
                    scaledAmount,
                    multiplier,
                    baseRemark
            );

            FinanceDiscountGiftRecord record = new FinanceDiscountGiftRecord();
            record.setBatchNo(batchNo);
            record.setUserId(member.getId());
            record.setUsername(member.getAccount());
            record.setDiscountType(discountType);
            record.setAmount(scaledAmount);
            record.setTurnoverMultiplier(multiplier);
            record.setRequiredTurnover(requiredTurnover);
            record.setOperatorName(operator);
            record.setRemark(baseRemark);
            record.setCreateTime(now);
            discountGiftRecordMapper.insert(record);

            successCount++;
        }

        return new BatchGrantDiscountResp(batchNo, successCount, failures.size(), failures);
    }

    private String resolveOperator() {
        try {
            return SecurityUtils.getCurrentAccount();
        } catch (Exception ignored) {
            return "admin";
        }
    }
}
