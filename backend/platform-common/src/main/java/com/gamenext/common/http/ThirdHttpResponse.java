package com.gamenext.common.http;

/**
 * 公共三方 HTTP 响应封装（异常不抛出，统一收口到 error 字段便于上层审计入库）。
 */
public record ThirdHttpResponse(int statusCode, String body, String error, long latencyMs) {

    public boolean is2xx() {
        return error == null && statusCode >= 200 && statusCode < 300;
    }
}
