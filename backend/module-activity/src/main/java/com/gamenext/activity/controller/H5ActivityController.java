package com.gamenext.activity.controller;

import com.gamenext.activity.dto.FirstLossBackInfoVO;
import com.gamenext.activity.dto.GiftCodeRedeemReq;
import com.gamenext.activity.dto.H5ReliefInfoVO;
import com.gamenext.activity.dto.H5TaskItemVO;
import com.gamenext.activity.dto.NewUserApplyReq;
import com.gamenext.activity.dto.NewUserClaimReq;
import com.gamenext.activity.dto.PddWheelInfoVO;
import com.gamenext.activity.dto.SuperJackpotVO;
import com.gamenext.activity.service.ActivityService;
import com.gamenext.activity.service.FirstRechargeLossBackService;
import com.gamenext.activity.service.GiftCodeService;
import com.gamenext.activity.service.Marketing1to1Service;
import com.gamenext.activity.service.PddWheelService;
import com.gamenext.activity.service.SuperJackpotService;
import com.gamenext.activity.service.TaskReliefService;
import com.gamenext.common.result.Result;
import com.gamenext.common.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

@RestController
@RequestMapping("/api/v1/h5/activity")
@RequiredArgsConstructor
public class H5ActivityController {

    private static final int INSTALL_IP_LOCK_STRIPES = 64;
    private static final ReentrantLock[] INSTALL_IP_LOCKS = initLocks(INSTALL_IP_LOCK_STRIPES);

