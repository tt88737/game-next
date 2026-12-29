package com.gamenext.activity.controller;

import com.gamenext.activity.dto.H5MallProductVO;
import com.gamenext.activity.dto.MallExchangeReq;
import com.gamenext.activity.dto.MallOrderVO;
import com.gamenext.activity.dto.MallRaffleBuyReq;
import com.gamenext.activity.dto.MemberAddressSaveReq;
import com.gamenext.activity.dto.MemberAddressVO;
import com.gamenext.activity.service.MallService;
import com.gamenext.common.result.PageQuery;
import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/h5/mall")
@RequiredArgsConstructor
public class H5MallController {

    private final MallService mallService;

    @GetMapping("/account")
    public Result<Map<String, Object>> account() {
        return Result.ok(mallService.getMyScoreAccount());
    }

    @GetMapping("/products")
    public Result<List<H5MallProductVO>> products(@RequestParam(value = "kind", required = false) Integer kind) {
        return Result.ok(mallService.listH5Products(kind, null));
    }

    @PostMapping("/exchange")
    public Result<MallOrderVO> exchange(@Valid @RequestBody MallExchangeReq req) {
        return Result.ok(mallService.exchange(req));
    }

    @PostMapping("/raffle/buy")
    public Result<Map<String, Object>> buyRaffle(@Valid @RequestBody MallRaffleBuyReq req) {
        return Result.ok(mallService.buyRaffle(req));
    }

    @GetMapping("/orders")
    public Result<PageResult<Map<String, Object>>> orders(@Valid PageQuery query,
                                                        @RequestParam(value = "kind", required = false) Integer kind) {
        return Result.ok(mallService.pageH5Orders(query, kind));
    }

    @GetMapping("/points-records")
    public Result<Map<String, Object>> pointsRecords(
            @RequestParam(value = "page", defaultValue = "1") long page,
            @RequestParam(value = "size", defaultValue = "15") long size) {
        return Result.ok(mallService.pagePointsRecords(page, size));
    }

    @GetMapping("/addresses")
    public Result<List<MemberAddressVO>> listAddresses() {
        return Result.ok(mallService.listAddresses());
    }

    @PostMapping("/addresses")
    public Result<MemberAddressVO> saveAddress(@Valid @RequestBody MemberAddressSaveReq req) {
        return Result.ok(mallService.saveAddress(req));
    }

    @DeleteMapping("/addresses/{id}")
    public Result<Void> deleteAddress(@PathVariable("id") Long id) {
        mallService.deleteAddress(id);
        return Result.ok();
    }
}
