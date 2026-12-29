package com.gamenext.common.api;

/**
 * 跨模块系统参数写入接口（由 module-system 实现）。
 */
public interface SysConfigMutationApi {

    /**
     * 更新或新增系统参数值。
     */
    void upsertValue(String configKey, String configName, String configValue, String configGroup, String remark);
}
