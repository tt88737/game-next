package com.gamenext.system.controller;

import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.system.dto.H5CustomerServiceVO;
import com.gamenext.system.dto.OpsBannerVO;
import com.gamenext.system.dto.OpsFeedbackCreateReq;
import com.gamenext.system.dto.OpsFeedbackVO;
import com.gamenext.system.dto.OpsHelpArticleVO;
import com.gamenext.system.dto.ReplenishmentCreateReq;
import com.gamenext.system.dto.SiteMessageVO;
import com.gamenext.system.dto.WorkOrderCreateReq;
import com.gamenext.system.dto.WorkOrderVO;
import com.gamenext.system.entity.OpsReplenishmentRecord;
import com.gamenext.system.entity.SysNotice;
import com.gamenext.system.service.OpsBannerService;
import com.gamenext.system.service.OpsCustomerServiceService;
import com.gamenext.system.service.OpsHelpFeedbackService;
import com.gamenext.system.service.OpsReplenishmentService;
import com.gamenext.system.service.OpsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/ops")
@RequiredArgsConstructor
public class H5OpsController {

    private final OpsService opsService;
    private final OpsBannerService opsBannerService;
    private final OpsHelpFeedbackService opsHelpFeedbackService;
    private final OpsCustomerServiceService opsCustomerServiceService;
    private final OpsReplenishmentService opsReplenishmentService;

    @GetMapping("/banners")
    public Result<List<OpsBannerVO>> listBanners() {
        return Result.ok(opsBannerService.listEnabled());
    }

    @GetMapping("/notices")
    public Result<List<SysNotice>> listNotices() {
        return Result.ok(opsService.listPublicNotices());
    }

    @GetMapping("/customer-services")
    public Result<List<H5CustomerServiceVO>> listCustomerServices() {
        return Result.ok(opsCustomerServiceService.listEnabledForH5());
    }

    @GetMapping("/messages")
    @PreAuthorize("hasRole('H5')")
    public Result<PageResult<SiteMessageVO>> pageMessages(@Valid PageQuery query) {
        return Result.ok(opsService.h5PageMessages(query));
    }

    @PostMapping("/messages/{id}/read")
    @PreAuthorize("hasRole('H5')")
    public Result<Void> markMessageRead(@PathVariable Long id) {
        opsService.markMessageRead(id);
        return Result.ok();
    }

    @GetMapping("/work-orders")
    @PreAuthorize("hasRole('H5')")
    public Result<PageResult<WorkOrderVO>> pageWorkOrders(@Valid PageQuery query) {
        return Result.ok(opsService.h5PageWorkOrders(query));
    }

    @PostMapping("/work-orders")
    @PreAuthorize("hasRole('H5')")
    public Result<WorkOrderVO> createWorkOrder(@Valid @RequestBody WorkOrderCreateReq req) {
        return Result.ok(opsService.createWorkOrder(req));
    }

    @GetMapping("/work-orders/{id}")
    @PreAuthorize("hasRole('H5')")
    public Result<WorkOrderVO> getWorkOrderDetail(@PathVariable Long id) {
        return Result.ok(opsService.getH5WorkOrderDetail(id));
    }

    @GetMapping("/help-articles")
    public Result<List<OpsHelpArticleVO>> listHelpArticles(
            @RequestParam(name = "category", required = false) String category) {
        return Result.ok(opsHelpFeedbackService.listEnabledArticles(category));
    }

    @GetMapping("/feedbacks")
    @PreAuthorize("hasRole('H5')")
    public Result<List<OpsFeedbackVO>> listFeedbacks() {
        return Result.ok(opsHelpFeedbackService.listH5Feedbacks());
    }

    @PostMapping("/feedbacks")
    @PreAuthorize("hasRole('H5')")
    public Result<OpsFeedbackVO> createFeedback(@Valid @RequestBody OpsFeedbackCreateReq req) {
        return Result.ok(opsHelpFeedbackService.createFeedback(req));
    }

    @PostMapping("/replenishments")
    @PreAuthorize("hasRole('H5')")
    public Result<OpsReplenishmentRecord> createReplenishment(@Valid @RequestBody ReplenishmentCreateReq req) {
        return Result.ok(opsReplenishmentService.createH5Replenishment(req));
    }

    @GetMapping("/replenishments")
    @PreAuthorize("hasRole('H5')")
    public Result<PageResult<OpsReplenishmentRecord>> pageReplenishments(@Valid PageQuery query) {
        return Result.ok(opsReplenishmentService.pageH5Replenishments(query));
    }
}
