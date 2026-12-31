package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.export.CsvExportHelper;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.game.dto.*;
import com.gamenext.game.entity.GameLotteryIssue;
import com.gamenext.game.entity.GameThirdBlacklist;
import com.gamenext.game.entity.GameThirdRecoveryLog;
import com.gamenext.game.entity.GameThirdWalletBalance;
import com.gamenext.game.mapper.GameLotteryIssueMapper;
import com.gamenext.game.mapper.GameThirdBlacklistMapper;
import com.gamenext.game.mapper.GameThirdRecoveryLogMapper;
import com.gamenext.game.mapper.GameThirdWalletBalanceMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AdminThirdLegacyService {

    public static final String BIZ_THIRD_RECOVERY = "THIRD_RECOVERY";

    private final JdbcTemplate jdbcTemplate;
    private final GameThirdWalletBalanceMapper walletBalanceMapper;
    private final GameThirdRecoveryLogMapper recoveryLogMapper;
    private final GameLotteryIssueMapper lotteryIssueMapper;
    private final GameThirdBlacklistMapper blacklistMapper;
    private final MemberQueryApi memberQueryApi;
    private final WalletMutationApi walletMutationApi;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final ObjectMapper objectMapper;

    public PageResult<ThirdBetVO> pageThirdBets(ThirdBetPageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (StringUtils.hasText(query.getCategoryCode())) {
            where.append(" AND c.category_code = ? ");
            params.add(query.getCategoryCode().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND r.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getGameCode())) {
            where.append(" AND r.game_code = ? ");
            params.add(query.getGameCode().trim().toUpperCase());
        }
        if (query.getUserId() != null) {
            where.append(" AND r.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getUsername())) {
            where.append(" AND u.account LIKE ? ");
            params.add("%" + query.getUsername().trim() + "%");
        }
        if (StringUtils.hasText(query.getRoundOrderNo())) {
            where.append(" AND r.round_order_no = ? ");
            params.add(query.getRoundOrderNo().trim());
        }
        if (StringUtils.hasText(query.getOutcome())) {
            where.append(" AND r.outcome = ? ");
            params.add(query.getOutcome().trim().toUpperCase());
        }

        String fromSql = " FROM game_third_round r " +
                " LEFT JOIN game_third_catalog c ON r.game_code = c.game_code " +
                " LEFT JOIN member_user u ON r.user_id = u.id " + where;

        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT r.id, r.round_order_no, r.user_id, u.account AS username, " +
                "r.provider_code, r.game_code, c.game_name, c.category_code, " +
                "r.bet_amount, r.valid_bet_amount, r.win_amount, r.outcome, r.status, " +
                "r.currency, r.external_round_id, r.create_time, r.settle_time " +
                fromSql + " ORDER BY r.id DESC LIMIT ? OFFSET ?";

        List<ThirdBetVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdBetVO vo = new ThirdBetVO();
            vo.setId(rs.getLong("id"));
            vo.setRoundOrderNo(rs.getString("round_order_no"));
            vo.setUserId(rs.getLong("user_id"));
            vo.setUsername(rs.getString("username"));
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setGameCode(rs.getString("game_code"));
            vo.setGameName(rs.getString("game_name"));
            vo.setCategoryCode(rs.getString("category_code"));
            vo.setBetAmount(rs.getBigDecimal("bet_amount"));
            vo.setValidBetAmount(rs.getBigDecimal("valid_bet_amount"));
            vo.setWinAmount(rs.getBigDecimal("win_amount"));
            vo.setOutcome(rs.getString("outcome"));
            vo.setStatus(rs.getObject("status") != null ? rs.getInt("status") : null);
            vo.setCurrency(rs.getString("currency"));
            vo.setExternalRoundId(rs.getString("external_round_id"));
            Timestamp ct = rs.getTimestamp("create_time");
            vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
            Timestamp st = rs.getTimestamp("settle_time");
            vo.setSettleTime(st != null ? st.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    public void exportThirdBetsCsv(ThirdBetPageQuery query, HttpServletResponse response) throws IOException {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (StringUtils.hasText(query.getCategoryCode())) {
            where.append(" AND c.category_code = ? ");
            params.add(query.getCategoryCode().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND r.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getGameCode())) {
            where.append(" AND r.game_code = ? ");
            params.add(query.getGameCode().trim().toUpperCase());
        }
        if (query.getUserId() != null) {
            where.append(" AND r.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getUsername())) {
            where.append(" AND u.account LIKE ? ");
            params.add("%" + query.getUsername().trim() + "%");
        }
        if (StringUtils.hasText(query.getRoundOrderNo())) {
            where.append(" AND r.round_order_no = ? ");
            params.add(query.getRoundOrderNo().trim());
        }
        if (StringUtils.hasText(query.getOutcome())) {
            where.append(" AND r.outcome = ? ");
            params.add(query.getOutcome().trim().toUpperCase());
        }
        String fromSql = " FROM game_third_round r " +
                " LEFT JOIN game_third_catalog c ON r.game_code = c.game_code " +
                " LEFT JOIN member_user u ON r.user_id = u.id " + where;
        String baseSelect = "SELECT r.round_order_no, r.user_id, u.account AS username, " +
                "r.provider_code, r.game_code, c.game_name, c.category_code, " +
                "r.bet_amount, r.valid_bet_amount, r.win_amount, r.outcome, r.status, " +
                "r.currency, r.external_round_id, r.create_time, r.settle_time " +
                fromSql + " ORDER BY r.id DESC LIMIT ? OFFSET ?";
        ZoneId siteZone = CsvExportHelper.resolveZoneId(sysConfigQueryApi.getString("site_timezone", "UTC"));
        List<String> headers = List.of("局单号", "会员ID", "会员账号", "厂商编码", "游戏编码", "游戏名称", "游戏大类", "币种", "投注金额", "有效投注", "派彩金额", "结果", "状态", "外部局号", "投注时间", "结算时间");

        CsvExportHelper.writeBatchedCsv(
                response,
                "third_bets.csv",
                headers,
                pageNo -> {
                    long offset = (pageNo - 1) * CsvExportHelper.DEFAULT_BATCH_SIZE;
                    List<Object> dp = new ArrayList<>(params);
                    dp.add(CsvExportHelper.DEFAULT_BATCH_SIZE);
                    dp.add(offset);
                    return jdbcTemplate.query(baseSelect, (rs, rowNum) -> {
                        Timestamp ct = rs.getTimestamp("create_time");
                        Timestamp st = rs.getTimestamp("settle_time");
                        ThirdBetVO vo = new ThirdBetVO();
                        vo.setRoundOrderNo(rs.getString("round_order_no"));
                        vo.setUserId(rs.getLong("user_id"));
                        vo.setUsername(rs.getString("username"));
                        vo.setProviderCode(rs.getString("provider_code"));
                        vo.setGameCode(rs.getString("game_code"));
                        vo.setGameName(rs.getString("game_name"));
                        vo.setCategoryCode(rs.getString("category_code"));
                        vo.setCurrency(rs.getString("currency"));
                        vo.setBetAmount(rs.getBigDecimal("bet_amount"));
                        vo.setValidBetAmount(rs.getBigDecimal("valid_bet_amount"));
                        vo.setWinAmount(rs.getBigDecimal("win_amount"));
                        vo.setOutcome(rs.getString("outcome"));
                        vo.setStatus(rs.getObject("status") != null ? rs.getInt("status") : null);
                        vo.setExternalRoundId(rs.getString("external_round_id"));
                        vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
                        vo.setSettleTime(st != null ? st.toLocalDateTime() : null);
                        return vo;
                    }, dp.toArray());
                },
                v -> List.of(
                        v.getRoundOrderNo(),
                        v.getUserId(),
                        v.getUsername(),
                        v.getProviderCode(),
                        v.getGameCode(),
                        v.getGameName(),
                        v.getCategoryCode(),
                        v.getCurrency(),
                        v.getBetAmount() == null ? "0" : v.getBetAmount().toPlainString(),
                        v.getValidBetAmount() == null ? "0" : v.getValidBetAmount().toPlainString(),
                        v.getWinAmount() == null ? "0" : v.getWinAmount().toPlainString(),
                        v.getOutcome(),
                        Integer.valueOf(1).equals(v.getStatus()) ? "已结算" : "未结算",
                        v.getExternalRoundId(),
                        CsvExportHelper.formatTime(v.getCreateTime(), siteZone),
                        CsvExportHelper.formatTime(v.getSettleTime(), siteZone)
                )
        );
    }

    public PageResult<ThirdTxVO> pageThirdTxs(ThirdTxPageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND t.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }
        if (query.getUserId() != null) {
            where.append(" AND t.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getRoundOrderNo())) {
            where.append(" AND t.round_order_no = ? ");
            params.add(query.getRoundOrderNo().trim());
        }
        if (StringUtils.hasText(query.getExternalTxId())) {
            where.append(" AND t.external_tx_id = ? ");
            params.add(query.getExternalTxId().trim());
        }
        if (StringUtils.hasText(query.getAction())) {
            where.append(" AND t.action = ? ");
            params.add(query.getAction().trim().toLowerCase());
        }

        String fromSql = " FROM game_third_tx t LEFT JOIN member_user u ON t.user_id = u.id " + where;
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT t.id, t.provider_code, t.external_tx_id, t.round_order_no, " +
                "t.external_round_id, t.user_id, u.account AS username, t.game_code, " +
                "t.action, t.amount, t.balance_after, t.status, t.create_time " +
                fromSql + " ORDER BY t.id DESC LIMIT ? OFFSET ?";

        List<ThirdTxVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdTxVO vo = new ThirdTxVO();
            vo.setId(rs.getLong("id"));
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setExternalTxId(rs.getString("external_tx_id"));
            vo.setRoundOrderNo(rs.getString("round_order_no"));
            vo.setExternalRoundId(rs.getString("external_round_id"));
            vo.setUserId(rs.getLong("user_id"));
            vo.setUsername(rs.getString("username"));
            vo.setGameCode(rs.getString("game_code"));
            vo.setAction(rs.getString("action"));
            vo.setAmount(rs.getBigDecimal("amount"));
            vo.setBalanceAfter(rs.getBigDecimal("balance_after"));
            vo.setStatus(rs.getObject("status") != null ? rs.getInt("status") : null);
            Timestamp ct = rs.getTimestamp("create_time");
            vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    public PageResult<ThirdStrandedBalanceVO> pageStrandedBalances(StrandedBalancePageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (!Boolean.TRUE.equals(query.getIncludeZero())) {
            where.append(" AND b.balance > 0 ");
        }
        if (query.getUserId() != null) {
            where.append(" AND b.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND b.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }

        String fromSql = " FROM game_third_wallet_balance b LEFT JOIN member_user u ON b.user_id = u.id " + where;
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT b.id, b.user_id, u.account AS username, b.provider_code, b.balance, b.update_time " +
                fromSql + " ORDER BY b.balance DESC, b.id DESC LIMIT ? OFFSET ?";

        List<ThirdStrandedBalanceVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdStrandedBalanceVO vo = new ThirdStrandedBalanceVO();
            vo.setId(rs.getLong("id"));
            vo.setUserId(rs.getLong("user_id"));
            vo.setUsername(rs.getString("username"));
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setBalance(rs.getBigDecimal("balance"));
            Timestamp ut = rs.getTimestamp("update_time");
            vo.setUpdateTime(ut != null ? ut.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> recoverBalance(RecoverBalanceReq req) {
        if (req == null || ((req.getIds() == null || req.getIds().isEmpty()) && req.getUserId() == null)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请指定需要回收的记录 ids 或 userId");
        }

        List<GameThirdWalletBalance> targets = new ArrayList<>();
        if (req.getIds() != null && !req.getIds().isEmpty()) {
            for (Long id : req.getIds().stream().filter(Objects::nonNull).distinct().toList()) {
                GameThirdWalletBalance row = walletBalanceMapper.selectByIdForUpdate(id);
                if (row != null && row.getBalance() != null && row.getBalance().compareTo(BigDecimal.ZERO) > 0) {
                    targets.add(row);
                }
            }
        } else {
            String providerCode = StringUtils.hasText(req.getProviderCode())
                    ? req.getProviderCode().trim().toUpperCase()
                    : null;
            targets.addAll(walletBalanceMapper.selectPositiveByUserForUpdate(req.getUserId(), providerCode));
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String operator = resolveOperator();
        String customRemark = StringUtils.hasText(req.getRemark()) ? req.getRemark().trim() : "";

        int recoveredCount = 0;
        BigDecimal totalAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (GameThirdWalletBalance item : targets) {
            BigDecimal amount = item.getBalance().setScale(4, RoundingMode.HALF_UP);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            int updated = walletBalanceMapper.clearBalanceAtomically(item.getId(), item.getBalance(), now);
            if (updated != 1) {
                throw new BizException(ErrorCode.ORDER_ALREADY_HANDLED, "三方滞留余额状态已变更，请刷新后重试");
            }

            String recoveryNo = nextRecoveryNo();
            String remark = StringUtils.hasText(customRemark)
                    ? customRemark
                    : "三方滞留余额回收：" + item.getProviderCode();

            walletMutationApi.creditBonus(
                    item.getUserId(),
                    BIZ_THIRD_RECOVERY,
                    recoveryNo,
                    amount,
                    BigDecimal.ZERO,
                    remark
            );

            GameThirdRecoveryLog log = new GameThirdRecoveryLog();
            log.setRecoveryNo(recoveryNo);
            log.setUserId(item.getUserId());
            log.setProviderCode(item.getProviderCode());
            log.setAmount(amount);
            log.setStatus("SUCCESS");
            log.setOperatorName(operator);
            log.setRemark(remark);
            log.setCreateTime(now);
            recoveryLogMapper.insert(log);

            recoveredCount++;
            totalAmount = totalAmount.add(amount);
        }

        return Map.of(
                "recoveredCount", recoveredCount,
                "totalAmount", totalAmount
        );
    }

    public PageResult<ThirdRecoveryLogVO> pageRecoveryLogs(ThirdRecoveryLogPageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (query.getUserId() != null) {
            where.append(" AND l.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND l.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }
        if (StringUtils.hasText(query.getRecoveryNo())) {
            where.append(" AND l.recovery_no = ? ");
            params.add(query.getRecoveryNo().trim());
        }

        String fromSql = " FROM game_third_recovery_log l LEFT JOIN member_user u ON l.user_id = u.id " + where;
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT l.id, l.recovery_no, l.user_id, u.account AS username, " +
                "l.provider_code, l.amount, l.status, l.operator_name, l.remark, l.create_time " +
                fromSql + " ORDER BY l.id DESC LIMIT ? OFFSET ?";

        List<ThirdRecoveryLogVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdRecoveryLogVO vo = new ThirdRecoveryLogVO();
            vo.setId(rs.getLong("id"));
            vo.setRecoveryNo(rs.getString("recovery_no"));
            vo.setUserId(rs.getLong("user_id"));
            vo.setUsername(rs.getString("username"));
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setAmount(rs.getBigDecimal("amount"));
            vo.setStatus(rs.getString("status"));
            vo.setOperatorName(rs.getString("operator_name"));
            vo.setRemark(rs.getString("remark"));
            Timestamp ct = rs.getTimestamp("create_time");
            vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    public PageResult<TrxBlockVO> pageTrxBlocks(TrxBlockPageQuery query) {
        LambdaQueryWrapper<GameLotteryIssue> wrapper = new LambdaQueryWrapper<GameLotteryIssue>()
                .eq(GameLotteryIssue::getGameKind, "TRX_WINGO")
                .eq(StringUtils.hasText(query.getRoomCode()), GameLotteryIssue::getRoomCode,
                        query.getRoomCode() == null ? null : query.getRoomCode().trim())
                .eq(StringUtils.hasText(query.getIssueNo()), GameLotteryIssue::getIssueNo,
                        query.getIssueNo() == null ? null : query.getIssueNo().trim())
                .eq(query.getStatus() != null, GameLotteryIssue::getStatus, query.getStatus())
                .orderByDesc(GameLotteryIssue::getId);

        Page<GameLotteryIssue> page = lotteryIssueMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        List<TrxBlockVO> vos = page.getRecords().stream().map(this::toTrxBlockVO).toList();
        return PageResult.of(vos, page.getTotal(), page.getCurrent(), page.getSize());
    }

    private TrxBlockVO toTrxBlockVO(GameLotteryIssue issue) {
        TrxBlockVO vo = new TrxBlockVO();
        vo.setId(issue.getId());
        vo.setRoomCode(issue.getRoomCode());
        vo.setIssueNo(issue.getIssueNo());
        vo.setStatus(issue.getStatus());
        vo.setDrawResult(issue.getDrawResult());
        vo.setDrawTime(issue.getDrawTime());

        Long blockHeight = null;
        String blockHash = null;
        boolean simulated = false;

        if (StringUtils.hasText(issue.getDrawDetailJson())) {
            try {
                JsonNode node = objectMapper.readTree(issue.getDrawDetailJson());
                if (node.hasNonNull("blockHeight")) {
                    blockHeight = node.get("blockHeight").asLong();
                }
                if (node.hasNonNull("blockHash") && StringUtils.hasText(node.get("blockHash").asText())) {
                    blockHash = node.get("blockHash").asText();
                }
            } catch (Exception ignored) {
            }
        }

        if (blockHeight == null || !StringUtils.hasText(blockHash)) {
            simulated = true;
            if (blockHeight == null) {
                blockHeight = 60000000L + (issue.getId() != null ? issue.getId() : 0L);
            }
            if (!StringUtils.hasText(blockHash)) {
                blockHash = sha256Hex(issue.getId() + ":" + issue.getIssueNo());
            }
        }

        vo.setBlockHeight(blockHeight);
        vo.setBlockHash(blockHash);
        vo.setSimulated(simulated);
        return vo;
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private String nextRecoveryNo() {
        return "REC" + System.currentTimeMillis() + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private String resolveOperator() {
        try {
            return SecurityUtils.getCurrentAccount();
        } catch (Exception ignored) {
            return "admin";
        }
    }

    // ==================== Spec 36：三方厂商级黑名单与大额盈利告警 ====================

    public PageResult<ThirdBlacklistVO> pageThirdBlacklist(ThirdBlacklistPageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (query.getUserId() != null) {
            where.append(" AND b.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND b.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }

        String fromSql = " FROM game_third_blacklist b LEFT JOIN member_user u ON b.user_id = u.id " + where;
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT b.id, b.user_id, u.account AS username, b.provider_code, b.reason, b.operator_name, b.create_time " +
                fromSql + " ORDER BY b.id DESC LIMIT ? OFFSET ?";

        List<ThirdBlacklistVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdBlacklistVO vo = new ThirdBlacklistVO();
            vo.setId(rs.getLong("id"));
            vo.setUserId(rs.getLong("user_id"));
            String account = rs.getString("username");
            vo.setUsername(account);
            vo.setAccount(account);
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setReason(rs.getString("reason"));
            vo.setOperatorName(rs.getString("operator_name"));
            Timestamp ct = rs.getTimestamp("create_time");
            vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long addThirdBlacklist(ThirdBlacklistSaveReq req) {
        if (req.getUserId() == null && !StringUtils.hasText(req.getAccount())) {
            throw new BizException(ErrorCode.PARAM_ERROR, "userId 和 account 不能同时为空");
        }
        Long targetUserId = req.getUserId();
        if (targetUserId != null) {
            Map<Long, MemberBriefDTO> found = memberQueryApi.batchGetMembers(Collections.singletonList(targetUserId));
            if (found == null || !found.containsKey(targetUserId)) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员不存在: userId=" + targetUserId);
            }
        } else {
            MemberBriefDTO member = memberQueryApi.findByAccount(req.getAccount().trim());
            if (member == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "会员不存在: account=" + req.getAccount().trim());
            }
            targetUserId = member.getId();
        }

        String providerCode = req.getProviderCode().trim().toUpperCase();
        GameThirdBlacklist existing = blacklistMapper.selectOne(
                new LambdaQueryWrapper<GameThirdBlacklist>()
                        .eq(GameThirdBlacklist::getUserId, targetUserId)
                        .eq(GameThirdBlacklist::getProviderCode, providerCode)
        );
        if (existing != null) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该会员已在当前厂商黑名单中");
        }

        GameThirdBlacklist entity = new GameThirdBlacklist();
        entity.setUserId(targetUserId);
        entity.setProviderCode(providerCode);
        entity.setReason(StringUtils.hasText(req.getReason()) ? req.getReason().trim() : "");
        entity.setOperatorName(resolveOperator());
        entity.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        try {
            blacklistMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "该会员已在当前厂商黑名单中");
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeThirdBlacklist(Long id) {
        GameThirdBlacklist existing = blacklistMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "黑名单记录不存在");
        }
        blacklistMapper.deleteById(id);
    }

    public PageResult<ThirdHighWinAlertVO> pageHighWinAlerts(ThirdHighWinAlertQuery query) {
        BigDecimal minWin = query.getMinWinAmount() != null && query.getMinWinAmount().compareTo(BigDecimal.ZERO) > 0
                ? query.getMinWinAmount()
                : new BigDecimal("500");

        StringBuilder where = new StringBuilder(" WHERE (r.win_amount >= ? OR (r.win_amount - r.bet_amount) >= ? OR (r.bet_amount > 0 AND r.win_amount >= r.bet_amount * 10)) ");
        List<Object> params = new ArrayList<>();
        params.add(minWin);
        params.add(minWin);

        if (StringUtils.hasText(query.getProviderCode())) {
            where.append(" AND r.provider_code = ? ");
            params.add(query.getProviderCode().trim().toUpperCase());
        }

        String fromSql = " FROM game_third_round r " +
                " LEFT JOIN member_user u ON r.user_id = u.id " +
                " LEFT JOIN game_third_catalog c ON r.game_code = c.game_code " + where;

        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT r.id, r.round_order_no, r.user_id, u.account AS username, " +
                "r.provider_code, r.game_code, c.game_name, r.bet_amount, r.win_amount, " +
                "r.outcome, r.currency, r.create_time, r.settle_time " +
                fromSql + " ORDER BY r.win_amount DESC, r.id DESC LIMIT ? OFFSET ?";

        List<ThirdHighWinAlertVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            ThirdHighWinAlertVO vo = new ThirdHighWinAlertVO();
            vo.setId(rs.getLong("id"));
            vo.setRoundOrderNo(rs.getString("round_order_no"));
            vo.setUserId(rs.getLong("user_id"));
            String account = rs.getString("username");
            vo.setUsername(account);
            vo.setAccount(account);
            vo.setProviderCode(rs.getString("provider_code"));
            vo.setGameCode(rs.getString("game_code"));
            vo.setGameName(rs.getString("game_name"));
            BigDecimal betAmount = rs.getBigDecimal("bet_amount");
            BigDecimal winAmount = rs.getBigDecimal("win_amount");
            vo.setBetAmount(betAmount);
            vo.setWinAmount(winAmount);
            if (betAmount != null && winAmount != null) {
                vo.setNetProfit(winAmount.subtract(betAmount));
                if (betAmount.compareTo(BigDecimal.ZERO) > 0) {
                    vo.setMultiplier(winAmount.divide(betAmount, 2, RoundingMode.HALF_UP));
                } else {
                    vo.setMultiplier(BigDecimal.ZERO);
                }
            }
            vo.setOutcome(rs.getString("outcome"));
            vo.setCurrency(rs.getString("currency"));
            Timestamp ct = rs.getTimestamp("create_time");
            vo.setCreateTime(ct != null ? ct.toLocalDateTime() : null);
            Timestamp st = rs.getTimestamp("settle_time");
            vo.setSettleTime(st != null ? st.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }
}
