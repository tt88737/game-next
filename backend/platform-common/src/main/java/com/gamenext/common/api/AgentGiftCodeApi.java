package com.gamenext.common.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * 代理自建礼包码契约（由 module-activity 实现，供 module-member H5 代理中心调用）。
 */
public interface AgentGiftCodeApi {

    /**
     * 查询当前代理创建的礼包码列表。
     */
    List<AgentGiftCodeDTO> listAgentGiftCodes(Long creatorUserId);

    /**
     * 扣减当前代理可用余额并生成归属该代理的礼包码。
     */
    AgentGiftCodeDTO createAgentGiftCode(Long creatorUserId, BigDecimal totalAmount, Integer maxCount);
}