    private static ReentrantLock[] initLocks(int size) {
        ReentrantLock[] locks = new ReentrantLock[size];
        for (int i = 0; i < size; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

    private final ActivityService activityService;
    private final GiftCodeService giftCodeService;
    private final PddWheelService pddWheelService;
    private final TaskReliefService taskReliefService;
    private final SuperJackpotService superJackpotService;
    private final Marketing1to1Service marketing1to1Service;
    private final FirstRechargeLossBackService firstRechargeLossBackService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/check-in/info")
    public Result<Map<String, Object>> checkInInfo() {
        return Result.ok(activityService.getCheckInInfo());
    }

    @PostMapping("/check-in/claim")
    public Result<Map<String, Object>> claimCheckIn() {
        return Result.ok(activityService.claimCheckIn());
    }

    @PostMapping("/check-in/makeup")
    public Result<Map<String, Object>> makeupCheckIn() {
        return Result.ok(activityService.makeupCheckIn());
    }

    @PostMapping("/app-install-bonus/claim")
    public Result<Map<String, Object>> claimAppInstallBonus(HttpServletRequest request) {
        String clientMode = request.getHeader("X-Client-Mode");
        String deviceFp = request.getHeader("X-Device-Fp");
        String rawIp = clientIpResolver.resolve(request);
        String claimIp = (rawIp != null && rawIp.length() > 64) ? rawIp.substring(0, 64) : rawIp;
        // 在事务边界外按 IP 分段加锁，保证同 IP COUNT(*) 限频在前一事务完全提交后执行
        String lockKey = (claimIp == null || claimIp.isBlank()) ? "__EMPTY_IP__" : claimIp;
        ReentrantLock lock = INSTALL_IP_LOCKS[Math.floorMod(lockKey.hashCode(), INSTALL_IP_LOCK_STRIPES)];
        lock.lock();
        try {
            return Result.ok(activityService.claimAppInstallBonus(clientMode, deviceFp, claimIp));
        } finally {
            lock.unlock();
        }
    }

    @GetMapping("/first-recharge/info")
    public Result<Map<String, Object>> firstRechargeInfo() {
        return Result.ok(activityService.getFirstRechargeInfo());
    }

    @PostMapping("/first-recharge/claim")
    public Result<Map<String, Object>> claimFirstRecharge() {
        return Result.ok(activityService.claimFirstRecharge());
    }

    @GetMapping("/turntable/info")
    public Result<Map<String, Object>> turntableInfo() {
        return Result.ok(activityService.getTurntableInfo());
    }

    @PostMapping("/turntable/spin")
    public Result<Map<String, Object>> spinTurntable() {
        return Result.ok(activityService.spinTurntable());
    }

    @GetMapping("/new-user/list")
    public Result<Map<String, Object>> newUserList() {
        return Result.ok(activityService.listNewUserGifts());
    }

    @PostMapping("/new-user/apply")
    public Result<Map<String, Object>> applyNewUser(@Valid @RequestBody NewUserApplyReq req) {
        return Result.ok(activityService.applyNewUserGift(req));
    }

    @PostMapping("/new-user/claim")
    public Result<Map<String, Object>> claimNewUser(@Valid @RequestBody NewUserClaimReq req) {
        return Result.ok(activityService.claimNewUserGift(req));
    }

    @GetMapping("/championship/list")
    public Result<List<Map<String, Object>>> championshipList() {
        return Result.ok(activityService.listH5Championships());
    }

    @PostMapping("/championship/{id}/apply")
    public Result<Void> applyChampionship(@PathVariable("id") Long id) {
        activityService.applyChampionship(id);
        return Result.ok();
    }

    @GetMapping("/championship/{id}/ranks")
    public Result<List<Map<String, Object>>> championshipRanks(@PathVariable("id") Long id) {
        return Result.ok(activityService.getChampionshipRanks(id));
    }

    @GetMapping("/championship/{id}/detail")
    public Result<Map<String, Object>> championshipDetail(@PathVariable("id") Long id) {
        return Result.ok(activityService.getChampionshipDetail(id));
    }

    // ======================== Phase B：口令红包 / 邀请转盘 / 任务 / 救济金 ========================

    @PostMapping("/gift-codes/redeem")
    public Result<Map<String, Object>> redeemGiftCode(@Valid @RequestBody GiftCodeRedeemReq req) {
        return Result.ok(giftCodeService.redeemGiftCode(req.getCode()));
    }

    @GetMapping("/pdd-wheel/info")
    public Result<PddWheelInfoVO> pddWheelInfo() {
        return Result.ok(pddWheelService.getInfo());
    }

    @PostMapping("/pdd-wheel/spin")
    public Result<PddWheelInfoVO> spinPddWheel() {
        return Result.ok(pddWheelService.spin());
    }

    @PostMapping("/pdd-wheel/claim")
    public Result<Map<String, Object>> claimPddWheel() {
        return Result.ok(pddWheelService.claim());
    }

    @GetMapping("/tasks")
    public Result<List<H5TaskItemVO>> listTasks() {
        return Result.ok(taskReliefService.listH5Tasks());
    }

    @PostMapping("/tasks/{id}/claim")
    public Result<Map<String, Object>> claimTask(@PathVariable("id") Long id) {
        return Result.ok(taskReliefService.claimTask(id));
    }

    @GetMapping("/relief/info")
    public Result<H5ReliefInfoVO> reliefInfo() {
        return Result.ok(taskReliefService.getH5ReliefInfo());
    }

    @PostMapping("/relief/claim")
    public Result<Map<String, Object>> claimRelief() {
        return Result.ok(taskReliefService.claimRelief());
    }

    // ======================== Phase D：绑卡送礼与老会员回归 ========================

    @GetMapping("/special-bonuses")
    public Result<Map<String, Object>> specialBonuses() {
        return Result.ok(activityService.getSpecialBonuses());
    }

    @PostMapping("/bind-card/claim")
    public Result<Map<String, Object>> claimBindCard() {
        return Result.ok(activityService.claimBindCardBonus());
    }

    @PostMapping("/return-bonus/claim")
    public Result<Map<String, Object>> claimReturnBonus() {
        return Result.ok(activityService.claimReturnBonus());
    }

    // ======================== P1 超级大奖 (SuperJackpot) ========================

    @GetMapping("/super-jackpots")
    public Result<List<SuperJackpotVO>> listSuperJackpots() {
        return Result.ok(superJackpotService.listMyJackpots());
    }

    @PostMapping("/super-jackpots/{id}/claim")
    public Result<Map<String, Object>> claimSuperJackpot(@PathVariable("id") Long id) {
        return Result.ok(superJackpotService.claimJackpot(id));
    }

    // ======================== Spec 31：1:1 对齐第二批活动 ========================

    @GetMapping("/invitation-bonus")
    public Result<Map<String, Object>> invitationBonusInfo() {
        return Result.ok(marketing1to1Service.getInvitationBonusInfo());
    }

    @PostMapping("/invitation-bonus/{tierId}/claim")
    public Result<Map<String, Object>> claimInvitationBonus(@PathVariable("tierId") Long tierId) {
        return Result.ok(marketing1to1Service.claimInvitationBonus(tierId));
    }

    @GetMapping("/daily-rank")
    public Result<Map<String, Object>> dailyRankInfo() {
        return Result.ok(marketing1to1Service.getDailyRankInfo());
    }

    @PostMapping("/daily-rank/claim")
    public Result<Map<String, Object>> claimDailyRank() {
        return Result.ok(marketing1to1Service.claimDailyRank());
    }

    @GetMapping("/piggy-bank")
    public Result<Map<String, Object>> piggyBankInfo() {
        return Result.ok(marketing1to1Service.getPiggyBankInfo());
    }

    @PostMapping("/piggy-bank/claim")
    public Result<Map<String, Object>> claimPiggyBank() {
        return Result.ok(marketing1to1Service.claimPiggyBank());
    }

    @GetMapping("/redeposit-bonus")
    public Result<Map<String, Object>> redepositBonusInfo() {
        return Result.ok(marketing1to1Service.getRedepositBonusInfo());
    }

    @PostMapping("/redeposit-bonus/{tierId}/claim")
    public Result<Map<String, Object>> claimRedepositBonus(@PathVariable("tierId") Long tierId) {
        return Result.ok(marketing1to1Service.claimRedepositBonus(tierId));
    }

    // ======================== Spec 38：首充当日净负盈利兜底包 ========================

    @GetMapping("/first-loss-back")
    public Result<FirstLossBackInfoVO> firstLossBackInfo() {
        return Result.ok(firstRechargeLossBackService.getInfo());
    }

    @PostMapping("/first-loss-back/claim")
    public Result<Map<String, Object>> claimFirstLossBack() {
        return Result.ok(firstRechargeLossBackService.claim());
    }
}
