package com.gamenext.report.controller;

import com.gamenext.common.result.Result;
import com.gamenext.report.dto.AdvancedReportVO;
import com.gamenext.report.dto.CohortReportVO;
import com.gamenext.report.dto.GameReportVO;
import com.gamenext.report.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

@RestController
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminAdvancedReportController {

    private final ReportService reportService;

    @PreAuthorize("@perm.has('report:advanced:list')")
    @GetMapping("/api/v1/admin/reports/advanced")
    public Result<AdvancedReportVO> advanced(
            @RequestParam(name = "days", required = false, defaultValue = "7") int days) {
        return Result.ok(reportService.getAdvancedReport(days));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping({"/api/v1/admin/report/cohort", "/api/v1/admin/reports/cohort"})
    public Result<List<CohortReportVO>> cohort(
            @RequestParam(name = "days", required = false, defaultValue = "14") int days,
            @RequestParam(name = "channelCode", required = false) String channelCode) {
        return Result.ok(reportService.getCohortReport(days, channelCode));
    }

    @PreAuthorize("@perm.has('report:game:list')")
    @GetMapping("/api/v1/admin/reports/game")
    public Result<List<GameReportVO>> game(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "gameType", required = false, defaultValue = "ALL") String gameType,
            @RequestParam(name = "excludeTest", required = false, defaultValue = "true") boolean excludeTest) {
        return Result.ok(reportService.getGameReport(startDate, endDate, gameType, excludeTest));
    }

    @PreAuthorize("@perm.has('report:game:list')")
    @GetMapping(value = "/api/v1/admin/reports/game/export", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> exportGame(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "gameType", required = false, defaultValue = "ALL") String gameType,
            @RequestParam(name = "excludeTest", required = false, defaultValue = "true") boolean excludeTest) {
        byte[] csvBytes = reportService.exportGameReportCsv(startDate, endDate, gameType, excludeTest);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename("game-report.csv").build());
        return ResponseEntity.ok().headers(headers).body(csvBytes);
    }
}
