package com.gamenext.finance.controller;

import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.finance.dto.SafeRecordPageQuery;
import com.gamenext.finance.dto.SafeRecordVO;
import com.gamenext.finance.service.SafeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/safe")
@RequiredArgsConstructor
public class AdminSafeController {

    private final SafeService safeService;

    @PreAuthorize("@perm.has('finance:safe:list')")
    @GetMapping("/records")
    public Result<PageResult<SafeRecordVO>> records(@Valid SafeRecordPageQuery query) {
        return Result.ok(safeService.pageAdminRecords(query));
    }

    @PreAuthorize("@perm.has('finance:safe:settle')")
    @PostMapping("/settle-interest")
    public Result<Map<String, Object>> settleInterest() {
        return Result.ok(safeService.settleDailyInterest());
    }
}
