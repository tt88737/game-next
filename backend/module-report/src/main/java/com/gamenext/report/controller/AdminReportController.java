package com.gamenext.report.controller;

import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.report.dto.AgentReportVO;
import com.gamenext.report.dto.DailyReportVO;
import com.gamenext.report.dto.DashboardReportVO;
import com.gamenext.report.service.ReportService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/report")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminReportController {

    private final ReportService reportService;

    @GetMapping("/dashboard")
    public Result<DashboardReportVO> dashboard(
            @RequestParam(name = "excludeTest", required = false, defaultValue = "true") boolean excludeTest) {
        return Result.ok(reportService.getDashboard(excludeTest));
    }

    @GetMapping("/daily")
    public Result<List<DailyReportVO>> daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "excludeTest", required = false, defaultValue = "true") boolean excludeTest) {
        return Result.ok(reportService.getDailyReport(startDate, endDate, excludeTest));
    }

    @GetMapping("/agent")
    public Result<PageResult<AgentReportVO>> agent(
            @RequestParam(required = false) String account,
            @Valid PageQuery query) {
        return Result.ok(reportService.pageAgentReport(account, query));
    }
}
