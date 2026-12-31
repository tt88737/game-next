package com.gamenext.system.controller;

import com.gamenext.common.result.Result;
import com.gamenext.common.web.ClientIpResolver;
import com.gamenext.system.dto.LegalConsentReq;
import com.gamenext.system.dto.LegalDocumentVO;
import com.gamenext.system.service.LegalDocumentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/h5/legal")
@PreAuthorize("hasRole('H5')")
@RequiredArgsConstructor
public class H5LegalController {

    private final LegalDocumentService legalDocumentService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/pending-reconsent")
    public Result<List<LegalDocumentVO>> pendingReconsent(
            @RequestParam(name = "locale", required = false, defaultValue = "zh-CN") String locale) {
        return Result.ok(legalDocumentService.listPendingReconsent(locale));
    }

    @PostMapping("/consent")
    public Result<Void> submitConsent(@Valid @RequestBody LegalConsentReq req, HttpServletRequest request) {
        String ip = clientIpResolver.resolve(request);
        legalDocumentService.submitConsent(req, ip);
        return Result.ok();
    }
}
