package com.gamenext.activity.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gamenext.activity.dto.SuperJackpotAdminVO;
import com.gamenext.activity.dto.SuperJackpotRecordPageQuery;
import com.gamenext.activity.dto.SuperJackpotRuleSaveReq;
import com.gamenext.activity.entity.ActSuperJackpotRule;
import com.gamenext.activity.mapper.ActSuperJackpotRuleMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SuperJackpotAdminService {

    private final ActSuperJackpotRuleMapper ruleMapper;
    private final JdbcTemplate jdbcTemplate;

    public List<ActSuperJackpotRule> listRules() {
        return ruleMapper.selectList(
                new LambdaQueryWrapper<ActSuperJackpotRule>()
                        .orderByAsc(ActSuperJackpotRule::getSortOrder)
                        .orderByAsc(ActSuperJackpotRule::getId)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public ActSuperJackpotRule saveRule(SuperJackpotRuleSaveReq req) {
        String gameCode = StringUtils.hasText(req.getGameCode())
                ? req.getGameCode().trim().toUpperCase()
                : "ALL";
        int sortOrder = req.getSortOrder() != null ? req.getSortOrder() : 0;
        int status = req.getStatus() != null ? req.getStatus() : 1;

        if (req.getId() != null) {
            ActSuperJackpotRule existing = ruleMapper.selectById(req.getId());
            if (existing == null) {
                throw new BizException(ErrorCode.NOT_FOUND, "超级大奖规则不存在");
            }
            existing.setRuleName(req.getRuleName().trim());
            existing.setGameCode(gameCode);
            existing.setMinBetAmount(req.getMinBetAmount().setScale(4, RoundingMode.HALF_UP));
            existing.setMinMultiplier(req.getMinMultiplier().setScale(2, RoundingMode.HALF_UP));
            existing.setBonusAmount(req.getBonusAmount().setScale(4, RoundingMode.HALF_UP));
            existing.setSortOrder(sortOrder);
            existing.setStatus(status);
            ruleMapper.updateById(existing);
            return existing;
        }

        ActSuperJackpotRule rule = new ActSuperJackpotRule();
        rule.setRuleName(req.getRuleName().trim());
        rule.setGameCode(gameCode);
        rule.setMinBetAmount(req.getMinBetAmount().setScale(4, RoundingMode.HALF_UP));
        rule.setMinMultiplier(req.getMinMultiplier().setScale(2, RoundingMode.HALF_UP));
        rule.setBonusAmount(req.getBonusAmount().setScale(4, RoundingMode.HALF_UP));
        rule.setSortOrder(sortOrder);
        rule.setStatus(status);
        rule.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        ruleMapper.insert(rule);
        return rule;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRule(Long id) {
        ActSuperJackpotRule existing = ruleMapper.selectById(id);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "超级大奖规则不存在");
        }
        ruleMapper.deleteById(id);
    }

    public PageResult<SuperJackpotAdminVO> pageRecords(SuperJackpotRecordPageQuery query) {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (StringUtils.hasText(query.getStatus())) {
            where.append(" AND j.status = ? ");
            params.add(query.getStatus().trim().toUpperCase());
        }
        if (query.getUserId() != null) {
            where.append(" AND j.user_id = ? ");
            params.add(query.getUserId());
        }
        if (StringUtils.hasText(query.getGameCode())) {
            where.append(" AND j.game_code = ? ");
            params.add(query.getGameCode().trim().toUpperCase());
        }

        String fromSql = " FROM act_super_jackpot j LEFT JOIN member_user u ON j.user_id = u.id " + where;
        Long totalObj = jdbcTemplate.queryForObject("SELECT COUNT(*) " + fromSql, Long.class, params.toArray());
        long total = totalObj != null ? totalObj : 0L;
        if (total == 0L) {
            return PageResult.of(Collections.emptyList(), 0L, query.getPageNo(), query.getPageSize());
        }

        long offset = (query.getPageNo() - 1) * query.getPageSize();
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(query.getPageSize());
        dataParams.add(offset);

        String selectSql = "SELECT j.id, j.user_id, u.account AS username, j.game_code, " +
                "j.bet_amount, j.win_multiplier, j.bonus_amount, j.status, j.created_at, j.claimed_at " +
                fromSql + " ORDER BY j.id DESC LIMIT ? OFFSET ?";

        List<SuperJackpotAdminVO> records = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            SuperJackpotAdminVO vo = new SuperJackpotAdminVO();
            vo.setId(rs.getLong("id"));
            vo.setUserId(rs.getLong("user_id"));
            vo.setUsername(rs.getString("username"));
            vo.setGameCode(rs.getString("game_code"));
            vo.setBetAmount(rs.getBigDecimal("bet_amount"));
            vo.setWinMultiplier(rs.getBigDecimal("win_multiplier"));
            vo.setBonusAmount(rs.getBigDecimal("bonus_amount"));
            vo.setStatus(rs.getString("status"));
            Timestamp created = rs.getTimestamp("created_at");
            vo.setCreatedAt(created != null ? created.toLocalDateTime() : null);
            Timestamp claimed = rs.getTimestamp("claimed_at");
            vo.setClaimedAt(claimed != null ? claimed.toLocalDateTime() : null);
            return vo;
        }, dataParams.toArray());

        return PageResult.of(records, total, query.getPageNo(), query.getPageSize());
    }
}
