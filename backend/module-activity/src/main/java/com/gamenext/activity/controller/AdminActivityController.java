package com.gamenext.activity.controller;

import com.gamenext.activity.dto.ActGiftCodeVO;
import com.gamenext.activity.dto.ActInvitationTierSaveReq;
import com.gamenext.activity.dto.ActRedepositTierSaveReq;
import com.gamenext.activity.dto.ActReliefConfigVO;
import com.gamenext.activity.dto.ActTaskConfigVO;
import com.gamenext.activity.dto.ActTierConfigVO;
import com.gamenext.activity.dto.ActTierUpdateReq;
import com.gamenext.activity.dto.ActTurntableSlotVO;
import com.gamenext.activity.dto.AuditRemarkReq;
import com.gamenext.activity.dto.ChampionshipCreateReq;
import com.gamenext.activity.dto.ChampionshipVO;
import com.gamenext.activity.dto.FirstLossBackConfigDTO;
import com.gamenext.activity.dto.GiftCodeCreateReq;
import com.gamenext.activity.dto.ReliefConfigSaveReq;
import com.gamenext.activity.dto.SuperJackpotAdminVO;
import com.gamenext.activity.dto.SuperJackpotRecordPageQuery;
import com.gamenext.activity.dto.SuperJackpotRuleSaveReq;
import com.gamenext.activity.dto.TaskConfigSaveReq;
import com.gamenext.activity.dto.TurntableSlotUpdateReq;
import com.gamenext.activity.entity.ActInvitationTier;
import com.gamenext.activity.entity.ActRedepositTier;
import com.gamenext.activity.entity.ActSuperJackpotRule;
import com.gamenext.activity.service.ActivityRuleConfigService;
import com.gamenext.activity.service.ActivityService;
import com.gamenext.activity.service.FirstRechargeLossBackService;
import com.gamenext.activity.service.GiftCodeService;
import com.gamenext.activity.service.Marketing1to1Service;
import com.gamenext.activity.service.SuperJackpotAdminService;
import com.gamenext.activity.service.TaskReliefService;
import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/activity")
@RequiredArgsConstructor
public class AdminActivityController {

    private final ActivityService activityService;
    private final ActivityRuleConfigService ruleConfigService;
    private final GiftCodeService giftCodeService;
    private final TaskReliefService taskReliefService;
    private final Marketing1to1Service marketing1to1Service;
    private final SuperJackpotAdminService superJackpotAdminService;
    private final FirstRechargeLossBackService firstRechargeLossBackService;

    @PreAuthorize("@perm.has('activity:checkin:list')")
    @GetMapping("/check-in/records")
    public Result<PageResult<Map<String, Object>>> checkInRecords(@Valid PageQuery query,
                                                                @RequestParam(value = "userId", required = false) Long userId,
                                                                @RequestParam(value = "memberAccount", required = false) String memberAccount,
                                                                @RequestParam(value = "periodKey", required = false) String periodKey) {
        return Result.ok(activityService.pageCheckInRecords(query, userId, memberAccount, periodKey));
    }

    @PreAuthorize("@perm.has('activity:newuser:list')")
    @GetMapping("/new-user/records")
    public Result<PageResult<Map<String, Object>>> newUserRecords(@Valid PageQuery query,
                                                                @RequestParam(value = "status", required = false) Integer status,
                                                                @RequestParam(value = "userId", required = false) Long userId) {
        return Result.ok(activityService.pageNewUserRecords(query, status, userId));
    }

