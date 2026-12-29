package com.gamenext.member.controller;

import com.gamenext.common.result.Result;
import com.gamenext.member.dto.BankCardCreateReq;
import com.gamenext.member.dto.BankCardVO;
import com.gamenext.member.service.MemberBankCardService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/finance/bank-cards")
@RequiredArgsConstructor
public class H5BankCardController {

    private final MemberBankCardService memberBankCardService;

    @GetMapping
    public Result<List<BankCardVO>> list() {
        return Result.ok(memberBankCardService.listMyBankCards());
    }

    @PostMapping
    public Result<Long> create(@Valid @RequestBody BankCardCreateReq req) {
        return Result.ok(memberBankCardService.createBankCard(req));
    }
}
