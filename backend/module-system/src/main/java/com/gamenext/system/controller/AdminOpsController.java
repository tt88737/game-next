package com.gamenext.system.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.dto.BatchActionResultVO;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.*;
import com.gamenext.system.entity.OpsAppDownload;
import com.gamenext.system.entity.OpsCustomerService;
import com.gamenext.system.entity.OpsDomainPool;
import com.gamenext.system.entity.OpsReplenishmentRecord;
import com.gamenext.system.entity.OpsSitePartner;
import com.gamenext.system.entity.OpsWorkOrderConfig;
import com.gamenext.system.entity.SysNotice;
import com.gamenext.system.service.AgentMentorConfigService;
import com.gamenext.system.service.LegalDocumentService;
import com.gamenext.system.service.OpsBannerService;
import com.gamenext.system.service.OpsChannelService;
import com.gamenext.system.service.OpsCustomerServiceService;
import com.gamenext.system.service.OpsHelpFeedbackService;
import com.gamenext.system.service.OpsLandingPageService;
import com.gamenext.system.service.OpsPromotionHubService;
import com.gamenext.system.service.OpsReplenishmentService;
import com.gamenext.system.service.OpsService;
import com.gamenext.system.service.OpsSharePosterService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/ops")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminOpsController {

    private final OpsService opsService;
    private final OpsBannerService opsBannerService;
    private final OpsSharePosterService opsSharePosterService;
    private final OpsHelpFeedbackService opsHelpFeedbackService;
    private final OpsChannelService opsChannelService;
    private final OpsCustomerServiceService opsCustomerServiceService;
    private final OpsReplenishmentService opsReplenishmentService;
    private final OpsPromotionHubService opsPromotionHubService;
    private final OpsLandingPageService opsLandingPageService;
    private final AgentMentorConfigService agentMentorConfigService;
    private final LegalDocumentService legalDocumentService;

    @PreAuthorize("@perm.has('ops:notice:list')")
    @GetMapping("/notices")
    public Result<PageResult<SysNotice>> pageNotices(
            @Valid PageQuery query,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String title) {
        return Result.ok(opsService.adminPageNotices(query, status, title));
    }

    @PreAuthorize("@perm.has('ops:notice:save')")
    @PostMapping("/notices")
    public Result<Long> createNotice(@Valid @RequestBody NoticeCreateReq req) {
        return Result.ok(opsService.createNotice(req));
    }

    @AuditLog(module = "运营管理", action = "修改公告")
    @PreAuthorize("@perm.has('ops:notice:save')")
    @PutMapping("/notices/{id}")
    public Result<Void> updateNotice(@PathVariable Long id, @Valid @RequestBody NoticeCreateReq req) {
        opsService.updateNotice(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:notice:save')")
    @PostMapping("/notices/{id}/status")
    public Result<Void> updateNoticeStatus(@PathVariable Long id, @Valid @RequestBody NoticeStatusReq req) {
        opsService.updateNoticeStatus(id, req.getStatus());
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:message:list')")
    @GetMapping("/messages")
    public Result<PageResult<SiteMessageVO>> pageMessages(
            @Valid PageQuery query,
            @RequestParam(required = false) String account,
            @RequestParam(required = false) String title) {
        return Result.ok(opsService.adminPageMessages(query, account, title));
    }

    @PreAuthorize("@perm.has('ops:message:save')")
    @PostMapping("/messages")
    public Result<Long> sendMessage(@Valid @RequestBody MessageSendReq req) {
        return Result.ok(opsService.sendMessage(req));
    }

    @PreAuthorize("@perm.has('ops:workorder:list')")
    @GetMapping("/work-orders")
    public Result<PageResult<WorkOrderVO>> pageWorkOrders(
            @Valid PageQuery query,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String orderNo,
            @RequestParam(required = false) String account) {
        return Result.ok(opsService.adminPageWorkOrders(query, status, orderNo, account));
    }

    @PreAuthorize("@perm.has('ops:workorder:save')")
    @PostMapping("/work-orders/{id}/reply")
    public Result<Void> replyWorkOrder(@PathVariable Long id, @Valid @RequestBody WorkOrderReplyReq req) {
        opsService.replyWorkOrder(id, req);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:banner:list')")
    @GetMapping("/banners")
    public Result<List<OpsBannerVO>> listBanners(
            @RequestParam(name = "title", required = false) String title,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsBannerService.listAll(title, status));
    }

    @AuditLog(module = "运营管理", action = "新增Banner")
    @PreAuthorize("@perm.has('ops:banner:save')")
    @PostMapping("/banners")
    public Result<Long> createBanner(@Valid @RequestBody OpsBannerSaveReq req) {
        return Result.ok(opsBannerService.create(req));
    }

    @AuditLog(module = "运营管理", action = "修改Banner")
    @PreAuthorize("@perm.has('ops:banner:save')")
    @PutMapping("/banners/{id}")
    public Result<Void> updateBanner(@PathVariable Long id, @Valid @RequestBody OpsBannerSaveReq req) {
        opsBannerService.update(id, req);
        return Result.ok();
    }

    @AuditLog(module = "运营管理", action = "删除Banner")
    @PreAuthorize("@perm.has('ops:banner:save')")
    @DeleteMapping("/banners/{id}")
    public Result<Void> deleteBanner(@PathVariable Long id) {
        opsBannerService.delete(id);
        return Result.ok();
    }

    // ==================== 推广海报配置 ====================

    @PreAuthorize("@perm.has('ops:poster:list')")
    @GetMapping("/posters")
    public Result<List<OpsSharePosterVO>> listPosters(
            @RequestParam(name = "title", required = false) String title,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsSharePosterService.listAll(title, status));
    }

    @AuditLog(module = "运营管理", action = "保存推广海报")
    @PreAuthorize("@perm.has('ops:poster:save')")
    @PostMapping("/posters")
    public Result<Long> savePoster(@Valid @RequestBody OpsSharePosterSaveReq req) {
        return Result.ok(opsSharePosterService.save(req));
    }

    @AuditLog(module = "运营管理", action = "删除推广海报")
    @PreAuthorize("@perm.has('ops:poster:save')")
    @DeleteMapping("/posters/{id}")
    public Result<Void> deletePoster(@PathVariable Long id) {
        opsSharePosterService.delete(id);
        return Result.ok();
    }

    // ==================== 帮助中心与意见反馈 ====================

    @PreAuthorize("@perm.has('ops:help:list')")
    @GetMapping("/help-articles")
    public Result<List<OpsHelpArticleVO>> listHelpArticles(
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "title", required = false) String title) {
        return Result.ok(opsHelpFeedbackService.listAdminArticles(category, status, title));
    }

    @AuditLog(module = "运营管理", action = "保存帮助文章")
    @PreAuthorize("@perm.has('ops:help:save')")
    @PostMapping("/help-articles")
    public Result<Long> saveHelpArticle(@Valid @RequestBody OpsHelpArticleSaveReq req) {
        return Result.ok(opsHelpFeedbackService.saveArticle(req));
    }

    @AuditLog(module = "运营管理", action = "删除帮助文章")
    @PreAuthorize("@perm.has('ops:help:save')")
    @DeleteMapping("/help-articles/{id}")
    public Result<Void> deleteHelpArticle(@PathVariable Long id) {
        opsHelpFeedbackService.deleteArticle(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:help:list')")
    @GetMapping("/feedbacks")
    public Result<List<OpsFeedbackVO>> listFeedbacks(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "username", required = false) String username) {
        return Result.ok(opsHelpFeedbackService.listAdminFeedbacks(status, username));
    }

    @AuditLog(module = "运营管理", action = "回复意见反馈")
    @PreAuthorize("@perm.has('ops:help:save')")
    @PostMapping("/feedbacks/{id}/reply")
    public Result<Void> replyFeedback(@PathVariable Long id, @Valid @RequestBody OpsFeedbackReplyReq req) {
        opsHelpFeedbackService.replyFeedback(id, req);
        return Result.ok();
    }

    // ==================== 渠道归因与投放 ROI ====================

    @PreAuthorize("@perm.has('ops:channel:list')")
    @GetMapping("/channels")
    public Result<List<OpsChannelVO>> listChannels(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "channelName", required = false) String channelName,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsChannelService.listAll(keyword, channelCode, channelName, status));
    }

    @AuditLog(module = "运营管理", action = "保存推广渠道")
    @PreAuthorize("@perm.has('ops:channel:save')")
    @PostMapping("/channels")
    public Result<Long> saveChannel(@Valid @RequestBody OpsChannelSaveReq req) {
        return Result.ok(opsChannelService.save(req));
    }

    @AuditLog(module = "运营管理", action = "删除推广渠道")
    @PreAuthorize("@perm.has('ops:channel:save')")
    @DeleteMapping("/channels/{id}")
    public Result<Void> deleteChannel(@PathVariable Long id) {
        opsChannelService.delete(id);
        return Result.ok();
    }

    // ==================== 多客服分流配置 ====================

    @PreAuthorize("@perm.has('ops:cs:list')")
    @GetMapping("/customer-services")
    public Result<List<OpsCustomerService>> listCustomerServices(
            @RequestParam(name = "groupName", required = false) String groupName,
            @RequestParam(name = "channelType", required = false) String channelType,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsCustomerServiceService.listAll(groupName, channelType, status));
    }

    @AuditLog(module = "运营管理", action = "保存多客服配置")
    @PreAuthorize("@perm.has('ops:cs:save')")
    @PostMapping("/customer-services")
    public Result<Long> saveCustomerService(@Valid @RequestBody OpsCustomerServiceSaveReq req) {
        return Result.ok(opsCustomerServiceService.save(req));
    }

    @AuditLog(module = "运营管理", action = "删除多客服配置")
    @PreAuthorize("@perm.has('ops:cs:save')")
    @DeleteMapping("/customer-services/{id}")
    public Result<Void> deleteCustomerService(@PathVariable Long id) {
        opsCustomerServiceService.delete(id);
        return Result.ok();
    }

    // ==================== Spec 32：UTR 掉单补单与工单配置 ====================

    @PreAuthorize("@perm.has('ops:replenish:list')")
    @GetMapping("/replenishments")
    public Result<ReplenishmentPageResp> listReplenishments(@Valid ReplenishmentPageQuery query) {
        return Result.ok(opsReplenishmentService.pageReplenishments(query));
    }

    @AuditLog(module = "运营管理", action = "提交UTR补单")
    @PreAuthorize("@perm.has('ops:replenish:create')")
    @PostMapping("/replenishments")
    public Result<OpsReplenishmentRecord> createReplenishment(@Valid @RequestBody ReplenishmentCreateReq req) {
        return Result.ok(opsReplenishmentService.createReplenishment(req));
    }

    @AuditLog(module = "运营管理", action = "审核UTR补单")
    @PreAuthorize("@perm.has('ops:replenish:audit')")
    @PostMapping("/replenishments/{id}/audit")
    public Result<Void> auditReplenishment(@PathVariable Long id,
                                           @Valid @RequestBody ReplenishmentAuditReq req) {
        opsReplenishmentService.auditReplenishment(id, req);
        return Result.ok();
    }

    @AuditLog(module = "运营管理", action = "导出UTR补单CSV")
    @PreAuthorize("@perm.has('ops:replenish:list')")
    @GetMapping("/replenishments/export")
    public void exportReplenishments(ReplenishmentPageQuery query, HttpServletResponse response) throws IOException {
        opsReplenishmentService.exportReplenishmentsCsv(query, response);
    }

    @AuditLog(module = "运营管理", action = "批量审核UTR补单")
    @PreAuthorize("@perm.has('ops:replenish:audit')")
    @PostMapping("/replenishments/batch-audit")
    public Result<BatchActionResultVO> batchAuditReplenishments(@Valid @RequestBody ReplenishmentBatchAuditReq req) {
        return Result.ok(opsReplenishmentService.batchAuditReplenishments(req));
    }

    // ==================== Spec 52：代理专属导师入口配置 ====================

    @PreAuthorize("@perm.has('ops:channel:list') or @perm.has('ops:cs:list') or hasRole('ADMIN')")
    @GetMapping("/agent-mentor-config")
    public Result<AgentMentorConfigDTO> getAgentMentorConfig() {
        return Result.ok(agentMentorConfigService.getConfig());
    }

    @AuditLog(module = "运营管理", action = "更新代理专属导师配置")
    @PreAuthorize("@perm.has('ops:channel:save') or @perm.has('ops:cs:save') or hasRole('SUPER_ADMIN')")
    @PutMapping("/agent-mentor-config")
    public Result<AgentMentorConfigDTO> updateAgentMentorConfig(@Valid @RequestBody AgentMentorConfigDTO req) {
        return Result.ok(agentMentorConfigService.updateConfig(req));
    }

    @PreAuthorize("@perm.has('ops:replenish:list') or @perm.has('ops:workordercfg:save')")
    @GetMapping("/work-order-configs")
    public Result<List<OpsWorkOrderConfig>> listWorkOrderConfigs() {
        return Result.ok(opsReplenishmentService.listWorkOrderConfigs());
    }

    @AuditLog(module = "运营管理", action = "保存工单分类配置")
    @PreAuthorize("@perm.has('ops:workordercfg:save')")
    @PostMapping("/work-order-configs")
    public Result<OpsWorkOrderConfig> saveWorkOrderConfig(@Valid @RequestBody WorkOrderConfigSaveReq req) {
        return Result.ok(opsReplenishmentService.saveWorkOrderConfig(req));
    }

    @AuditLog(module = "运营管理", action = "删除工单分类配置")
    @PreAuthorize("@perm.has('ops:workordercfg:save')")
    @DeleteMapping("/work-order-configs/{id}")
    public Result<Void> deleteWorkOrderConfig(@PathVariable Long id) {
        opsReplenishmentService.deleteWorkOrderConfig(id);
        return Result.ok();
    }

    // ==================== Spec 46：多域名防封池、APK 分包与推广效果报表 ====================

    @PreAuthorize("@perm.has('ops:promo:list')")
    @GetMapping("/domains")
    public Result<List<OpsDomainPool>> listDomains(
            @RequestParam(name = "domainType", required = false) String domainType,
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.ok(opsPromotionHubService.listDomains(domainType, channelCode, status, keyword));
    }

    @AuditLog(module = "运营管理", action = "保存防封域名")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @PostMapping("/domains")
    public Result<Long> saveDomain(@Valid @RequestBody OpsDomainSaveReq req) {
        return Result.ok(opsPromotionHubService.saveDomain(req));
    }

    @AuditLog(module = "运营管理", action = "删除防封域名")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @DeleteMapping("/domains/{id}")
    public Result<Void> deleteDomain(@PathVariable Long id) {
        opsPromotionHubService.deleteDomain(id);
        return Result.ok();
    }

    @AuditLog(module = "运营管理", action = "切换主备域名")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @PostMapping("/domains/{id}/switch-primary")
    public Result<OpsDomainPool> switchPrimaryDomain(@PathVariable Long id) {
        return Result.ok(opsPromotionHubService.switchPrimaryDomain(id));
    }

    @AuditLog(module = "运营管理", action = "检测域名连通性")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @PostMapping("/domains/{id}/check")
    public Result<OpsDomainCheckRespVO> checkDomain(@PathVariable Long id) {
        return Result.ok(opsPromotionHubService.checkDomain(id));
    }

    @PreAuthorize("@perm.has('ops:promo:list')")
    @GetMapping("/app-downloads")
    public Result<List<OpsAppDownload>> listAppDownloads(
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "platform", required = false) String platform,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsPromotionHubService.listAppDownloads(channelCode, platform, status));
    }

    @AuditLog(module = "运营管理", action = "保存APK分包")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @PostMapping("/app-downloads")
    public Result<Long> saveAppDownload(@Valid @RequestBody OpsAppDownloadSaveReq req) {
        return Result.ok(opsPromotionHubService.saveAppDownload(req));
    }

    @AuditLog(module = "运营管理", action = "删除APK分包")
    @PreAuthorize("@perm.has('ops:promo:save')")
    @DeleteMapping("/app-downloads/{id}")
    public Result<Void> deleteAppDownload(@PathVariable Long id) {
        opsPromotionHubService.deleteAppDownload(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:promo:list')")
    @GetMapping("/promotion-effect")
    public Result<List<PromotionEffectVO>> getPromotionEffect(
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.ok(opsPromotionHubService.getPromotionEffect(channelCode, keyword));
    }

    // ==================== Spec 47：落地页模板引擎与首页合作伙伴徽标 ====================

    @PreAuthorize("@perm.has('ops:landing:list')")
    @GetMapping("/landing-pages")
    public Result<List<OpsLandingPageVO>> listLandingPages(
            @RequestParam(name = "templateType", required = false) String templateType,
            @RequestParam(name = "channelCode", required = false) String channelCode,
            @RequestParam(name = "status", required = false) Integer status,
            @RequestParam(name = "keyword", required = false) String keyword) {
        return Result.ok(opsLandingPageService.listLandingPages(templateType, channelCode, status, keyword));
    }

    @AuditLog(module = "运营管理", action = "保存落地页模板")
    @PreAuthorize("@perm.has('ops:landing:save')")
    @PostMapping("/landing-pages")
    public Result<Long> saveLandingPage(@Valid @RequestBody OpsLandingPageSaveReq req) {
        return Result.ok(opsLandingPageService.saveLandingPage(req));
    }

    @AuditLog(module = "运营管理", action = "删除落地页模板")
    @PreAuthorize("@perm.has('ops:landing:save')")
    @DeleteMapping("/landing-pages/{id}")
    public Result<Void> deleteLandingPage(@PathVariable Long id) {
        opsLandingPageService.deleteLandingPage(id);
        return Result.ok();
    }

    @PreAuthorize("@perm.has('ops:landing:list')")
    @GetMapping("/site-partners")
    public Result<List<OpsSitePartner>> listSitePartners(
            @RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "status", required = false) Integer status) {
        return Result.ok(opsLandingPageService.listSitePartners(name, status));
    }

    @AuditLog(module = "运营管理", action = "保存合作伙伴徽标")
    @PreAuthorize("@perm.has('ops:landing:save')")
    @PostMapping("/site-partners")
    public Result<Long> saveSitePartner(@Valid @RequestBody OpsSitePartnerSaveReq req) {
        return Result.ok(opsLandingPageService.saveSitePartner(req));
    }

    @AuditLog(module = "运营管理", action = "删除合作伙伴徽标")
    @PreAuthorize("@perm.has('ops:landing:save')")
    @DeleteMapping("/site-partners/{id}")
    public Result<Void> deleteSitePartner(@PathVariable Long id) {
        opsLandingPageService.deleteSitePartner(id);
        return Result.ok();
    }

    // ==================== Spec 53：动态多语言法律协议 ====================

    @PreAuthorize("@perm.has('ops:legal:list') or hasRole('SUPER_ADMIN')")
    @GetMapping("/legal-docs")
    public Result<List<LegalDocumentVO>> listLegalDocs(
            @RequestParam(name = "docType", required = false) String docType,
            @RequestParam(name = "locale", required = false) String locale) {
        return Result.ok(legalDocumentService.listAdminDocuments(docType, locale));
    }

    @AuditLog(module = "运营管理", action = "保存动态法律协议")
    @PreAuthorize("@perm.has('ops:legal:save') or hasRole('SUPER_ADMIN')")
    @PutMapping("/legal-docs")
    public Result<LegalDocumentVO> saveLegalDoc(@Valid @RequestBody LegalDocumentSaveReq req) {
        return Result.ok(legalDocumentService.saveDocument(req));
    }
}
