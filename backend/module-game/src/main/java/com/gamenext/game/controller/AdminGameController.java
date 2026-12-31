package com.gamenext.game.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.game.dto.*;
import com.gamenext.game.gateway.transfer.TransferConnectionResult;
import com.gamenext.game.gateway.transfer.TransferGameOrchestrator;
import com.gamenext.game.service.AdminGameConfigService;
import com.gamenext.game.service.AdminThirdLegacyService;
import com.gamenext.game.service.LotteryEngineService;
import com.gamenext.game.service.ThirdGameService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/game")
@RequiredArgsConstructor
public class AdminGameController {

    private final LotteryEngineService lotteryEngineService;
    private final ThirdGameService thirdGameService;
    private final AdminGameConfigService adminGameConfigService;
    private final AdminThirdLegacyService adminThirdLegacyService;
    private final TransferGameOrchestrator transferGameOrchestrator;

    @PreAuthorize("@perm.has('game:issue:list')")
    @GetMapping("/lottery/issues")
    public Result<PageResult<LotteryIssueVO>> issues(@Valid AdminIssuePageQuery query) {
        return Result.ok(lotteryEngineService.pageAdminIssues(query));
    }

    @AuditLog(module = "游戏管理", action = "预设开奖结果")
    @PreAuthorize("@perm.has('game:issue:preset')")
    @PostMapping("/lottery/issues/{id}/preset")
    public Result<Void> preset(@PathVariable("id") Long id,
                               @Valid @RequestBody AdminPresetIssueReq req) {
        lotteryEngineService.presetIssue(id, req);
        return Result.ok();
    }

