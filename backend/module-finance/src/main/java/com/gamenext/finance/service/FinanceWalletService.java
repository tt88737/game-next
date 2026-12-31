package com.gamenext.finance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletInitApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.finance.dto.LedgerPageQuery;
import com.gamenext.finance.dto.ManualAdjustReq;
import com.gamenext.finance.dto.TurnoverAdjustReq;
import com.gamenext.finance.dto.WalletLedgerVO;
import com.gamenext.finance.dto.WalletVO;
import com.gamenext.finance.entity.FinanceWallet;
import com.gamenext.finance.entity.FinanceWalletLedger;
import com.gamenext.finance.mapper.FinanceWalletLedgerMapper;
import com.gamenext.finance.mapper.FinanceWalletMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FinanceWalletService implements WalletInitApi, WalletMutationApi {

    public static final String BIZ_MANUAL_ADD = "MANUAL_ADD";
    public static final String BIZ_MANUAL_SUB = "MANUAL_SUB";
    public static final String BIZ_GAME_BET = "GAME_BET";
    public static final String BIZ_GAME_WIN = "GAME_WIN";
    public static final String BIZ_GAME_CANCEL = "GAME_CANCEL";

    private final FinanceWalletMapper walletMapper;
    private final FinanceWalletLedgerMapper ledgerMapper;
    private final FinanceLedgerHelper ledgerHelper;
    private final MemberQueryApi memberQueryApi;
    private final SysConfigQueryApi sysConfigQueryApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initWallet(Long userId) {
        FinanceWallet existing = walletMapper.selectById(userId);
        if (existing != null) {
            return;
        }
        FinanceWallet wallet = new FinanceWallet();
        wallet.setUserId(userId);
        wallet.setBalance(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        wallet.setFrozenBalance(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        wallet.setRequiredTurnover(BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        wallet.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        walletMapper.insert(wallet);
    }

    public WalletVO getMyWallet() {
        Long userId = SecurityUtils.getCurrentUserId();
        FinanceWallet wallet = walletMapper.selectById(userId);
        if (wallet == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        return new WalletVO(
                wallet.getUserId(),
                wallet.getBalance(),
                wallet.getFrozenBalance(),
                wallet.getRequiredTurnover(),
                wallet.getUpdateTime()
        );
    }

    public PageResult<WalletLedgerVO> pageH5Ledgers(LedgerPageQuery query) {
        Long userId = SecurityUtils.getCurrentUserId();
        query.setUserId(userId);
        return pageLedgersInternal(query, false);
    }

    public PageResult<WalletLedgerVO> pageAdminLedgers(LedgerPageQuery query) {
        return pageLedgersInternal(query, true);
    }

    public void exportLedgerCsv(LedgerPageQuery query, HttpServletResponse response) throws IOException {
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));
        Map<Long, String> accountCache = new HashMap<>();
        List<String> headers = List.of("流水号", "会员ID", "会员账号", "业务类型", "关联单号", "变动金额", "变动前余额", "变动后余额", "备注", "创建时间");

        CsvExportHelper.writeBatchedCsv(
                response,
                "wallet_ledgers.csv",
                headers,
                pageNo -> {
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    List<FinanceWalletLedger> batch = ledgerMapper.selectList(
                            new LambdaQueryWrapper<FinanceWalletLedger>()
                                    .eq(query.getUserId() != null, FinanceWalletLedger::getUserId, query.getUserId())
                                    .eq(StringUtils.hasText(query.getBizType()), FinanceWalletLedger::getBizType, query.getBizType())
                                    .likeRight(StringUtils.hasText(query.getBizOrderNo()), FinanceWalletLedger::getBizOrderNo,
                                            query.getBizOrderNo() == null ? null : query.getBizOrderNo().trim())
                                    .orderByDesc(FinanceWalletLedger::getId)
                                    .last("LIMIT " + CsvExportHelper.DEFAULT_BATCH_SIZE + " OFFSET " + offset)
                    );
                    if (!batch.isEmpty()) {
                        Set<Long> missing = batch.stream().map(FinanceWalletLedger::getUserId)
                                .filter(uid -> uid != null && !accountCache.containsKey(uid))
                                .collect(Collectors.toSet());
                        if (!missing.isEmpty()) {
                            memberQueryApi.batchGetMembers(missing)
                                    .forEach((uid, m) -> accountCache.put(uid, m.getAccount()));
                        }
                    }
                    return batch;
                },
                l -> List.of(
                        l.getLedgerNo(),
                        l.getUserId(),
                        accountCache.getOrDefault(l.getUserId(), ""),
                        l.getBizType(),
                        l.getBizOrderNo(),
                        l.getDelta() == null ? "0" : l.getDelta().toPlainString(),
                        l.getBalanceBefore() == null ? "0" : l.getBalanceBefore().toPlainString(),
                        l.getBalanceAfter() == null ? "0" : l.getBalanceAfter().toPlainString(),
                        l.getRemark(),
                        CsvExportHelper.formatTime(l.getCreateTime(), siteZone)
                )
        );
    }

    private PageResult<WalletLedgerVO> pageLedgersInternal(LedgerPageQuery query, boolean withMemberAccount) {
        LambdaQueryWrapper<FinanceWalletLedger> wrapper = new LambdaQueryWrapper<FinanceWalletLedger>()
                .eq(query.getUserId() != null, FinanceWalletLedger::getUserId, query.getUserId())
                .eq(StringUtils.hasText(query.getBizType()), FinanceWalletLedger::getBizType, query.getBizType())
                .likeRight(StringUtils.hasText(query.getBizOrderNo()), FinanceWalletLedger::getBizOrderNo,
                        query.getBizOrderNo() == null ? null : query.getBizOrderNo().trim())
                .orderByDesc(FinanceWalletLedger::getId);

        Page<FinanceWalletLedger> page = ledgerMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<FinanceWalletLedger> records = page.getRecords();
        if (records.isEmpty()) {
            return PageResult.of(Collections.emptyList(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        Map<Long, MemberBriefDTO> memberMap = withMemberAccount
                ? memberQueryApi.batchGetMembers(records.stream().map(FinanceWalletLedger::getUserId).toList())
                : Collections.emptyMap();

        List<WalletLedgerVO> vos = records.stream().map(l -> {
            WalletLedgerVO vo = new WalletLedgerVO();
            vo.setId(l.getId());
            vo.setLedgerNo(l.getLedgerNo());
            vo.setUserId(l.getUserId());
            MemberBriefDTO member = memberMap.get(l.getUserId());
            vo.setMemberAccount(member != null ? member.getAccount() : null);
            vo.setBizType(l.getBizType());
            vo.setBizOrderNo(l.getBizOrderNo());
            vo.setDelta(l.getDelta());
            vo.setBalanceBefore(l.getBalanceBefore());
            vo.setBalanceAfter(l.getBalanceAfter());
            vo.setRemark(l.getRemark());
            vo.setCreateTime(l.getCreateTime());
            return vo;
        }).toList();

        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public void manualAdjust(ManualAdjustReq req) {
        memberQueryApi.getRequiredActiveMember(req.getUserId());
        BigDecimal amount = req.getAmount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "调整金额必须大于 0");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String adjustType = req.getAdjustType().trim().toUpperCase();
        String bizOrderNo = FinanceNoGenerator.nextNo("ADJ");
        String adminAccount = SecurityUtils.getCurrentAccount();
        String fullRemark = "[操作人:" + adminAccount + "] " + req.getRemark().trim();

        if ("ADD".equals(adjustType)) {
            int updated = walletMapper.addBalance(req.getUserId(), amount, now);
            if (updated != 1) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
            }
            ledgerHelper.appendLedgerAfterBalanceUpdate(
                    req.getUserId(), BIZ_MANUAL_ADD, bizOrderNo, amount, fullRemark, now);
        } else if ("SUB".equals(adjustType)) {
            int updated = walletMapper.deductBalanceIfSufficient(req.getUserId(), amount, now);
            if (updated != 1) {
                throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "可用余额不足，无法扣减");
            }
            ledgerHelper.appendLedgerAfterBalanceUpdate(
                    req.getUserId(), BIZ_MANUAL_SUB, bizOrderNo, amount.negate(), fullRemark, now);
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的调整类型，仅支持 ADD 或 SUB");
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void adjustTurnover(TurnoverAdjustReq req) {
        memberQueryApi.getRequiredActiveMember(req.getUserId());
        String mode = req.getMode().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated;
        switch (mode) {
            case "CLEAR" -> updated = walletMapper.setRequiredTurnover(
                    req.getUserId(), BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP), now);
            case "SET" -> {
                if (req.getAmount() == null || req.getAmount().compareTo(BigDecimal.ZERO) < 0) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "SET 模式下打码量必须大于等于 0");
                }
                BigDecimal target = req.getAmount().setScale(4, RoundingMode.HALF_UP);
                updated = walletMapper.setRequiredTurnover(req.getUserId(), target, now);
            }
            case "ADD" -> {
                if (req.getAmount() == null) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "ADD 模式下调整金额不能为空");
                }
                BigDecimal delta = req.getAmount().setScale(4, RoundingMode.HALF_UP);
                updated = walletMapper.addRequiredTurnover(req.getUserId(), delta, now);
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的打码调整模式，仅支持 CLEAR/SET/ADD");
        }

        if (updated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductForBet(Long userId, String orderNo, BigDecimal betAmount, BigDecimal realBetAmount, String remark) {
        if (betAmount == null || betAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "下注金额必须大于 0");
        }
        BigDecimal scaledBet = betAmount.setScale(4, RoundingMode.HALF_UP);
        BigDecimal scaledRealBet = (realBetAmount == null ? BigDecimal.ZERO : realBetAmount)
                .max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = walletMapper.deductForBet(userId, scaledBet, scaledRealBet, now);
        if (updated != 1) {
            if (walletMapper.selectById(userId) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
            }
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId,
                BIZ_GAME_BET,
                orderNo,
                scaledBet.negate(),
                remark == null ? "游戏下注" : remark,
                now
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void creditForWin(Long userId, String orderNo, BigDecimal winAmount, String remark) {
        if (winAmount == null || winAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal scaledWin = winAmount.setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = walletMapper.addBalance(userId, scaledWin, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId,
                BIZ_GAME_WIN,
                orderNo,
                scaledWin,
                remark == null ? "游戏中奖派奖" : remark,
                now
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void refundForCancel(Long userId, String orderNo, BigDecimal amount, String remark) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal scaledAmount = amount.setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = walletMapper.addBalance(userId, scaledAmount, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId,
                BIZ_GAME_CANCEL,
                orderNo,
                scaledAmount,
                StringUtils.hasText(remark) ? remark.trim() : "游戏撤单退款",
                now
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void creditBonus(Long userId, String bizType, String orderNo, BigDecimal amount, BigDecimal turnoverMultiple, String remark) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "入账金额必须大于 0");
        }
        if (!StringUtils.hasText(bizType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "业务类型不能为空");
        }
        BigDecimal scaledAmount = amount.setScale(4, RoundingMode.HALF_UP);
        BigDecimal multiple = (turnoverMultiple == null ? BigDecimal.ZERO : turnoverMultiple).max(BigDecimal.ZERO);
        BigDecimal addedTurnover = scaledAmount.multiply(multiple).setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = walletMapper.addBonusAndTurnover(userId, scaledAmount, addedTurnover, now);
        if (updated != 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
        }
        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId,
                bizType.trim(),
                orderNo == null ? "" : orderNo.trim(),
                scaledAmount,
                StringUtils.hasText(remark) ? remark.trim() : "奖励入账",
                now
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deductBalance(Long userId, String bizType, String orderNo, BigDecimal amount, String remark) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "扣款金额必须大于 0");
        }
        if (!StringUtils.hasText(bizType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "业务类型不能为空");
        }
        BigDecimal scaledAmount = amount.setScale(4, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        int updated = walletMapper.deductBalanceIfSufficient(userId, scaledAmount, now);
        if (updated != 1) {
            if (walletMapper.selectById(userId) == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员钱包不存在");
            }
            throw new BizException(ErrorCode.INSUFFICIENT_BALANCE, "可用余额不足");
        }
        ledgerHelper.appendLedgerAfterBalanceUpdate(
                userId,
                bizType.trim(),
                orderNo == null ? "" : orderNo.trim(),
                scaledAmount.negate(),
                StringUtils.hasText(remark) ? remark.trim() : "余额扣款",
                now
        );
    }
}
