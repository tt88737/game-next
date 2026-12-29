package com.gamenext.game.controller;

import com.gamenext.common.web.ClientIpResolver;
import com.gamenext.game.service.GameSeamlessCallbackService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 免登录三方游戏无缝钱包回调网关。
 */
@RestController
@RequestMapping("/api/v1/callback/game")
@RequiredArgsConstructor
public class GameCallbackController {

    private final GameSeamlessCallbackService callbackService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/{providerCode}/{action}")
    public Map<String, Object> callback(@PathVariable("providerCode") String providerCode,
                                        @PathVariable("action") String action,
                                        @RequestBody(required = false) String rawBody,
                                        HttpServletRequest request) {
        Map<String, String> headers = new LinkedHashMap<>();
        Enumeration<String> headerNames = request.getHeaderNames();
        if (headerNames != null) {
            while (headerNames.hasMoreElements()) {
                String name = headerNames.nextElement();
                headers.put(name, request.getHeader(name));
            }
        }
        String clientIp = clientIpResolver.resolve(request);
        return callbackService.handleCallback(
                providerCode,
                action,
                clientIp,
                request.getRequestURI(),
                rawBody == null ? "{}" : rawBody,
                headers
        );
    }
}
