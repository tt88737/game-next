package com.gamenext.game.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gamenext.common.api.MemberBriefDTO;
import com.gamenext.common.api.MemberQueryApi;
import com.gamenext.common.api.WalletMutationApi;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.event.BetSettledEvent;
import com.gamenext.common.event.GameWinSettledEvent;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.game.dto.AdminCatalogBatchStatusReq;
import com.gamenext.game.dto.AdminCatalogSaveReq;
import com.gamenext.game.dto.AdminCatalogStatusReq;
import com.gamenext.game.dto.H5BetHistoryVO;
import com.gamenext.game.dto.ThirdCatalogVO;
import com.gamenext.game.dto.ThirdLaunchReq;
import com.gamenext.game.dto.ThirdLaunchVO;
import com.gamenext.game.dto.ThirdRoundVO;
import com.gamenext.game.dto.ThirdSimRoundReq;
import com.gamenext.game.entity.GameCategory;
import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.GameThirdBlacklist;
import com.gamenext.game.entity.GameThirdCatalog;
import com.gamenext.game.entity.GameThirdRound;
import com.gamenext.game.entity.MemberGameFavorite;
import com.gamenext.game.entity.MemberGameRecent;
import com.gamenext.game.gateway.ThirdGameProviderAdapter;
import com.gamenext.game.gateway.ThirdGameProviderRegistry;
import com.gamenext.game.gateway.ThirdLaunchContext;
import com.gamenext.game.mapper.GameCategoryMapper;
import com.gamenext.game.mapper.GameProviderMapper;
import com.gamenext.game.mapper.GameThirdBlacklistMapper;
import com.gamenext.game.mapper.GameThirdCatalogMapper;
import com.gamenext.game.mapper.GameThirdRoundMapper;
import com.gamenext.game.mapper.H5BetHistoryMapper;
import com.gamenext.game.mapper.MemberGameFavoriteMapper;
import com.gamenext.game.mapper.MemberGameRecentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ThirdGameService {

    private static final BigDecimal SIM_WIN_ODDS = new BigDecimal("1.80");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String LAUNCH_SESSION_KEY_PREFIX = "game:launch:session:";

    private final GameThirdCatalogMapper catalogMapper;
    private final GameThirdRoundMapper roundMapper;
    private final GameCategoryMapper categoryMapper;
    private final GameProviderMapper providerMapper;
    private final GameThirdBlacklistMapper blacklistMapper;
    private final MemberGameFavoriteMapper favoriteMapper;
    private final MemberGameRecentMapper recentMapper;
    private final H5BetHistoryMapper betHistoryMapper;
    private final WalletMutationApi walletMutationApi;
    private final MemberQueryApi memberQueryApi;
    private final ApplicationEventPublisher eventPublisher;
    private final ThirdGameProviderRegistry providerRegistry;

    private final Map<String, Long> localSessionCache = new ConcurrentHashMap<>();

    @Autowired(required = false)
    private StringRedisTemplate stringRedisTemplate;

    public List<ThirdCatalogVO> listCatalog(String categoryCode, String keyword) {
        return queryCatalog(categoryCode, keyword, false);
    }

    public List<ThirdCatalogVO> listH5Catalog(String categoryCode, String keyword) {
        Set<String> enabledCategories = categoryMapper.selectList(
                new LambdaQueryWrapper<GameCategory>()
                        .select(GameCategory::getCategoryCode)
                        .eq(GameCategory::getStatus, GameCategory.STATUS_ENABLED)
        ).stream().map(GameCategory::getCategoryCode).collect(Collectors.toSet());
        if (enabledCategories.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> enabledProviders = providerMapper.selectList(
                new LambdaQueryWrapper<GameProvider>()
                        .select(GameProvider::getProviderCode)
                        .eq(GameProvider::getStatus, GameProvider.STATUS_ENABLED)
        ).stream().map(GameProvider::getProviderCode).collect(Collectors.toSet());
        if (enabledProviders.isEmpty()) {
            return Collections.emptyList();
        }
        return queryCatalog(categoryCode, keyword, true).stream()
                .filter(c -> enabledCategories.contains(c.getCategoryCode())
                        && enabledProviders.contains(c.getProviderCode()))
                .toList();
    }

    private List<ThirdCatalogVO> queryCatalog(String categoryCode, String keyword, boolean onlyNormal) {
        LambdaQueryWrapper<GameThirdCatalog> wrapper = new LambdaQueryWrapper<GameThirdCatalog>()
                .eq(onlyNormal, GameThirdCatalog::getStatus, GameThirdCatalog.STATUS_NORMAL)
                .eq(StringUtils.hasText(categoryCode), GameThirdCatalog::getCategoryCode,
                        categoryCode == null ? null : categoryCode.trim().toUpperCase())
                .orderByAsc(GameThirdCatalog::getSortOrder)
                .orderByAsc(GameThirdCatalog::getId);

        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(GameThirdCatalog::getGameName, kw)
                    .or()
                    .like(GameThirdCatalog::getGameCode, kw));
        }

        return catalogMapper.selectList(wrapper).stream().map(this::toCatalogVO).toList();
    }

    public ThirdLaunchVO launchThirdGame(ThirdLaunchReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        MemberBriefDTO member = memberQueryApi.getRequiredActiveMember(userId);
        memberQueryApi.checkNotBlacklisted(userId, "BETTING", "您已被限制投注，请联系客服");

        String mode = StringUtils.hasText(req.getMode()) ? req.getMode().trim().toUpperCase() : "REAL";
        if (!"REAL".equals(mode) && !"DEMO".equals(mode)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "mode 仅支持 REAL 或 DEMO");
        }
        if ("REAL".equals(mode)) {
            memberQueryApi.checkBetAllowed(userId);
        }

        String gameCode = req.getGameCode().trim().toUpperCase();
        GameThirdCatalog catalog = catalogMapper.selectOne(
                new LambdaQueryWrapper<GameThirdCatalog>()
                        .eq(GameThirdCatalog::getGameCode, gameCode)
        );
        if (catalog == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "游戏不存在");
        }
        if (!Objects.equals(catalog.getStatus(), GameThirdCatalog.STATUS_NORMAL)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "游戏维护中，暂不可进入");
        }
        GameCategory category = categoryMapper.selectOne(
                new LambdaQueryWrapper<GameCategory>()
                        .eq(GameCategory::getCategoryCode, catalog.getCategoryCode())
        );
        if (category == null || !Objects.equals(category.getStatus(), GameCategory.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该游戏大类维护中，暂不可进入");
        }
        GameProvider provider = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>()
                        .eq(GameProvider::getProviderCode, catalog.getProviderCode())
        );
        if (provider == null || !Objects.equals(provider.getStatus(), GameProvider.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该游戏厂商维护中，暂不可进入");
        }
        checkThirdProviderBlacklist(userId, provider.getProviderCode());

        if ("DEMO".equals(mode) && Objects.equals(catalog.getSupportDemo(), 0)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该游戏暂不支持试玩");
        }
        String device = StringUtils.hasText(req.getDevice()) ? req.getDevice().trim().toUpperCase() : "H5";

        String sessionId = "GS" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        localSessionCache.put(sessionId, userId);
        if (stringRedisTemplate != null) {
            try {
                stringRedisTemplate.opsForValue().set(
                        LAUNCH_SESSION_KEY_PREFIX + sessionId,
                        String.valueOf(userId),
                        Duration.ofHours(2)
                );
            } catch (Exception ignored) {
                // Redis 不可用时降级使用本地会话缓存
            }
        }

        ThirdGameProviderAdapter adapter = providerRegistry.getAdapter(provider);
        ThirdLaunchVO launchVO = adapter.launchGame(ThirdLaunchContext.builder()
                .userId(userId)
                .memberAccount(member.getAccount())
                .sessionId(sessionId)
                .mode(mode)
                .device(device)
                .returnUrl(req.getReturnUrl())
                .provider(provider)
                .catalog(catalog)
                .build());
        recordRecentPlay(userId, catalog.getGameCode());
        return launchVO;
    }

    public Long resolveSessionUserId(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            return null;
        }
        String key = sessionId.trim();
        Long cached = localSessionCache.get(key);
        if (cached != null) {
            return cached;
        }
        if (stringRedisTemplate != null) {
            try {
                String val = stringRedisTemplate.opsForValue().get(LAUNCH_SESSION_KEY_PREFIX + key);
                if (StringUtils.hasText(val)) {
                    return Long.parseLong(val.trim());
                }
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    @Transactional(rollbackFor = Exception.class)
    public ThirdRoundVO playSimRound(ThirdSimRoundReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        memberQueryApi.getRequiredActiveMember(userId);
        memberQueryApi.checkNotBlacklisted(userId, "BETTING", "您已被限制投注，请联系客服");
        memberQueryApi.checkBetAllowed(userId);

        String roundOrderNo = req.getRoundOrderNo().trim();
        String gameCode = req.getGameCode().trim().toUpperCase();

        GameThirdCatalog catalog = catalogMapper.selectOne(
                new LambdaQueryWrapper<GameThirdCatalog>()
                        .eq(GameThirdCatalog::getGameCode, gameCode)
        );
        if (catalog == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "游戏不存在");
        }
        if (!Objects.equals(catalog.getStatus(), GameThirdCatalog.STATUS_NORMAL)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "游戏维护中，暂不可进入");
        }
        GameCategory category = categoryMapper.selectOne(
                new LambdaQueryWrapper<GameCategory>()
                        .eq(GameCategory::getCategoryCode, catalog.getCategoryCode())
        );
        if (category == null || !Objects.equals(category.getStatus(), GameCategory.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该游戏大类维护中，暂不可进入");
        }
        GameProvider provider = providerMapper.selectOne(
                new LambdaQueryWrapper<GameProvider>()
                        .eq(GameProvider::getProviderCode, catalog.getProviderCode())
        );
        if (provider == null || !Objects.equals(provider.getStatus(), GameProvider.STATUS_ENABLED)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "该游戏厂商维护中，暂不可进入");
        }
        checkThirdProviderBlacklist(userId, provider.getProviderCode());

        GameThirdRound existing = roundMapper.selectOne(
                new LambdaQueryWrapper<GameThirdRound>()
                        .eq(GameThirdRound::getRoundOrderNo, roundOrderNo)
        );
        if (existing != null) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "局内单号已结算，请勿重复提交");
        }

        String requestedOutcome = StringUtils.hasText(req.getOutcome())
                ? req.getOutcome().trim().toUpperCase()
                : "RANDOM";
        boolean win = switch (requestedOutcome) {
            case "WIN" -> true;
            case "LOSE" -> false;
            case "RANDOM" -> RANDOM.nextBoolean();
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "outcome 仅支持 RANDOM/WIN/LOSE");
        };

        BigDecimal betAmount = req.getBetAmount().setScale(4, RoundingMode.HALF_UP);
        BigDecimal winAmount = win
                ? betAmount.multiply(SIM_WIN_ODDS).setScale(4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        String finalOutcome = win ? "WIN" : "LOSE";
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        GameThirdRound round = new GameThirdRound();
        round.setRoundOrderNo(roundOrderNo);
        round.setUserId(userId);
        round.setGameCode(catalog.getGameCode());
        round.setProviderCode(catalog.getProviderCode());
        round.setBetAmount(betAmount);
        round.setWinAmount(winAmount);
        round.setOutcome(finalOutcome);
        round.setStatus(GameThirdRound.STATUS_SETTLED);
        round.setCreateTime(now);
        try {
            roundMapper.insert(round);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "局内单号已结算，请勿重复提交");
        }

        walletMutationApi.deductForBet(
                userId,
                roundOrderNo,
                betAmount,
                betAmount,
                "三方试玩下注:" + catalog.getGameName()
        );
        if (win && winAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletMutationApi.creditForWin(
                    userId,
                    roundOrderNo,
                    winAmount,
                    "三方试玩派奖:" + catalog.getGameName()
            );
            eventPublisher.publishEvent(new GameWinSettledEvent(
                    roundOrderNo,
                    userId,
                    catalog.getGameCode(),
                    betAmount,
                    winAmount
            ));
        }

        eventPublisher.publishEvent(new BetSettledEvent(
                roundOrderNo,
                userId,
                catalog.getGameCode(),
                betAmount
        ));
        recordRecentPlay(userId, catalog.getGameCode());

        return toRoundVO(round);
    }

    public PageResult<H5BetHistoryVO> pageBetHistory(String type, long page, long size) {
        Long userId = SecurityUtils.getCurrentUserId();
        String normalizedType = StringUtils.hasText(type) ? type.trim().toUpperCase() : "ALL";
        if (!"ALL".equals(normalizedType) && !"LOTTERY".equals(normalizedType) && !"THIRD".equals(normalizedType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "type 仅支持 ALL/LOTTERY/THIRD");
        }
        long safePage = Math.max(page, 1L);
        long safeSize = Math.min(Math.max(size, 1L), 100L);
        long total = betHistoryMapper.countBetHistory(userId, normalizedType);
        if (total == 0) {
            return PageResult.of(Collections.emptyList(), 0L, safePage, safeSize);
        }
        long offset = (safePage - 1L) * safeSize;
        List<H5BetHistoryVO> records = betHistoryMapper.selectBetHistoryPage(userId, normalizedType, offset, safeSize);
        for (H5BetHistoryVO item : records) {
            BigDecimal bet = item.getBetAmount() != null ? item.getBetAmount() : BigDecimal.ZERO;
            BigDecimal win = item.getWinAmount() != null ? item.getWinAmount() : BigDecimal.ZERO;
            item.setNetAmount(win.subtract(bet));
            if ("LOTTERY".equals(item.getGameType())) {
                item.setGameName(resolveLotteryName(item.getGameCode()));
            }
        }
        return PageResult.of(records, total, safePage, safeSize);
    }

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> toggleFavorite(String gameCode) {
        Long userId = SecurityUtils.getCurrentUserId();
        String normalizedCode = gameCode.trim().toUpperCase();
        GameThirdCatalog catalog = catalogMapper.selectOne(
                new LambdaQueryWrapper<GameThirdCatalog>().eq(GameThirdCatalog::getGameCode, normalizedCode)
        );
        if (catalog == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "游戏不存在");
        }

        MemberGameFavorite existing = favoriteMapper.selectOne(
                new LambdaQueryWrapper<MemberGameFavorite>()
                        .eq(MemberGameFavorite::getUserId, userId)
                        .eq(MemberGameFavorite::getGameCode, normalizedCode)
        );
        boolean favorited;
        if (existing != null) {
            favoriteMapper.deleteById(existing.getId());
            favorited = false;
        } else {
            MemberGameFavorite entity = new MemberGameFavorite();
            entity.setUserId(userId);
            entity.setGameCode(normalizedCode);
            entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
            try {
                favoriteMapper.insert(entity);
            } catch (DuplicateKeyException ignored) {
                // 并发收藏忽略重复
            }
            favorited = true;
        }
        return Map.of("gameCode", normalizedCode, "favorited", favorited);
    }

    public Map<String, List<String>> getFavoritesAndRecent() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<String> favoriteCodes = favoriteMapper.selectList(
                new LambdaQueryWrapper<MemberGameFavorite>()
                        .eq(MemberGameFavorite::getUserId, userId)
                        .orderByDesc(MemberGameFavorite::getCreatedAt)
                        .orderByDesc(MemberGameFavorite::getId)
        ).stream().map(MemberGameFavorite::getGameCode).toList();

        List<String> recentCodes = recentMapper.selectList(
                new LambdaQueryWrapper<MemberGameRecent>()
                        .eq(MemberGameRecent::getUserId, userId)
                        .orderByDesc(MemberGameRecent::getPlayedAt)
                        .orderByDesc(MemberGameRecent::getId)
                        .last("LIMIT 20")
        ).stream().map(MemberGameRecent::getGameCode).toList();

        return Map.of("favoriteCodes", favoriteCodes, "recentCodes", recentCodes);
    }

    private void recordRecentPlay(Long userId, String gameCode) {
        if (userId == null || !StringUtils.hasText(gameCode)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int updated = recentMapper.update(
                null,
                new LambdaUpdateWrapper<MemberGameRecent>()
                        .eq(MemberGameRecent::getUserId, userId)
                        .eq(MemberGameRecent::getGameCode, gameCode)
                        .set(MemberGameRecent::getPlayedAt, now)
        );
        if (updated > 0) {
            return;
        }
        MemberGameRecent recent = new MemberGameRecent();
        recent.setUserId(userId);
        recent.setGameCode(gameCode);
        recent.setPlayedAt(now);
        try {
            recentMapper.insert(recent);
        } catch (DuplicateKeyException ex) {
            recentMapper.update(
                    null,
                    new LambdaUpdateWrapper<MemberGameRecent>()
                            .eq(MemberGameRecent::getUserId, userId)
                            .eq(MemberGameRecent::getGameCode, gameCode)
                            .set(MemberGameRecent::getPlayedAt, now)
            );
        }
    }

    private String resolveLotteryName(String gameKind) {
        if (!StringUtils.hasText(gameKind)) {
            return "";
        }
        return switch (gameKind.trim().toUpperCase()) {
            case "PK10" -> "极速赛车";
            case "SSC" -> "极速时时彩";
            case "K3" -> "极速快三";
            case "LHC" -> "极速六合彩";
            case "DRAGON_TIGER" -> "龙虎斗";
            case "FT" -> "幸运飞艇";
            default -> gameKind;
        };
    }

    public PageResult<ThirdRoundVO> pageMyRounds(PageQuery query) {
        Long userId = SecurityUtils.getCurrentUserId();
        Page<GameThirdRound> page = roundMapper.selectPage(
                new Page<>(query.getPageNo(), query.getPageSize()),
                new LambdaQueryWrapper<GameThirdRound>()
                        .eq(GameThirdRound::getUserId, userId)
                        .orderByDesc(GameThirdRound::getId)
        );
        return PageResult.of(
                page.getRecords().stream().map(this::toRoundVO).toList(),
                page.getTotal(),
                page.getCurrent(),
                page.getSize()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createCatalog(AdminCatalogSaveReq req) {
        validateCatalogStatus(req.getStatus());
        String gameCode = req.getGameCode().trim().toUpperCase();
        String categoryCode = req.getCategoryCode().trim().toUpperCase();
        String providerCode = req.getProviderCode().trim().toUpperCase();
        validateCategoryAndProviderExists(categoryCode, providerCode);

        if (catalogMapper.selectCount(new LambdaQueryWrapper<GameThirdCatalog>()
                .eq(GameThirdCatalog::getGameCode, gameCode)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏编码已存在: " + gameCode);
        }

        GameThirdCatalog entity = new GameThirdCatalog();
        entity.setGameCode(gameCode);
        entity.setCategoryCode(categoryCode);
        entity.setProviderCode(providerCode);
        entity.setGameName(req.getGameName().trim());
        entity.setCoverUrl(req.getCoverUrl() == null ? "" : req.getCoverUrl().trim());
        entity.setStatus(req.getStatus());
        entity.setSortOrder(req.getSortOrder());
        entity.setExternalGameId(StringUtils.hasText(req.getExternalGameId()) ? req.getExternalGameId().trim() : gameCode);
        entity.setSupportDemo(req.getSupportDemo() == null ? 1 : req.getSupportDemo());
        entity.setDeviceType(StringUtils.hasText(req.getDeviceType()) ? req.getDeviceType().trim().toUpperCase() : "ALL");
        try {
            catalogMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏编码已存在: " + gameCode);
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateCatalog(Long id, AdminCatalogSaveReq req) {
        validateCatalogStatus(req.getStatus());
        GameThirdCatalog entity = catalogMapper.selectById(id);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方游戏不存在");
        }
        String gameCode = req.getGameCode().trim().toUpperCase();
        String categoryCode = req.getCategoryCode().trim().toUpperCase();
        String providerCode = req.getProviderCode().trim().toUpperCase();
        validateCategoryAndProviderExists(categoryCode, providerCode);

        if (!gameCode.equals(entity.getGameCode()) && catalogMapper.selectCount(
                new LambdaQueryWrapper<GameThirdCatalog>()
                        .eq(GameThirdCatalog::getGameCode, gameCode)
                        .ne(GameThirdCatalog::getId, id)) > 0) {
            throw new BizException(ErrorCode.DUPLICATE_DATA, "游戏编码已存在: " + gameCode);
        }

        entity.setGameCode(gameCode);
        entity.setCategoryCode(categoryCode);
        entity.setProviderCode(providerCode);
        entity.setGameName(req.getGameName().trim());
        entity.setCoverUrl(req.getCoverUrl() == null ? "" : req.getCoverUrl().trim());
        entity.setStatus(req.getStatus());
        entity.setSortOrder(req.getSortOrder());
        if (req.getExternalGameId() != null) {
            entity.setExternalGameId(req.getExternalGameId().trim());
        }
        if (req.getSupportDemo() != null) {
            entity.setSupportDemo(req.getSupportDemo());
        }
        if (StringUtils.hasText(req.getDeviceType())) {
            entity.setDeviceType(req.getDeviceType().trim().toUpperCase());
        }
        catalogMapper.updateById(entity);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateCatalogStatus(Long id, AdminCatalogStatusReq req) {
        validateCatalogStatus(req.getStatus());
        GameThirdCatalog catalog = catalogMapper.selectById(id);
        if (catalog == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "三方游戏不存在");
        }
        catalog.setStatus(req.getStatus());
        catalogMapper.updateById(catalog);
    }

    public BatchActionResultVO batchUpdateCatalogStatus(AdminCatalogBatchStatusReq req) {
        if (req.getIds() == null || req.getIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_ERROR, "请选择要操作的游戏");
        }
        if (req.getIds().size() > 100) {
            throw new BizException(ErrorCode.PARAM_ERROR, "单次批量操作最多支持 100 条");
        }
        validateCatalogStatus(req.getStatus());
        List<BatchActionResultVO.ItemResult> results = new ArrayList<>();
        for (Long id : req.getIds()) {
            try {
                GameThirdCatalog catalog = catalogMapper.selectById(id);
                if (catalog == null) {
                    results.add(BatchActionResultVO.ItemResult.fail(id, "三方游戏不存在"));
                    continue;
                }
                catalog.setStatus(req.getStatus());
                catalogMapper.updateById(catalog);
                results.add(BatchActionResultVO.ItemResult.ok(id, "更新成功"));
            } catch (Exception ex) {
                results.add(BatchActionResultVO.ItemResult.fail(id, ex.getMessage()));
            }
        }
        return BatchActionResultVO.of(results);
    }

    private void validateCatalogStatus(Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "状态值仅支持 0(维护) 或 1(正常)");
        }
    }

    private void validateCategoryAndProviderExists(String categoryCode, String providerCode) {
        if (categoryMapper.selectCount(new LambdaQueryWrapper<GameCategory>()
                .eq(GameCategory::getCategoryCode, categoryCode)) == 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "游戏大类编码不存在: " + categoryCode);
        }
        if (providerMapper.selectCount(new LambdaQueryWrapper<GameProvider>()
                .eq(GameProvider::getProviderCode, providerCode)) == 0) {
            throw new BizException(ErrorCode.PARAM_ERROR, "三方厂商编码不存在: " + providerCode);
        }
    }

    private ThirdCatalogVO toCatalogVO(GameThirdCatalog c) {
        ThirdCatalogVO vo = new ThirdCatalogVO();
        vo.setId(c.getId());
        vo.setGameCode(c.getGameCode());
        vo.setProviderCode(c.getProviderCode());
        vo.setCategoryCode(c.getCategoryCode());
        vo.setGameName(c.getGameName());
        vo.setCoverUrl(c.getCoverUrl());
        vo.setStatus(c.getStatus());
        vo.setSortOrder(c.getSortOrder());
        vo.setExternalGameId(c.getExternalGameId());
        vo.setSupportDemo(c.getSupportDemo());
        vo.setDeviceType(c.getDeviceType());
        return vo;
    }

    private ThirdRoundVO toRoundVO(GameThirdRound r) {
        ThirdRoundVO vo = new ThirdRoundVO();
        vo.setId(r.getId());
        vo.setRoundOrderNo(r.getRoundOrderNo());
        vo.setUserId(r.getUserId());
        vo.setGameCode(r.getGameCode());
        vo.setProviderCode(r.getProviderCode());
        vo.setBetAmount(r.getBetAmount());
        vo.setWinAmount(r.getWinAmount());
        vo.setOutcome(r.getOutcome());
        vo.setStatus(r.getStatus());
        vo.setExternalRoundId(r.getExternalRoundId());
        vo.setExternalTxId(r.getExternalTxId());
        vo.setSessionId(r.getSessionId());
        vo.setValidBetAmount(r.getValidBetAmount());
        vo.setCurrency(r.getCurrency());
        vo.setSettleTime(r.getSettleTime());
        vo.setCreateTime(r.getCreateTime());
        return vo;
    }

    private void checkThirdProviderBlacklist(Long userId, String providerCode) {
        if (userId == null || !StringUtils.hasText(providerCode)) {
            return;
        }
        String normalizedProvider = providerCode.trim().toUpperCase();
        Long count = blacklistMapper.selectCount(
                new LambdaQueryWrapper<GameThirdBlacklist>()
                        .eq(GameThirdBlacklist::getUserId, userId)
                        .in(GameThirdBlacklist::getProviderCode, normalizedProvider, GameThirdBlacklist.PROVIDER_ALL)
        );
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "您已被限制进入该游戏场馆");
        }
    }
}
