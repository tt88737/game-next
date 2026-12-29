package com.gamenext.game.controller;

import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.game.dto.*;
import com.gamenext.game.service.AdminGameConfigService;
import com.gamenext.game.service.LotteryEngineService;
import com.gamenext.game.service.ThirdGameService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/h5/game")
@RequiredArgsConstructor
public class H5GameController {

    private final LotteryEngineService lotteryEngineService;
    private final ThirdGameService thirdGameService;
    private final AdminGameConfigService adminGameConfigService;

    @GetMapping("/lottery/meta")
    public Result<H5LotteryMetaVO> lotteryMeta(
            @RequestParam(name = "gameKind", required = false) String gameKind) {
        return Result.ok(adminGameConfigService.getH5LotteryMeta(gameKind));
    }

    @GetMapping("/lottery/current")
    public Result<LotteryCurrentVO> current(@RequestParam(name = "roomCode", defaultValue = "101") String roomCode) {
        return Result.ok(lotteryEngineService.getCurrentInfo(roomCode));
    }

    @GetMapping("/lottery/history")
    public Result<PageResult<LotteryIssueVO>> history(@Valid LotteryHistoryQuery query) {
        return Result.ok(lotteryEngineService.pageHistory(query));
    }

    @GetMapping("/lottery/long-dragon")
    public Result<List<LongDragonVO>> longDragon() {
        return Result.ok(lotteryEngineService.listLongDragon());
    }

    @PostMapping("/lottery/bet")
    public Result<LotteryBetVO> bet(@Valid @RequestBody LotteryBetReq req) {
        return Result.ok(lotteryEngineService.placeBet(req));
    }

    @GetMapping("/lottery/my-bets")
    public Result<PageResult<LotteryBetVO>> myBets(@Valid LotteryMyBetsQuery query) {
        return Result.ok(lotteryEngineService.pageMyBets(query));
    }

    @GetMapping("/third/meta")
    public Result<H5ThirdMetaVO> thirdMeta() {
        return Result.ok(adminGameConfigService.getH5ThirdMeta());
    }

    @GetMapping("/third/catalog")
    public Result<List<ThirdCatalogVO>> catalog(
            @RequestParam(name = "categoryCode", required = false) String categoryCode,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.ok(thirdGameService.listH5Catalog(categoryCode, keyword));
    }

    @PostMapping("/third/launch")
    public Result<ThirdLaunchVO> launch(@Valid @RequestBody ThirdLaunchReq req) {
        return Result.ok(thirdGameService.launchThirdGame(req));
    }

    @PostMapping("/third/sim-round")
    public Result<ThirdRoundVO> simRound(@Valid @RequestBody ThirdSimRoundReq req) {
        return Result.ok(thirdGameService.playSimRound(req));
    }

    @GetMapping("/third/my-rounds")
    public Result<PageResult<ThirdRoundVO>> myRounds(@Valid PageQuery query) {
        return Result.ok(thirdGameService.pageMyRounds(query));
    }

    @GetMapping("/bet-history")
    public Result<PageResult<H5BetHistoryVO>> betHistory(
            @RequestParam(name = "type", required = false, defaultValue = "ALL") String type,
            @RequestParam(name = "page", required = false, defaultValue = "1") long page,
            @RequestParam(name = "size", required = false, defaultValue = "15") long size) {
        return Result.ok(thirdGameService.pageBetHistory(type, page, size));
    }

    @PostMapping("/third/favorite")
    public Result<Map<String, Object>> toggleFavorite(@Valid @RequestBody ThirdFavoriteReq req) {
        return Result.ok(thirdGameService.toggleFavorite(req.getGameCode()));
    }

    @GetMapping("/third/favorites-recent")
    public Result<Map<String, List<String>>> favoritesRecent() {
        return Result.ok(thirdGameService.getFavoritesAndRecent());
    }
}
