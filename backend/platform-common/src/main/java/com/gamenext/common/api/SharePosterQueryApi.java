package com.gamenext.common.api;

import java.util.List;

/**
 * 推广海报只读查询契约（由 module-system 实现，供 module-member 跨模块查询）。
 */
public interface SharePosterQueryApi {

    /**
     * 查询启用状态的推广海报列表。
     */
    List<SharePosterDTO> listEnabledPosters();
}
