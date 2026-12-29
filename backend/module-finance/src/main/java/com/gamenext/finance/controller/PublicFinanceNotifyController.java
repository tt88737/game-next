package com.gamenext.finance.controller;

import com.gamenext.common.web.ClientIpResolver;
import com.gamenext.finance.service.FinanceGatewayNotifyService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 三方支付/代付网关免登录异步回调入口。
 */
@RestController
@RequestMapping("/api/v1/public/finance/notify")
@RequiredArgsConstructor
public class PublicFinanceNotifyController {

    private final FinanceGatewayNotifyService notifyService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping(value = "/{channelCode}", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> receiveNotify(@PathVariable("channelCode") String channelCode,
                                                @RequestBody(required = false) String rawBody,
                                                HttpServletRequest request) {
        String clientIp = clientIpResolver.resolve(request);
        Map<String, String> headers = extractHeaders(request);
        String response = notifyService.handleNotify(channelCode, clientIp, headers, rawBody);
        return ResponseEntity.ok(response);
    }

    private Map<String, String> extractHeaders(HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            headers.put(name.toLowerCase(Locale.ROOT), request.getHeader(name));
        }
        return headers;
    }
}
