package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.finance.dto.SafeInfoVO;
import com.gamenext.finance.dto.SafeRecordPageQuery;
import com.gamenext.finance.dto.SafeRecordVO;
import com.gamenext.finance.dto.SafeTransferReq;
import com.gamenext.finance.entity.FinanceSafeAccount;
import com.gamenext.finance.entity.FinanceSafeRecord;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.mapper.FinanceSafeAccountMapper;
import com.gamenext.finance.mapper.FinanceSafeRecordMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class SafeService {

    public static final BigDecimal MIN_TRANSFER_IN = new BigDecimal("10.00");
    public static final BigDecimal DEFAULT_DAILY_INTEREST_RATE = new BigDecimal("0.001");
    public static final BigDecimal MIN_INTEREST = new BigDecimal("0.01");

    public static final String TYPE_TRANSFER_IN = "TRANSFER_IN";
    public static final String TYPE_TRANSFER_OUT = "TRANSFER_OUT";
    public static final String TYPE_INTEREST = "INTEREST";

    private final FinanceSafeAccountMapper safeAccountMapper;
    private final FinanceSafeRecordMapper safeRecordMapper;
    private final FinanceWalletMapper walletMapper;
    private final FinanceLedgerHelper ledgerHelper;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final TransactionTemplate transactionTemplate;

    private BigDecimal getDailyInterestRate() {
        BigDecimal rate = sysConfigQueryApi.getDecimal("safe_daily_rate", DEFAULT_DAILY_INTEREST_RATE);
        return (rate == null || rate.compareTo(BigDecimal.ZERO) <= 0) ? DEFAULT_DAILY_INTEREST_RATE : rate;
    }

    public SafeInfoVO getInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        FinanceSafeAccount safe = safeAccountMapper.selectById(userId);
        FinanceWallet wallet = walletMapper.selectById(userId);
        return new SafeInfoVO(
                userId,
                safe != null ? safe.getBalance() : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                safe != null ? safe.getTotalInterest() : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                wallet != null ? wallet.getBalance() : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP),
                getDailyInterestRate(),
                MIN_TRANSFER_IN,
                safe != null ? safe.getUpdateTime() : null
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void transferIn(SafeTransferReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        BigDecimal amount = req.getAmount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(MIN_TRANSFER_IN) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "保险箱转入金额最低为 10.00");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String bizNo = FinanceNoGenerator.nextNo("SFIN");

        int deducted = walletMapper.deductBalanceIfSufficient(userId, amount, now);
        if (deducted != 1) {
            if (walletMapper.selectById(userId) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
            }
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "主钱包可用余额不足");
        }

        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId, "SAFE_IN", bizNo, amount.negate(), "转入保险箱", now
        );

        ensureSafeAccountExists(userId, now);
        safeAccountMapper.addBalance(userId, amount, now);
        FinanceSafeAccount latestSafe = safeAccountMapper.selectById(userId);

        FinanceSafeRecord record = new FinanceSafeRecord();
        record.setBizNo(bizNo);
        record.setUserId(userId);
        record.setRecordType(TYPE_TRANSFER_IN);
        record.setAmount(amount);
        record.setBalanceAfter(latestSafe.getBalance());
        record.setRemark("主钱包转入保险箱");
        record.setCreateTime(now);
        safeRecordMapper.insert(record);
    }

    @Transactional(rollbackFor = Exception.class)
    public void transferOut(SafeTransferReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        BigDecimal amount = req.getAmount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "转出金额必须大于 0");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String bizNo = FinanceNoGenerator.nextNo("SFOUT");

        int deducted = safeAccountMapper.deductBalanceIfSufficient(userId, amount, now);
        if (deducted != 1) {
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "保险箱余额不足");
        }

        int added = walletMapper.addBalance(userId, amount, now);
        if (added != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }

        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId, "SAFE_OUT", bizNo, amount, "从保险箱转出", now
        );

        FinanceSafeAccount latestSafe = safeAccountMapper.selectById(userId);
        FinanceSafeRecord record = new FinanceSafeRecord();
        record.setBizNo(bizNo);
        record.setUserId(userId);
        record.setRecordType(TYPE_TRANSFER_OUT);
        record.setAmount(amount);
        record.setBalanceAfter(latestSafe.getBalance());
        record.setRemark("保险箱转出至主钱包");
        record.setCreateTime(now);
        safeRecordMapper.insert(record);
    }

    public PageResult<SafeRecordVO> pageH5Records(SafeRecordPageQuery query) {
        query.setUserId(SecurityUtils.getCurrentUserId());
        return pageRecordsInternal(query, false);
    }

    public PageResult<SafeRecordVO> pageAdminRecords(SafeRecordPageQuery query) {
        return pageRecordsInternal(query, true);
    }

    public Map<String, Object> settleDailyInterest() {
        List<FinanceSafeAccount> accounts = safeAccountMapper.selectList(
                new LambdaQueryWrapper<FinanceSafeAccount>()
                        .gt(FinanceSafeAccount::getBalance, BigDecimal.ZERO)
        );
        String todayStr = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.BASIC_ISO_DATE);
        BigDecimal dailyInterestRate = getDailyInterestRate();

        int settledCount = 0;
        BigDecimal totalInterest = BigDecimal.ZERO;

        for (FinanceSafeAccount account : accounts) {
            Long userId = account.getUserId();
            String bizNo = "SAFE_INTEREST_" + userId + "_" + todayStr;
            try {
                BigDecimal settledInterest = transactionTemplate.execute(status -> {
                    FinanceSafeAccount locked = safeAccountMapper.selectByIdForUpdate(userId);
                    if (locked == null || locked.getBalance() == null
                            || locked.getBalance().compareTo(BigDecimal.ZERO) <= 0) {
                        return BigDecimal.ZERO;
                    }
                    BigDecimal interest = locked.getBalance()
                            .multiply(dailyInterestRate)
                            .setScale(2, RoundingMode.DOWN);
                    if (interest.compareTo(MIN_INTEREST) < 0) {
                        return BigDecimal.ZERO;
                    }

                    LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                    FinanceSafeRecord record = new FinanceSafeRecord();
                    record.setBizNo(bizNo);
                    record.setUserId(userId);
                    record.setRecordType(TYPE_INTEREST);
                    record.setAmount(interest.setScale(4, RoundingMode.HALF_UP));
                    record.setBalanceAfter(locked.getBalance());
                    record.setRemark("保险箱日结利息(" + todayStr + ")");
                    record.setCreateTime(now);
                    safeRecordMapper.insert(record);

                    safeAccountMapper.addTotalInterest(userId, interest.setScale(4, RoundingMode.HALF_UP), now);
                    walletMutationApi.creditBonus(
                            userId,
                            "SAFE_INTEREST",
                            bizNo,
                            interest,
                            BigDecimal.ONE,
                            "保险箱日结利息"
                    );
                    return interest;
                });
                if (settledInterest != null && settledInterest.compareTo(BigDecimal.ZERO) > 0) {
                    settledCount++;
                    totalInterest = totalInterest.add(settledInterest);
                }
            } catch (DuplicateKeyException ignored) {
                // 当日已结息，幂等跳过
            }
        }
        return Map.of(
                "settledDate", todayStr,
                "settledCount", settledCount,
                "totalInterest", totalInterest.setScale(4, RoundingMode.HALF_UP)
        );
    }

    private void ensureSafeAccountExists(Long userId, LocalDateTime now) {
        if (safeAccountMapper.selectById(userId) != null) {
            return;
        }
        FinanceSafeAccount account = new FinanceSafeAccount();
        account.setUserId(userId);
        account.setBalance(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        account.setTotalInterest(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        account.setUpdateTime(now);
        try {
            safeAccountMapper.insert(account);
        } catch (DuplicateKeyException ignored) {
            // 并发初始化时忽略唯一冲突
        }
    }

    private PageResult<SafeRecordVO> pageRecordsInternal(SafeRecordPageQuery query, boolean withMemberAccount) {
        List<Long> matchedUserIds = null;
        if (withMemberAccount && StringUtils.hasText(query.getMemberAccount())) {
            matchedUserIds = memberQueryApi.findUserIdsByAccountLike(query.getMemberAccount().trim());
            if (matchedUserIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
            }
        }

        LambdaQueryWrapper<FinanceSafeRecord> wrapper = new LambdaQueryWrapper<FinanceSafeRecord>()
                .eq(query.getUserId() != null, FinanceSafeRecord::getUserId, query.getUserId())
                .in(matchedUserIds != null, FinanceSafeRecord::getUserId, matchedUserIds)
                .likeRight(StringUtils.hasText(query.getBizNo()), FinanceSafeRecord::getBizNo,
                        query.getBizNo() == null ? null : query.getBizNo().trim())
                .eq(StringUtils.hasText(query.getRecordType()), FinanceSafeRecord::getRecordType, query.getRecordType())
                .orderByDesc(FinanceSafeRecord::getId);

        Page<FinanceSafeRecord> page = safeRecordMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<FinanceSafeRecord> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = withMemberAccount
                ? memberQueryApi.batchGetMembers(records.stream().map(FinanceSafeRecord::getUserId).toList())
                : Collections.emptyMap();

        List<SafeRecordVO> vos = records.stream().map(r -> {
            SafeRecordVO vo = new SafeRecordVO();
            vo.setId(r.getId());
            vo.setBizNo(r.getBizNo());
            vo.setUserId(r.getUserId());
            MemberBriefDTO member = memberMap.get(r.getUserId());
            vo.setMemberAccount(member != null ? member.getAccount() : null);
            vo.setRecordType(r.getRecordType());
            vo.setAmount(r.getAmount());
            vo.setBalanceAfter(r.getBalanceAfter());
            vo.setRemark(r.getRemark());
            vo.setCreateTime(r.getCreateTime());
            return vo;
        }).toList();

        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }
}
