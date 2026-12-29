package com.gamenext.common.exception;

import lombok.Getter;

/**
 * 平台统一业务错误码。
 */
@Getter
public enum ErrorCode {

    PARAM_ERROR(40001, "请求参数错误"),
    UNAUTHORIZED(40100, "未登录或登录已过期"),
    FORBIDDEN(40300, "无权限访问该资源"),
    NOT_FOUND(40400, "目标资源不存在"),
    DUPLICATE_DATA(40900, "数据已存在，请勿重复提交"),
    BIZ_ERROR(50000, "业务处理失败"),
    ORDER_ALREADY_HANDLED(50001, "订单已处理，请勿重复操作"),
    INSUFFICIENT_BALANCE(50002, "可用余额不足"),
    TURNOVER_NOT_MET(50003, "剩余打码量未清零，暂不可提现"),
    SYSTEM_ERROR(50099, "系统繁忙，请稍后重试");

    private final int code;
    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
