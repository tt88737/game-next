package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.audit.AuditSnapshotContext;
import com.gamenext.common.audit.AuditSnapshotSanitizer;
import com.gamenext.common.audit.ConfigRollbackHandler;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageResult;
import com.gamenext.game.dto.*;
import com.gamenext.game.entity.GameCategory;
import com.gamenext.game.entity.GameLotteryPlayConfig;
import com.gamenext.game.entity.GameLotteryRoomConfig;
import com.gamenext.game.entity.GameLotteryWinRateConfig;
import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.ThirdApiErrorLog;
import com.gamenext.game.mapper.GameCategoryMapper;
import com.gamenext.game.mapper.GameLotteryPlayConfigMapper;
import com.gamenext.game.mapper.GameLotteryRoomConfigMapper;
import com.gamenext.game.mapper.GameLotteryWinRateConfigMapper;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.ThirdApiErrorLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminGameConfigService implements ConfigRollbackHandler {

    private final GameCategoryMapper categoryMapper;
    private final GameProviderMapper providerMapper;
    private final GameLotteryRoomConfigMapper roomConfigMapper;
    private final GameLotteryPlayConfigMapper playConfigMapper;
    private final GameLotteryWinRateConfigMapper winRateConfigMapper;
    private final ThirdApiErrorLogMapper thirdApiErrorLogMapper;
    private final ObjectMapper objectMapper;

    public List<GameCategoryVO> listCategories(Integer status) {
        return categoryMapper.selectList(
                new LambdaQueryWrapper<GameCategory>()
                        .eq(status != null, GameCategory::getStatus, status)
                        .orderByAsc(GameCategory::getSortOrder)
                        .orderByAsc(GameCategory::getId)
        ).stream().map(this::toCategoryVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createCategory(AdminCategorySaveReq req) {
        validateStatus(req.getStatus());
        String code = req.getCategoryCode().trim().toUpperCase();
        if (categoryMapper.selectCount(new LambdaQueryWrapper<GameCategory>()
                .eq(GameCategory::getCategoryCode, code)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏大类编码已存在: " + code);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GameCategory entity = new GameCategory();
        entity.setCategoryCode(code);
        entity.setCategoryName(req.getCategoryName().trim());
        entity.setIconUrl(req.getIconUrl() == null ? "" : req.getIconUrl().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        try {
            categoryMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏大类编码已存在: " + code);
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateCategory(Long id, AdminCategorySaveReq req) {
        validateStatus(req.getStatus());
        GameCategory entity = categoryMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "游戏大类不存在");
        }
        String code = req.getCategoryCode().trim().toUpperCase();
        if (!code.equals(entity.getCategoryCode()) && categoryMapper.selectCount(
                new LambdaQueryWrapper<GameCategory>()
                        .eq(GameCategory::getCategoryCode, code)
                        .ne(GameCategory::getId, id)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏大类编码已存在: " + code);
        }
        entity.setCategoryCode(code);
        entity.setCategoryName(req.getCategoryName().trim());
        entity.setIconUrl(req.getIconUrl() == null ? "" : req.getIconUrl().trim());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        categoryMapper.updateById(entity);
    }

    public List<GameProviderVO> listProviders(Integer status) {
        return providerMapper.selectList(
                new LambdaQueryWrapper<GameProvider>()
                        .eq(status != null, GameProvider::getStatus, status)
                        .orderByAsc(GameProvider::getSortOrder)
                        .orderByAsc(GameProvider::getId)
        ).stream().map(this::toProviderVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createProvider(AdminProviderSaveReq req) {
        validateStatus(req.getStatus());
        String code = req.getProviderCode().trim().toUpperCase();
        if (providerMapper.selectCount(new LambdaQueryWrapper<GameProvider>()
                .eq(GameProvider::getProviderCode, code)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "三方厂商编码已存在: " + code);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        GameProvider entity = new GameProvider();
        entity.setProviderCode(code);
        entity.setProviderName(req.getProviderName().trim());
        entity.setApiGateway(req.getApiGateway() == null ? "" : req.getApiGateway().trim());
        entity.setMerchantCode(req.getMerchantCode() == null ? "" : req.getMerchantCode().trim());
        entity.setFeeRate(req.getFeeRate());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        entity.setWalletMode(normalizeWalletMode(req.getWalletMode()));
        entity.setAppId(req.getAppId() == null ? "" : req.getAppId().trim());
        entity.setApiSecretEnc(isBlankOrMasked(req.getApiSecret()) ? "" : req.getApiSecret().trim());
        entity.setCallbackSecretEnc(isBlankOrMasked(req.getCallbackSecret()) ? "" : req.getCallbackSecret().trim());
        entity.setIpWhitelist(req.getIpWhitelist() == null ? "" : req.getIpWhitelist().trim());
        entity.setCurrency(StringUtils.hasText(req.getCurrency()) ? req.getCurrency().trim().toUpperCase() : "BRL");
        entity.setLang(StringUtils.hasText(req.getLang()) ? req.getLang().trim() : "en");
        entity.setExtConfig(req.getExtConfig() == null ? "" : req.getExtConfig().trim());
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        try {
            providerMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "三方厂商编码已存在: " + code);
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateProvider(Long id, AdminProviderSaveReq req) {
        validateStatus(req.getStatus());
        GameProvider entity = providerMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方厂商不存在");
        }
        String code = req.getProviderCode().trim().toUpperCase();
        if (!code.equals(entity.getProviderCode()) && providerMapper.selectCount(
                new LambdaQueryWrapper<GameProvider>()
                        .eq(GameProvider::getProviderCode, code)
                        .ne(GameProvider::getId, id)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "三方厂商编码已存在: " + code);
        }
        entity.setProviderCode(code);
        entity.setProviderName(req.getProviderName().trim());
        entity.setApiGateway(req.getApiGateway() == null ? "" : req.getApiGateway().trim());
        entity.setMerchantCode(req.getMerchantCode() == null ? "" : req.getMerchantCode().trim());
        entity.setFeeRate(req.getFeeRate());
        entity.setSortOrder(req.getSortOrder());
        entity.setStatus(req.getStatus());
        entity.setRemark(req.getRemark() == null ? "" : req.getRemark().trim());
        if (StringUtils.hasText(req.getWalletMode())) {
            entity.setWalletMode(normalizeWalletMode(req.getWalletMode()));
        }
        if (req.getAppId() != null) {
            entity.setAppId(req.getAppId().trim());
        }
        if (req.getApiSecret() != null && !isBlankOrMasked(req.getApiSecret())) {
            entity.setApiSecretEnc(req.getApiSecret().trim());
        }
        if (req.getCallbackSecret() != null && !isBlankOrMasked(req.getCallbackSecret())) {
            entity.setCallbackSecretEnc(req.getCallbackSecret().trim());
        }
        if (req.getIpWhitelist() != null) {
            entity.setIpWhitelist(req.getIpWhitelist().trim());
        }
        if (StringUtils.hasText(req.getCurrency())) {
            entity.setCurrency(req.getCurrency().trim().toUpperCase());
        }
        if (StringUtils.hasText(req.getLang())) {
            entity.setLang(req.getLang().trim());
        }
        if (req.getExtConfig() != null) {
            entity.setExtConfig(req.getExtConfig().trim());
        }
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        providerMapper.updateById(entity);
    }

    public List<LotteryRoomConfigVO> listLotteryRooms(String gameKind, Integer status) {
        return roomConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryRoomConfig>()
                        .eq(StringUtils.hasText(gameKind), GameLotteryRoomConfig::getGameKind,
                                gameKind == null ? null : gameKind.trim().toUpperCase())
                        .eq(status != null, GameLotteryRoomConfig::getStatus, status)
                        .orderByAsc(GameLotteryRoomConfig::getSortOrder)
                        .orderByAsc(GameLotteryRoomConfig::getId)
        ).stream().map(this::toRoomVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateLotteryRoom(Long id, AdminLotteryRoomSaveReq req) {
        validateStatus(req.getStatus());
        GameLotteryRoomConfig entity = roomConfigMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票房间配置不存在");
        }
        if (req.getCloseBeforeSeconds() >= entity.getIntervalSeconds()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "提前封盘秒数必须小于开奖周期");
        }
        entity.setRoomName(req.getRoomName().trim());
        entity.setCloseBeforeSeconds(req.getCloseBeforeSeconds());
        entity.setStatus(req.getStatus());
        entity.setSortOrder(req.getSortOrder());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        roomConfigMapper.updateById(entity);
    }

    public List<LotteryPlayConfigVO> listLotteryPlays(String gameKind, Integer status) {
        return playConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryPlayConfig>()
                        .eq(StringUtils.hasText(gameKind), GameLotteryPlayConfig::getGameKind,
                                gameKind == null ? null : gameKind.trim().toUpperCase())
                        .eq(status != null, GameLotteryPlayConfig::getStatus, status)
                        .orderByAsc(GameLotteryPlayConfig::getSortOrder)
                        .orderByAsc(GameLotteryPlayConfig::getId)
        ).stream().map(this::toPlayVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateLotteryPlay(Long id, AdminLotteryPlaySaveReq req) {
        validateStatus(req.getStatus());
        if (req.getOdds().compareTo(BigDecimal.ONE) <= 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "赔率必须大于 1");
        }
        if (req.getMinBet().compareTo(BigDecimal.ONE) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最小金额不能小于 1");
        }
        if (req.getMinBet().compareTo(req.getMaxBet()) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最小金额不能大于最大金额");
        }
        if (req.getMaxBet() != null
                && req.getPeriodMaxBet() != null
                && req.getMaxBet().compareTo(BigDecimal.ZERO) > 0
                && req.getPeriodMaxBet().compareTo(BigDecimal.ZERO) > 0
                && req.getMaxBet().compareTo(req.getPeriodMaxBet()) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最大金额不能超过单期累计限红");
        }
        GameLotteryPlayConfig entity = playConfigMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票玩法配置不存在");
        }
        String beforeJson = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toPlayVO(entity));
        entity.setPlayName(req.getPlayName().trim());
        entity.setOdds(req.getOdds());
        entity.setMinBet(req.getMinBet());
        entity.setMaxBet(req.getMaxBet());
        if (req.getPeriodMaxBet() != null) {
            entity.setPeriodMaxBet(req.getPeriodMaxBet());
        }
        entity.setStatus(req.getStatus());
        entity.setSortOrder(req.getSortOrder());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        playConfigMapper.updateById(entity);
        String afterJson = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toPlayVO(entity));
        AuditSnapshotContext.record("GAME_PLAY_ODDS", String.valueOf(id), beforeJson, afterJson);
    }

    @Override
    public String targetType() {
        return "GAME_PLAY_ODDS";
    }

    @Override
    public String captureSnapshot(String targetId) {
        Long id = parsePlayId(targetId);
        GameLotteryPlayConfig entity = playConfigMapper.selectById(id);
        return entity == null ? null : AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toPlayVO(entity));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RollbackResult rollback(String targetId, String beforeJson) {
        Long id = parsePlayId(targetId);
        GameLotteryPlayConfig entity = playConfigMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票玩法配置不存在");
        }
        String currentSnapshot = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toPlayVO(entity));
        try {
            JsonNode node = objectMapper.readTree(beforeJson);
            if (node.hasNonNull("playName")) entity.setPlayName(node.get("playName").asText());
            if (node.hasNonNull("odds")) entity.setOdds(node.get("odds").decimalValue());
            if (node.hasNonNull("minBet")) entity.setMinBet(node.get("minBet").decimalValue());
            if (node.hasNonNull("maxBet")) entity.setMaxBet(node.get("maxBet").decimalValue());
            if (node.hasNonNull("periodMaxBet")) entity.setPeriodMaxBet(node.get("periodMaxBet").decimalValue());
            if (node.hasNonNull("status")) entity.setStatus(node.get("status").intValue());
            if (node.hasNonNull("sortOrder")) entity.setSortOrder(node.get("sortOrder").intValue());
            if (entity.getOdds() == null || entity.getOdds().compareTo(BigDecimal.ONE) <= 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "快照赔率非法，无法回滚");
            }
            entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            playConfigMapper.updateById(entity);
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BIZ_ERROR, "解析玩法赔率快照失败: " + ex.getMessage());
        }
        String afterJson = AuditSnapshotSanitizer.sanitizeToJson(objectMapper, toPlayVO(entity));
        return new RollbackResult(currentSnapshot, afterJson, List.of());
    }

    private Long parsePlayId(String targetId) {
        try {
            return Long.parseLong(targetId.trim());
        } catch (Exception ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "非法玩法 ID: " + targetId);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batchUpdateLotteryPlays(AdminLotteryPlayBatchUpdateReq req) {
        if (req.getIds() == null || req.getIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要修改的玩法");
        }
        if (req.getStatus() != null) {
            validateStatus(req.getStatus());
        }
        if (req.getMinBet() != null && req.getMinBet().compareTo(BigDecimal.ONE) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最小金额不能小于 1");
        }
        if (req.getMaxBet() != null && req.getMaxBet().compareTo(BigDecimal.ONE) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最大金额不能小于 1");
        }
        if (req.getPeriodMaxBet() != null && req.getPeriodMaxBet().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单期累计限红不能小于 0");
        }
        if (req.getMinBet() != null && req.getMaxBet() != null
                && req.getMinBet().compareTo(req.getMaxBet()) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最小金额不能大于最大金额");
        }
        if (req.getMaxBet() != null && req.getPeriodMaxBet() != null
                && req.getMaxBet().compareTo(BigDecimal.ZERO) > 0
                && req.getPeriodMaxBet().compareTo(BigDecimal.ZERO) > 0
                && req.getMaxBet().compareTo(req.getPeriodMaxBet()) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单注最大金额不能超过单期累计限红");
        }

        List<GameLotteryPlayConfig> entities = playConfigMapper.selectBatchIds(req.getIds());
        if (entities.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "未找到对应的彩票玩法配置");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updatedCount = 0;
        for (GameLotteryPlayConfig entity : entities) {
            BigDecimal effectiveMinBet = req.getMinBet() != null ? req.getMinBet() : entity.getMinBet();
            BigDecimal effectiveMaxBet = req.getMaxBet() != null ? req.getMaxBet() : entity.getMaxBet();
            BigDecimal effectivePeriodMaxBet = req.getPeriodMaxBet() != null ? req.getPeriodMaxBet() : entity.getPeriodMaxBet();

            if (effectiveMinBet != null && effectiveMaxBet != null && effectiveMinBet.compareTo(effectiveMaxBet) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "玩法[" + entity.getPlayName() + "]单注最小金额不能大于最大金额");
            }
            if (effectiveMaxBet != null && effectivePeriodMaxBet != null
                    && effectiveMaxBet.compareTo(BigDecimal.ZERO) > 0
                    && effectivePeriodMaxBet.compareTo(BigDecimal.ZERO) > 0
                    && effectiveMaxBet.compareTo(effectivePeriodMaxBet) > 0) {
                throw new BizException(ErrorCode.PARAM_ERROR, "玩法[" + entity.getPlayName() + "]单注最大金额不能超过单期累计限红");
            }

            if (req.getMinBet() != null) {
                entity.setMinBet(req.getMinBet());
            }
            if (req.getMaxBet() != null) {
                entity.setMaxBet(req.getMaxBet());
            }
            if (req.getPeriodMaxBet() != null) {
                entity.setPeriodMaxBet(req.getPeriodMaxBet());
            }
            if (req.getStatus() != null) {
                entity.setStatus(req.getStatus());
            }
            entity.setUpdateTime(now);
            playConfigMapper.updateById(entity);
            updatedCount++;
        }
        return Map.of("updatedCount", updatedCount);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> syncLotteryPlayKind(AdminLotteryPlaySyncKindReq req) {
        String source = req.getSourceGameKind().trim().toUpperCase(Locale.ROOT);
        String target = req.getTargetGameKind().trim().toUpperCase(Locale.ROOT);
        if (source.equals(target)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "源彩种与目标彩种不能相同");
        }

        List<GameLotteryPlayConfig> sourceList = playConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryPlayConfig>()
                        .eq(GameLotteryPlayConfig::getGameKind, source)
        );
        if (sourceList.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "源彩种玩法配置不存在: " + source);
        }

        List<GameLotteryPlayConfig> targetList = playConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryPlayConfig>()
                        .eq(GameLotteryPlayConfig::getGameKind, target)
        );
        if (targetList.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, "目标彩种玩法配置不存在: " + target);
        }

        Map<String, GameLotteryPlayConfig> sourceByCodeAndOption = sourceList.stream()
                .collect(Collectors.toMap(
                        p -> p.getPlayCode() + "::" + p.getBetOption(),
                        Function.identity(),
                        (a, b) -> a
                ));
        Map<String, List<GameLotteryPlayConfig>> sourceByCode = sourceList.stream()
                .collect(Collectors.groupingBy(GameLotteryPlayConfig::getPlayCode));

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int syncedCount = 0;
        for (GameLotteryPlayConfig targetEntity : targetList) {
            GameLotteryPlayConfig src = sourceByCodeAndOption.get(
                    targetEntity.getPlayCode() + "::" + targetEntity.getBetOption());
            if (src == null) {
                List<GameLotteryPlayConfig> sameCode = sourceByCode.get(targetEntity.getPlayCode());
                if (sameCode != null && sameCode.size() == 1) {
                    src = sameCode.get(0);
                }
            }
            if (src == null) {
                continue;
            }
            targetEntity.setOdds(src.getOdds());
            targetEntity.setMinBet(src.getMinBet());
            targetEntity.setMaxBet(src.getMaxBet());
            targetEntity.setPeriodMaxBet(src.getPeriodMaxBet());
            targetEntity.setStatus(src.getStatus());
            targetEntity.setUpdateTime(now);
            playConfigMapper.updateById(targetEntity);
            syncedCount++;
        }
        return Map.of(
                "sourceGameKind", source,
                "targetGameKind", target,
                "syncedCount", syncedCount
        );
    }

    public H5ThirdMetaVO getH5ThirdMeta() {
        H5ThirdMetaVO vo = new H5ThirdMetaVO();
        vo.setCategories(listCategories(GameCategory.STATUS_ENABLED));
        vo.setProviders(listProviders(GameProvider.STATUS_ENABLED));
        return vo;
    }

    public H5LotteryMetaVO getH5LotteryMeta(String gameKind) {
        H5LotteryMetaVO vo = new H5LotteryMetaVO();
        vo.setRooms(listLotteryRooms(gameKind, GameLotteryRoomConfig.STATUS_ENABLED));
        vo.setPlays(listLotteryPlays(gameKind, GameLotteryPlayConfig.STATUS_ENABLED));
        return vo;
    }

    public List<LotteryWinRateConfigVO> listWinRates() {
        return winRateConfigMapper.selectList(
                new LambdaQueryWrapper<GameLotteryWinRateConfig>()
                        .orderByAsc(GameLotteryWinRateConfig::getId)
        ).stream().map(this::toWinRateVO).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateWinRate(Long id, AdminWinRateSaveReq req) {
        validateStatus(req.getStatus());
        String mode = req.getControlMode().trim().toUpperCase();
        if (!GameLotteryWinRateConfig.MODE_RANDOM.equals(mode)
                && !GameLotteryWinRateConfig.MODE_KILL_PROFIT.equals(mode)
                && !GameLotteryWinRateConfig.MODE_TARGET_RATE.equals(mode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "控盘模式仅支持 RANDOM / KILL_PROFIT / TARGET_RATE");
        }
        if (req.getTargetKillRate().compareTo(BigDecimal.ZERO) < 0
                || req.getTargetKillRate().compareTo(new BigDecimal("0.5")) > 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "目标杀率必须在 0 ~ 0.5 之间");
        }
        if (req.getMinPoolBet().compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "最小触发奖池不能小于 0");
        }
        GameLotteryWinRateConfig entity = winRateConfigMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "彩票控盘配置不存在");
        }
        entity.setControlMode(mode);
        entity.setTargetKillRate(req.getTargetKillRate());
        entity.setMinPoolBet(req.getMinPoolBet());
        entity.setStatus(req.getStatus());
        entity.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        winRateConfigMapper.updateById(entity);
    }

    public PageResult<ThirdErrorLogVO> pageThirdErrorLogs(ThirdErrorLogQuery query) {
        LambdaQueryWrapper<ThirdApiErrorLog> wrapper = new LambdaQueryWrapper<ThirdApiErrorLog>()
                .eq(StringUtils.hasText(query.getProviderCode()), ThirdApiErrorLog::getProviderCode,
                        query.getProviderCode() == null ? null : query.getProviderCode().trim().toUpperCase())
                .eq(StringUtils.hasText(query.getDirection()), ThirdApiErrorLog::getDirection,
                        query.getDirection() == null ? null : query.getDirection().trim().toUpperCase())
                .eq(StringUtils.hasText(query.getApiAction()), ThirdApiErrorLog::getApiAction,
                        query.getApiAction() == null ? null : query.getApiAction().trim().toLowerCase())
                .eq(StringUtils.hasText(query.getTraceId()), ThirdApiErrorLog::getTraceId,
                        query.getTraceId() == null ? null : query.getTraceId().trim())
                .eq(StringUtils.hasText(query.getRoundOrderNo()), ThirdApiErrorLog::getRoundOrderNo,
                        query.getRoundOrderNo() == null ? null : query.getRoundOrderNo().trim())
                .eq(query.getUserId() != null, ThirdApiErrorLog::getUserId, query.getUserId())
                .orderByDesc(ThirdApiErrorLog::getId);

        Page<ThirdApiErrorLog> page = thirdApiErrorLogMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                wrapper
        );
        return PageResult.of(
                page.getRecords().stream().map(this::toErrorLogVO).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize()
        );
    }

    private String normalizeWalletMode(String walletMode) {
        if (!StringUtils.hasText(walletMode)) {
            return GameProvider.WALLET_SEAMLESS;
        }
        String mode = walletMode.trim().toUpperCase();
        if (!GameProvider.WALLET_SEAMLESS.equals(mode) && !GameProvider.WALLET_TRANSFER.equals(mode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "walletMode 仅支持 SEAMLESS 或 TRANSFER");
        }
        return mode;
    }

    private boolean isBlankOrMasked(String secret) {
        if (!StringUtils.hasText(secret)) {
            return true;
        }
        return secret.trim().contains("****");
    }

    private String maskSecret(String secret) {
        if (!StringUtils.hasText(secret)) {
            return "";
        }
        String s = secret.trim();
        if (s.length() <= 4) {
            return "****";
        }
        return "****" + s.substring(s.length() - 4);
    }

    private void validateStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态值仅支持 0(停用) 或 1(启用)");
        }
    }

    private GameCategoryVO toCategoryVO(GameCategory c) {
        GameCategoryVO vo = new GameCategoryVO();
        vo.setId(c.getId());
        vo.setCategoryCode(c.getCategoryCode());
        vo.setCategoryName(c.getCategoryName());
        vo.setIconUrl(c.getIconUrl());
        vo.setSortOrder(c.getSortOrder());
        vo.setStatus(c.getStatus());
        vo.setCreateTime(c.getCreateTime());
        vo.setUpdateTime(c.getUpdateTime());
        return vo;
    }

    private GameProviderVO toProviderVO(GameProvider p) {
        GameProviderVO vo = new GameProviderVO();
        vo.setId(p.getId());
        vo.setProviderCode(p.getProviderCode());
        vo.setProviderName(p.getProviderName());
        vo.setApiGateway(p.getApiGateway());
        vo.setMerchantCode(p.getMerchantCode());
        vo.setFeeRate(p.getFeeRate());
        vo.setSortOrder(p.getSortOrder());
        vo.setStatus(p.getStatus());
        vo.setRemark(p.getRemark());
        vo.setWalletMode(StringUtils.hasText(p.getWalletMode()) ? p.getWalletMode() : GameProvider.WALLET_SEAMLESS);
        vo.setAppId(p.getAppId());
        vo.setApiSecret(maskSecret(p.getApiSecretEnc()));
        vo.setCallbackSecret(maskSecret(p.getCallbackSecretEnc()));
        vo.setIpWhitelist(p.getIpWhitelist());
        vo.setCurrency(p.getCurrency());
        vo.setLang(p.getLang());
        vo.setExtConfig(p.getExtConfig());
        vo.setCreateTime(p.getCreateTime());
        vo.setUpdateTime(p.getUpdateTime());
        return vo;
    }

    private ThirdErrorLogVO toErrorLogVO(ThirdApiErrorLog log) {
        ThirdErrorLogVO vo = new ThirdErrorLogVO();
        vo.setId(log.getId());
        vo.setProviderCode(log.getProviderCode());
        vo.setApiAction(log.getApiAction());
        vo.setDirection(log.getDirection());
        vo.setRequestUrl(log.getRequestUrl());
        vo.setTraceId(log.getTraceId());
        vo.setUserId(log.getUserId());
        vo.setRoundOrderNo(log.getRoundOrderNo());
        vo.setHttpStatus(log.getHttpStatus());
        vo.setErrorCode(log.getErrorCode());
        vo.setErrorMsg(log.getErrorMsg());
        vo.setRequestBody(log.getRequestBody());
        vo.setResponseBody(log.getResponseBody());
        vo.setLatencyMs(log.getLatencyMs());
        vo.setAlertStatus(log.getAlertStatus());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }

    private LotteryRoomConfigVO toRoomVO(GameLotteryRoomConfig r) {
        LotteryRoomConfigVO vo = new LotteryRoomConfigVO();
        vo.setId(r.getId());
        vo.setGameKind(r.getGameKind());
        vo.setRoomCode(r.getRoomCode());
        vo.setRoomName(r.getRoomName());
        vo.setIntervalSeconds(r.getIntervalSeconds());
        vo.setCloseBeforeSeconds(r.getCloseBeforeSeconds());
        vo.setStatus(r.getStatus());
        vo.setSortOrder(r.getSortOrder());
        vo.setUpdateTime(r.getUpdateTime());
        return vo;
    }

    private LotteryPlayConfigVO toPlayVO(GameLotteryPlayConfig p) {
        LotteryPlayConfigVO vo = new LotteryPlayConfigVO();
        vo.setId(p.getId());
        vo.setGameKind(p.getGameKind());
        vo.setPlayCode(p.getPlayCode());
        vo.setPlayName(p.getPlayName());
        vo.setBetOption(p.getBetOption());
        vo.setOdds(p.getOdds());
        vo.setMinBet(p.getMinBet());
        vo.setMaxBet(p.getMaxBet());
        vo.setPeriodMaxBet(p.getPeriodMaxBet());
        vo.setStatus(p.getStatus());
        vo.setSortOrder(p.getSortOrder());
        vo.setUpdateTime(p.getUpdateTime());
        return vo;
    }

    private LotteryWinRateConfigVO toWinRateVO(GameLotteryWinRateConfig w) {
        LotteryWinRateConfigVO vo = new LotteryWinRateConfigVO();
        vo.setId(w.getId());
        vo.setGameKind(w.getGameKind());
        vo.setControlMode(w.getControlMode());
        vo.setTargetKillRate(w.getTargetKillRate());
        vo.setMinPoolBet(w.getMinPoolBet());
        vo.setStatus(w.getStatus());
        vo.setUpdateTime(w.getUpdateTime());
        return vo;
    }
}
