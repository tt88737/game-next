package com.gamenext.common.api;

import java.math.BigDecimal;

/**
 * 跨模块只读系统参数查询接口
 */
public interface SysConfigQueryApi {

    /**
     * 读取字符串类型系统参数，未配置或异常时返回默认值
     */
    String getString(String configKey, String defaultValue);

    /**
     * 读取数值类型系统参数，未配置、格式非法或异常时返回默认值
     */
    BigDecimal getDecimal(String configKey, BigDecimal defaultValue);
}
