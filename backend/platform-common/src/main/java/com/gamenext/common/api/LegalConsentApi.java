package com.gamenext.common.api;

/**
 * 法律协议同意留痕跨模块契约（由 module-system 实现，供 module-member 注册流程调用）。
 */
public interface LegalConsentApi {

    /**
     * 幂等记录会员同意指定类型法律协议的留痕。
     */
    void recordConsent(Long userId, String docType, String version, String clientIp);

    /**
     * 获取指定协议在对应语种（回退 en-US -> zh-CN）的当前已发布版本号，不存在返回 null。
     */
    String getPublishedVersion(String docType, String locale);
}
