package com.gamenext.member.controller;

import com.gamenext.common.result.Result;
import com.gamenext.member.dto.*;
import com.gamenext.member.service.MemberComplianceService;
import com.gamenext.member.service.MemberService;
import com.gamenext.member.service.OtpService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/h5/member")
@RequiredArgsConstructor
public class H5MemberController {

    private final MemberService memberService;
    private final MemberComplianceService memberComplianceService;
    private final OtpService otpService;

    @PostMapping("/send-otp")
    public Result<Void> sendOtp(@Valid @RequestBody SendOtpReq req, HttpServletRequest request) {
        otpService.sendMemberOtp(req.getScene(), req.getTarget(), extractClientIp(request));
        return Result.ok();
    }

    private String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            String first = xff.split(",")[0].trim();
            if (StringUtils.hasText(first)) {
                return first;
            }
        }
        String xri = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(xri)) {
            return xri.trim();
        }
        return request.getRemoteAddr();
    }

    @GetMapping("/profile")
    public Result<MemberProfileVO> profile() {
        return Result.ok(memberService.getCurrentProfile());
    }

    @PostMapping("/change-password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordReq req) {
        memberService.changePassword(req);
        return Result.ok();
    }

    @PostMapping("/bind-contact")
    public Result<Void> bindContact(@Valid @RequestBody BindContactReq req) {
        memberService.bindContact(req);
        return Result.ok();
    }

    @PostMapping("/avatar")
    public Result<Void> updateAvatar(@Valid @RequestBody UpdateAvatarReq req) {
        memberService.updateAvatar(req);
        return Result.ok();
    }

    @PostMapping("/totp/setup")
    public Result<TotpSetupVO> setupTotp() {
        return Result.ok(memberService.setupTotp());
    }

    @PostMapping("/totp/enable")
    public Result<Void> enableTotp(@Valid @RequestBody TotpCodeReq req) {
        memberService.enableTotp(req);
        return Result.ok();
    }

    @PostMapping("/totp/disable")
    public Result<Void> disableTotp(@Valid @RequestBody TotpCodeReq req) {
        memberService.disableTotp(req);
        return Result.ok();
    }

    // ==================== 负责任博彩自助工具（Spec 53） ====================

    @GetMapping("/responsible-gaming")
    public Result<ResponsibleGamingVO> getResponsibleGaming() {
        return Result.ok(memberComplianceService.getMyResponsibleGaming());
    }

    @PutMapping("/responsible-gaming")
    public Result<ResponsibleGamingVO> updateResponsibleGaming(@Valid @RequestBody ResponsibleGamingUpdateReq req) {
        return Result.ok(memberComplianceService.updateMyResponsibleGaming(req));
    }

    // ==================== KYC 实名认证（Spec 53） ====================

    @PostMapping("/kyc/upload")
    public Result<Map<String, String>> uploadKycFile(@RequestParam("file") MultipartFile file) {
        return Result.ok(memberComplianceService.uploadKycImage(file));
    }

    @GetMapping("/kyc/file")
    public ResponseEntity<Resource> readKycFile(@RequestParam("path") String path) {
        return memberComplianceService.readKycFile(path, false);
    }

    @GetMapping("/kyc")
    public Result<KycSubmissionVO> getMyKyc() {
        return Result.ok(memberComplianceService.getMyLatestKyc());
    }

    @PostMapping("/kyc/submit")
    public Result<KycSubmissionVO> submitKyc(@Valid @RequestBody KycSubmitReq req) {
        return Result.ok(memberComplianceService.submitKyc(req));
    }
}
