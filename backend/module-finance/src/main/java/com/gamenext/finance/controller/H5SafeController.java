package com.gamenext.finance.controller;

import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.finance.dto.SafeInfoVO;
import com.gamenext.finance.dto.SafeRecordPageQuery;
import com.gamenext.finance.dto.SafeRecordVO;
import com.gamenext.finance.dto.SafeTransferReq;
import com.gamenext.finance.service.SafeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/h5/safe")
@RequiredArgsConstructor
public class H5SafeController {

    private final SafeService safeService;

    @GetMapping("/info")
    public Result<SafeInfoVO> info() {
        return Result.ok(safeService.getInfo());
    }

    @PostMapping("/transfer-in")
    public Result<Void> transferIn(@Valid @RequestBody SafeTransferReq req) {
        safeService.transferIn(req);
        return Result.ok();
    }

    @PostMapping("/transfer-out")
    public Result<Void> transferOut(@Valid @RequestBody SafeTransferReq req) {
        safeService.transferOut(req);
        return Result.ok();
    }

    @GetMapping("/records")
    public Result<PageResult<SafeRecordVO>> records(@Valid SafeRecordPageQuery query) {
        return Result.ok(safeService.pageH5Records(query));
    }
}
