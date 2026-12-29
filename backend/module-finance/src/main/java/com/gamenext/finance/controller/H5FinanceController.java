package com.gamenext.finance.controller;

import com.gamenext.common.result.PageResult;
import com.gamenext.common.result.Result;
import com.gamenext.finance.dto.*;
import com.gamenext.finance.service.FinancePayChannelService;
import com.gamenext.finance.service.FinanceRechargeService;
import com.gamenext.finance.service.FinanceWalletService;
import com.gamenext.finance.service.FinanceWithdrawService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/finance")
@RequiredArgsConstructor
public class H5FinanceController {

    private final FinanceWalletService walletService;
    private final FinanceRechargeService rechargeService;
    private final FinanceWithdrawService withdrawService;
    private final FinancePayChannelService payChannelService;

    @GetMapping("/channels")
    public Result<List<FinancePayChannelVO>> listChannels() {
        return Result.ok(payChannelService.listEnabledH5Channels());
    }

    @GetMapping("/wallet")
    public Result<WalletVO> wallet() {
        return Result.ok(walletService.getMyWallet());
    }

    @GetMapping("/ledger/page")
    public Result<PageResult<WalletLedgerVO>> ledgerPage(@Valid LedgerPageQuery query) {
        return Result.ok(walletService.pageH5Ledgers(query));
    }

    @PostMapping("/recharge")
    public Result<RechargeOrderVO> createRecharge(@Valid @RequestBody RechargeCreateReq req) {
        return Result.ok(rechargeService.createOrder(req));
    }

    @GetMapping("/recharge/page")
    public Result<PageResult<RechargeOrderVO>> rechargePage(@Valid RechargePageQuery query) {
        return Result.ok(rechargeService.pageH5Orders(query));
    }

    @PostMapping("/withdraw")
    public Result<WithdrawOrderVO> createWithdraw(@Valid @RequestBody WithdrawCreateReq req) {
        return Result.ok(withdrawService.createOrder(req));
    }

    @GetMapping("/withdraw/page")
    public Result<PageResult<WithdrawOrderVO>> withdrawPage(@Valid WithdrawPageQuery query) {
        return Result.ok(withdrawService.pageH5Orders(query));
    }
}