    @PreAuthorize("@perm.has('activity:newuser:save')")
    @PostMapping("/new-user/{id}/pass")
    public Result<Void> passNewUser(@PathVariable("id") Long id,
                                    @RequestBody(required = false) AuditRemarkReq req) {
        activityService.passNewUserGift(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:newuser:save')")
    @PostMapping("/new-user/{id}/reject")
    public Result<Void> rejectNewUser(@PathVariable("id") Long id,
                                      @RequestBody(required = false) AuditRemarkReq req) {
        activityService.rejectNewUserGift(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:championship:list')")
    @GetMapping("/championship/list")
    public Result<PageResult<ChampionshipVO>> championshipList(@Valid PageQuery query,
                                                               @RequestParam(value = "title", required = false) String title,
                                                               @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(activityService.pageAdminChampionships(query, title, status));
    }

    @PreAuthorize("@perm.has('activity:championship:save')")
    @PostMapping("/championship/create")
    public Result<ChampionshipVO> createChampionship(@Valid @RequestBody ChampionshipCreateReq req) {
        return Result.ok(activityService.createChampionship(req));
    }

    @PreAuthorize("@perm.has('activity:rule:list')")
    @GetMapping("/tiers")
    public Result<List<ActTierConfigVO>> listTiers(@RequestParam(value = "actCode", required = false) String actCode) {
        return Result.ok(ruleConfigService.listAdminTiers(actCode));
    }

    @AuditLog(module = "活动管理", action = "编辑活动档位")
    @PreAuthorize("@perm.has('activity:rule:save')")
    @PutMapping("/tiers/{id}")
    public Result<Void> updateTier(@PathVariable("id") Long id,
                                   @Valid @RequestBody ActTierUpdateReq req) {
        ruleConfigService.updateTier(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:rule:list')")
    @GetMapping("/turntable-slots")
    public Result<List<ActTurntableSlotVO>> listTurntableSlots() {
        return Result.ok(ruleConfigService.listAdminTurntableSlots());
    }

    @AuditLog(module = "活动管理", action = "编辑大转盘格子")
    @PreAuthorize("@perm.has('activity:rule:save')")
    @PutMapping("/turntable-slots/{id}")
    public Result<Void> updateTurntableSlot(@PathVariable("id") Long id,
                                            @Valid @RequestBody TurntableSlotUpdateReq req) {
        ruleConfigService.updateTurntableSlot(id, req);
        return Result.ok();
    }

    // ======================== Phase B：口令红包 / 任务 / 救济金 ========================

    @PreAuthorize("@perm.has('activity:gift:list')")
    @GetMapping("/gift-codes")
    public Result<PageResult<ActGiftCodeVO>> listGiftCodes(@Valid PageQuery query,
                                                           @RequestParam(value = "code", required = false) String code,
                                                           @RequestParam(value = "batchNo", required = false) String batchNo,
                                                           @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(giftCodeService.pageAdminGiftCodes(query, code, batchNo, status));
    }

    @AuditLog(module = "活动管理", action = "创建口令红包")
    @PreAuthorize("@perm.has('activity:gift:save')")
    @PostMapping("/gift-codes")
    public Result<List<ActGiftCodeVO>> createGiftCodes(@Valid @RequestBody GiftCodeCreateReq req) {
        return Result.ok(giftCodeService.createGiftCodes(req));
    }

    @AuditLog(module = "活动管理", action = "更新口令红包状态")
    @PreAuthorize("@perm.has('activity:gift:save')")
    @PostMapping("/gift-codes/{id}/status")
    public Result<Void> updateGiftCodeStatus(@PathVariable("id") Long id,
                                             @RequestBody Map<String, Integer> body) {
        giftCodeService.updateGiftCodeStatus(id, body == null ? null : body.get("status"));
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:task:list')")
    @GetMapping("/tasks")
    public Result<List<ActTaskConfigVO>> listTasks() {
        return Result.ok(taskReliefService.listAdminTasks());
    }

    @AuditLog(module = "活动管理", action = "新增任务配置")
    @PreAuthorize("@perm.has('activity:task:save')")
    @PostMapping("/tasks")
    public Result<ActTaskConfigVO> createTask(@Valid @RequestBody TaskConfigSaveReq req) {
        return Result.ok(taskReliefService.createTask(req));
    }

    @AuditLog(module = "活动管理", action = "编辑任务配置")
    @PreAuthorize("@perm.has('activity:task:save')")
    @PutMapping("/tasks/{id}")
    public Result<ActTaskConfigVO> updateTask(@PathVariable("id") Long id,
                                              @Valid @RequestBody TaskConfigSaveReq req) {
        req.setId(id);
        return Result.ok(taskReliefService.updateTask(req));
    }

    @PreAuthorize("@perm.has('activity:task:list')")
    @GetMapping("/relief-configs")
    public Result<List<ActReliefConfigVO>> listReliefConfigs() {
        return Result.ok(taskReliefService.listAdminReliefConfigs());
    }

    @AuditLog(module = "活动管理", action = "保存救济金配置")
    @PreAuthorize("@perm.has('activity:task:save')")
    @PostMapping("/relief-configs")
    public Result<ActReliefConfigVO> saveReliefConfig(@Valid @RequestBody ReliefConfigSaveReq req) {
        return Result.ok(taskReliefService.saveReliefConfig(req));
    }

    @AuditLog(module = "活动管理", action = "编辑救济金配置")
    @PreAuthorize("@perm.has('activity:task:save')")
    @PutMapping("/relief-configs/{id}")
    public Result<ActReliefConfigVO> updateReliefConfig(@PathVariable("id") Long id,
                                                          @Valid @RequestBody ReliefConfigSaveReq req) {
        req.setId(id);
        return Result.ok(taskReliefService.updateReliefConfig(req));
    }

    @AuditLog(module = "活动管理", action = "删除救济金配置")
    @PreAuthorize("@perm.has('activity:task:save')")
    @DeleteMapping("/relief-configs/{id}")
    public Result<Void> deleteReliefConfig(@PathVariable("id") Long id) {
        taskReliefService.deleteReliefConfig(id);
        return Result.ok();
    }

    // ======================== Spec 31：1:1 营销阶梯配置 ========================

    @PreAuthorize("@perm.has('activity:marketing:list')")
    @GetMapping("/invitation-tiers")
    public Result<List<ActInvitationTier>> listInvitationTiers() {
        return Result.ok(marketing1to1Service.listAdminInvitationTiers());
    }

    @AuditLog(module = "活动管理", action = "保存邀请阶梯配置")
    @PreAuthorize("@perm.has('activity:marketing:save')")
    @PostMapping("/invitation-tiers")
    public Result<ActInvitationTier> saveInvitationTier(@Valid @RequestBody ActInvitationTierSaveReq req) {
        return Result.ok(marketing1to1Service.saveInvitationTier(req));
    }

    @AuditLog(module = "活动管理", action = "删除邀请阶梯配置")
    @PreAuthorize("@perm.has('activity:marketing:save')")
    @DeleteMapping("/invitation-tiers/{id}")
    public Result<Void> deleteInvitationTier(@PathVariable("id") Long id) {
        marketing1to1Service.deleteInvitationTier(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:marketing:list')")
    @GetMapping("/redeposit-tiers")
    public Result<List<ActRedepositTier>> listRedepositTiers() {
        return Result.ok(marketing1to1Service.listAdminRedepositTiers());
    }

    @AuditLog(module = "活动管理", action = "保存复充阶梯配置")
    @PreAuthorize("@perm.has('activity:marketing:save')")
    @PostMapping("/redeposit-tiers")
    public Result<ActRedepositTier> saveRedepositTier(@Valid @RequestBody ActRedepositTierSaveReq req) {
        return Result.ok(marketing1to1Service.saveRedepositTier(req));
    }

    @AuditLog(module = "活动管理", action = "删除复充阶梯配置")
    @PreAuthorize("@perm.has('activity:marketing:save')")
    @DeleteMapping("/redeposit-tiers/{id}")
    public Result<Void> deleteRedepositTier(@PathVariable("id") Long id) {
        marketing1to1Service.deleteRedepositTier(id);
        return Result.ok();
    }

    // ======================== Spec 32：超级大奖后台配置与领奖记录 ========================

    @PreAuthorize("@perm.has('activity:jackpot:list')")
    @GetMapping("/super-jackpot/rules")
    public Result<List<ActSuperJackpotRule>> listSuperJackpotRules() {
        return Result.ok(superJackpotAdminService.listRules());
    }

    @AuditLog(module = "活动管理", action = "保存超级大奖规则")
    @PreAuthorize("@perm.has('activity:jackpot:save')")
    @PostMapping("/super-jackpot/rules")
    public Result<ActSuperJackpotRule> saveSuperJackpotRule(@Valid @RequestBody SuperJackpotRuleSaveReq req) {
        return Result.ok(superJackpotAdminService.saveRule(req));
    }

    @AuditLog(module = "活动管理", action = "删除超级大奖规则")
    @PreAuthorize("@perm.has('activity:jackpot:save')")
    @DeleteMapping("/super-jackpot/rules/{id}")
    public Result<Void> deleteSuperJackpotRule(@PathVariable("id") Long id) {
        superJackpotAdminService.deleteRule(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('activity:jackpot:list')")
    @GetMapping("/super-jackpot/records")
    public Result<PageResult<SuperJackpotAdminVO>> pageSuperJackpotRecords(@Valid SuperJackpotRecordPageQuery query) {
        return Result.ok(superJackpotAdminService.pageRecords(query));
    }

    // ======================== Spec 52：首充负盈利兜底配置与自动派发 ========================

    @PreAuthorize("@perm.has('activity:rule:list')")
    @GetMapping("/first-loss-back/config")
    public Result<FirstLossBackConfigDTO> getFirstLossBackConfig() {
        return Result.ok(firstRechargeLossBackService.getConfig());
    }

    @AuditLog(module = "活动管理", action = "更新首充负盈利兜底配置")
    @PreAuthorize("@perm.has('activity:rule:save')")
    @PutMapping("/first-loss-back/config")
    public Result<FirstLossBackConfigDTO> updateFirstLossBackConfig(@Valid @RequestBody FirstLossBackConfigDTO req) {
        return Result.ok(firstRechargeLossBackService.updateConfig(req));
    }

    @AuditLog(module = "活动管理", action = "手动触发首充负盈利兜底派发")
    @PreAuthorize("@perm.has('activity:rule:save')")
    @PostMapping("/first-loss-back/run-auto-payout")
    public Result<Map<String, Object>> runFirstLossBackAutoPayout() {
        return Result.ok(firstRechargeLossBackService.runAutoPayout(LocalDateTime.now(ZoneOffset.UTC), true));
    }
}
