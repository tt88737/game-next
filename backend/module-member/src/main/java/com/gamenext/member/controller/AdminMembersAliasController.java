package com.gamenext.member.controller;

import com.gamenext.common.audit.AuditLog;
import com.gamenext.common.result.Result;
import com.gamenext.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/members")
@RequiredArgsConstructor
public class AdminMembersAliasController {

    private final MemberService memberService;

    @AuditLog(module = "会员管理", action = "重置会员2FA")
    @PreAuthorize("@perm.has('member:user:reset-totp')")
    @PostMapping("/{id}/reset-totp")
    public Result<Void> resetTotp(@PathVariable Long id) {
        memberService.resetTotp(id);
        return Result.ok();
    }
}