    @AuditLog(module = "游戏管理", action = "手动立即开奖")
    @PreAuthorize("@perm.has('game:issue:draw')")
    @PostMapping("/lottery/issues/{id}/draw-now")
    public Result<Void> drawNow(@PathVariable("id") Long id) {
        lotteryEngineService.drawNow(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('game:bet:list')")
    @GetMapping("/lottery/bets")
    public Result<PageResult<LotteryBetVO>> bets(@Valid AdminBetPageQuery query) {
        return Result.ok(lotteryEngineService.pageAdminBets(query));
    }

    @AuditLog(module = "游戏管理", action = "导出彩票注单CSV")
    @PreAuthorize("@perm.has('game:bet:list')")
    @GetMapping("/lottery/bets/export")
    public void exportLotteryBets(AdminBetPageQuery query, HttpServletResponse response) throws IOException {
        lotteryEngineService.exportAdminBetsCsv(query, response);
    }

    @PreAuthorize("@perm.has('game:catalog:list')")
    @GetMapping("/third/catalog")
    public Result<List<ThirdCatalogVO>> catalog(
            @RequestParam(name = "categoryCode", required = false) String categoryCode,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.ok(thirdGameService.listCatalog(categoryCode, keyword));
    }

    @AuditLog(module = "游戏管理", action = "新增三方游戏")
    @PreAuthorize("@perm.has('game:catalog:save')")
    @PostMapping("/third/catalog")
    public Result<Long> createCatalog(@Valid @RequestBody AdminCatalogSaveReq req) {
        return Result.ok(thirdGameService.createCatalog(req));
    }

    @AuditLog(module = "游戏管理", action = "编辑三方游戏")
    @PreAuthorize("@perm.has('game:catalog:save')")
    @PutMapping("/third/catalog/{id}")
    public Result<Void> updateCatalog(@PathVariable("id") Long id,
                                      @Valid @RequestBody AdminCatalogSaveReq req) {
        thirdGameService.updateCatalog(id, req);
        return Result.ok();
    }

    @AuditLog(module = "游戏管理", action = "修改三方游戏状态")
    @PreAuthorize("@perm.has('game:catalog:status')")
    @PostMapping("/third/catalog/{id}/status")
    public Result<Void> updateCatalogStatus(@PathVariable("id") Long id,
                                            @Valid @RequestBody AdminCatalogStatusReq req) {
        thirdGameService.updateCatalogStatus(id, req);
        return Result.ok();
    }

    @AuditLog(module = "游戏管理", action = "批量修改三方游戏状态")
    @PreAuthorize("@perm.has('game:catalog:status')")
    @PostMapping("/third/catalog/batch-status")
    public Result<BatchActionResultVO> batchUpdateCatalogStatus(@Valid @RequestBody AdminCatalogBatchStatusReq req) {
        return Result.ok(thirdGameService.batchUpdateCatalogStatus(req));
    }

    @PreAuthorize("@perm.has('game:category:list')")
    @GetMapping("/categories")
    public Result<List<GameCategoryVO>> categories(@RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(adminGameConfigService.listCategories(status));
    }

    @AuditLog(module = "游戏管理", action = "新增游戏大类")
    @PreAuthorize("@perm.has('game:category:save')")
    @PostMapping("/categories")
    public Result<Long> createCategory(@Valid @RequestBody AdminCategorySaveReq req) {
        return Result.ok(adminGameConfigService.createCategory(req));
    }

    @AuditLog(module = "游戏管理", action = "编辑游戏大类")
    @PreAuthorize("@perm.has('game:category:save')")
    @PutMapping("/categories/{id}")
    public Result<Void> updateCategory(@PathVariable("id") Long id,
                                       @Valid @RequestBody AdminCategorySaveReq req) {
        adminGameConfigService.updateCategory(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('game:provider:list')")
    @GetMapping("/providers")
    public Result<List<GameProviderVO>> providers(@RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(adminGameConfigService.listProviders(status));
    }

    @AuditLog(module = "游戏管理", action = "新增三方厂商")
    @PreAuthorize("@perm.has('game:provider:save')")
    @PostMapping("/providers")
    public Result<Long> createProvider(@Valid @RequestBody AdminProviderSaveReq req) {
        return Result.ok(adminGameConfigService.createProvider(req));
    }

    @AuditLog(module = "游戏管理", action = "编辑三方厂商")
    @PreAuthorize("@perm.has('game:provider:save')")
    @PutMapping("/providers/{id}")
    public Result<Void> updateProvider(@PathVariable("id") Long id,
                                       @Valid @RequestBody AdminProviderSaveReq req) {
        adminGameConfigService.updateProvider(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('game:play:list')")
    @GetMapping("/lottery/rooms")
    public Result<List<LotteryRoomConfigVO>> lotteryRooms(
            @RequestParam(name = "gameKind", required = false) String gameKind,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(adminGameConfigService.listLotteryRooms(gameKind, status));
    }

    @AuditLog(module = "游戏管理", action = "编辑彩票房间配置")
    @PreAuthorize("@perm.has('game:play:save')")
    @PutMapping("/lottery/rooms/{id}")
    public Result<Void> updateLotteryRoom(@PathVariable("id") Long id,
                                          @Valid @RequestBody AdminLotteryRoomSaveReq req) {
        adminGameConfigService.updateLotteryRoom(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('game:play:list')")
    @GetMapping("/lottery/plays")
    public Result<List<LotteryPlayConfigVO>> lotteryPlays(
            @RequestParam(name = "gameKind", required = false) String gameKind,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(adminGameConfigService.listLotteryPlays(gameKind, status));
    }

    @AuditLog(module = "游戏管理", action = "编辑彩票玩法赔率")
    @PreAuthorize("@perm.has('game:play:save')")
    @PutMapping("/lottery/plays/{id}")
    public Result<Void> updateLotteryPlay(@PathVariable("id") Long id,
                                          @Valid @RequestBody AdminLotteryPlaySaveReq req) {
        adminGameConfigService.updateLotteryPlay(id, req);
        return Result.ok();
    }

    @AuditLog(module = "游戏管理", action = "批量更新彩票玩法")
    @PreAuthorize("@perm.has('game:play:save')")
    @PostMapping("/lottery/plays/batch-update")
    public Result<Map<String, Object>> batchUpdateLotteryPlays(@Valid @RequestBody AdminLotteryPlayBatchUpdateReq req) {
        return Result.ok(adminGameConfigService.batchUpdateLotteryPlays(req));
    }

    @AuditLog(module = "游戏管理", action = "同步彩种玩法配置")
    @PreAuthorize("@perm.has('game:play:save')")
    @PostMapping("/lottery/plays/sync-kind")
    public Result<Map<String, Object>> syncLotteryPlayKind(@Valid @RequestBody AdminLotteryPlaySyncKindReq req) {
        return Result.ok(adminGameConfigService.syncLotteryPlayKind(req));
    }

    @PreAuthorize("@perm.has('game:winrate:list')")
    @GetMapping("/win-rates")
    public Result<List<LotteryWinRateConfigVO>> winRates() {
        return Result.ok(adminGameConfigService.listWinRates());
    }

    @AuditLog(module = "游戏管理", action = "编辑彩票控盘配置")
    @PreAuthorize("@perm.has('game:winrate:save')")
    @PutMapping("/win-rates/{id}")
    public Result<Void> updateWinRate(@PathVariable("id") Long id,
                                      @Valid @RequestBody AdminWinRateSaveReq req) {
        adminGameConfigService.updateWinRate(id, req);
        return Result.ok();
    }

    @GetMapping("/third-error-logs")
    @PreAuthorize("@perm.has('game:errorlog:list') or @perm.has('game:catalog:list')")
    public Result<PageResult<ThirdErrorLogVO>> thirdErrorLogs(@Valid ThirdErrorLogQuery query) {
        return Result.ok(adminGameConfigService.pageThirdErrorLogs(query));
    }

    // ==================== Spec 32：三方注单明细 / 余额回收 / 波场区块溯源 ====================

    @GetMapping("/third/bets")
    @PreAuthorize("@perm.has('game:thirdbet:list')")
    public Result<PageResult<ThirdBetVO>> thirdBets(@Valid ThirdBetPageQuery query) {
        return Result.ok(adminThirdLegacyService.pageThirdBets(query));
    }

    @AuditLog(module = "游戏管理", action = "导出三方注单CSV")
    @PreAuthorize("@perm.has('game:thirdbet:list')")
    @GetMapping("/third/bets/export")
    public void exportThirdBets(ThirdBetPageQuery query, HttpServletResponse response) throws IOException {
        adminThirdLegacyService.exportThirdBetsCsv(query, response);
    }

    @GetMapping("/third/txs")
    @PreAuthorize("@perm.has('game:thirdbet:list')")
    public Result<PageResult<ThirdTxVO>> thirdTxs(@Valid ThirdTxPageQuery query) {
        return Result.ok(adminThirdLegacyService.pageThirdTxs(query));
    }

    @GetMapping("/third/stranded-balances")
    @PreAuthorize("@perm.has('game:recovery:list')")
    public Result<PageResult<ThirdStrandedBalanceVO>> strandedBalances(@Valid StrandedBalancePageQuery query) {
        return Result.ok(adminThirdLegacyService.pageStrandedBalances(query));
    }

    @AuditLog(module = "游戏管理", action = "回收三方滞留余额")
    @PreAuthorize("@perm.has('game:recovery:exec')")
    @PostMapping("/third/recover-balance")
    public Result<Map<String, Object>> recoverBalance(@Valid @RequestBody RecoverBalanceReq req) {
        return Result.ok(adminThirdLegacyService.recoverBalance(req));
    }

    @GetMapping("/third/recovery-logs")
    @PreAuthorize("@perm.has('game:recovery:list')")
    public Result<PageResult<ThirdRecoveryLogVO>> recoveryLogs(@Valid ThirdRecoveryLogPageQuery query) {
        return Result.ok(adminThirdLegacyService.pageRecoveryLogs(query));
    }

    @GetMapping("/lottery/trx-blocks")
    @PreAuthorize("@perm.has('game:trxblock:list')")
    public Result<PageResult<TrxBlockVO>> trxBlocks(@Valid TrxBlockPageQuery query) {
        return Result.ok(adminThirdLegacyService.pageTrxBlocks(query));
    }

    // ==================== Spec 36：三方厂商级黑名单与大额盈利告警 ====================

    @GetMapping("/third/blacklist")
    @PreAuthorize("@perm.has('game:thirdrisk:list')")
    public Result<PageResult<ThirdBlacklistVO>> thirdBlacklist(@Valid ThirdBlacklistPageQuery query) {
        return Result.ok(adminThirdLegacyService.pageThirdBlacklist(query));
    }

    @AuditLog(module = "游戏管理", action = "新增三方厂商黑名单")
    @PreAuthorize("@perm.has('game:thirdrisk:save')")
    @PostMapping("/third/blacklist")
    public Result<Long> addThirdBlacklist(@Valid @RequestBody ThirdBlacklistSaveReq req) {
        return Result.ok(adminThirdLegacyService.addThirdBlacklist(req));
    }

    @AuditLog(module = "游戏管理", action = "移除三方厂商黑名单")
    @PreAuthorize("@perm.has('game:thirdrisk:save')")
    @DeleteMapping("/third/blacklist/{id}")
    public Result<Void> removeThirdBlacklist(@PathVariable("id") Long id) {
        adminThirdLegacyService.removeThirdBlacklist(id);
        return Result.ok();
    }

    @GetMapping("/third/high-win-alerts")
    @PreAuthorize("@perm.has('game:thirdrisk:list')")
    public Result<PageResult<ThirdHighWinAlertVO>> highWinAlerts(@Valid ThirdHighWinAlertQuery query) {
        return Result.ok(adminThirdLegacyService.pageHighWinAlerts(query));
    }

    // ==================== Spec 41：Transfer 统一调度底座 ====================

    @AuditLog(module = "游戏管理", action = "同步三方游戏目录")
    @PreAuthorize("@perm.has('game:provider:save')")
    @PostMapping("/providers/{code}/sync-games")
    public Result<Map<String, Object>> syncProviderGames(@PathVariable("code") String code) {
        return Result.ok(transferGameOrchestrator.syncGames(code));
    }

    @AuditLog(module = "游戏管理", action = "手动拉取三方注单")
    @PreAuthorize("@perm.has('game:provider:save')")
    @PostMapping("/providers/{code}/pull-orders")
    public Result<Map<String, Object>> pullProviderOrders(
            @PathVariable("code") String code,
            @RequestBody(required = false) AdminPullOrdersReq req) {
        return Result.ok(transferGameOrchestrator.pullOrders(
                code,
                req == null ? null : req.getStartTime(),
                req == null ? null : req.getEndTime()
        ));
    }

    @PreAuthorize("@perm.has('game:provider:save')")
    @PostMapping("/providers/{code}/test-connection")
    public Result<TransferConnectionResult> testProviderConnection(@PathVariable("code") String code) {
        return Result.ok(transferGameOrchestrator.testConnection(code));
    }
}
