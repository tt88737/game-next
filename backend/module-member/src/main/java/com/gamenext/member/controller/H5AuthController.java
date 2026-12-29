package com.gamenext.member.controller;

import com.gamenext.common.result.Result;
import com.gamenext.member.dto.ForgetPasswordReq;
import com.gamenext.member.dto.H5AuthResp;
import com.gamenext.member.dto.H5LoginReq;
import com.gamenext.member.dto.H5RegisterReq;
import com.gamenext.member.dto.SendOtpReq;
import com.gamenext.member.service.MemberAuthService;
import com.gamenext.member.service.OtpService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/h5/auth")
@RequiredArgsConstructor
public class H5AuthController {

    private final MemberAuthService memberAuthService;
    private final OtpService otpService;

    @PostMapping("/send-otp")
    public Result<Void> sendOtp(@Valid @RequestBody SendOtpReq req, HttpServletRequest request) {
        otpService.sendPublicOtp(req.getScene(), req.getTarget(), extractClientIp(request));
        return Result.ok();
    }

    @PostMapping("/register")
    public Result<H5AuthResp> register(@Valid @RequestBody H5RegisterReq req, HttpServletRequest request) {
        String ip = extractClientIp(request);
        String ua = request.getHeader("User-Agent");
        String deviceFp = extractDeviceFp(req.getDeviceFp(), request);
        return Result.ok(memberAuthService.register(req, ip, ua, deviceFp));
    }

    @PostMapping("/login")
    public Result<H5AuthResp> login(@Valid @RequestBody H5LoginReq req, HttpServletRequest request) {
        String ip = extractClientIp(request);
        String ua = request.getHeader("User-Agent");
        String deviceFp = extractDeviceFp(req.getDeviceFp(), request);
        return Result.ok(memberAuthService.login(req, ip, ua, deviceFp));
    }

    private String extractDeviceFp(String bodyFp, HttpServletRequest request) {
        String fp = StringUtils.hasText(bodyFp) ? bodyFp.trim() : request.getHeader("X-Device-Fp");
        if (!StringUtils.hasText(fp)) {
            return "";
        }
        String trimmed = fp.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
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

    @PostMapping("/forget-password")
    public Result<Void> forgetPassword(@Valid @RequestBody ForgetPasswordReq req) {
        memberAuthService.forgetPassword(req);
        return Result.ok();
    }
}
