package com.gamenext.report.controller;

import com.gamenext.common.result.Result;
import com.gamenext.report.dto.PendingCountsVO;
import com.gamenext.report.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端工作台轻量实时接口。
 */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final ReportService reportService;

    @GetMapping("/pending-counts")
    public Result<PendingCountsVO> pendingCounts() {
        return Result.ok(reportService.getPendingCounts());
    }
}
