package com.gamenext.system.dto;

import java.util.List;

/**
 * 新站开站初始化自检清单
 */
public record SiteSetupChecklistVO(
        int completedCount,
        int totalCount,
        int progressPercent,
        List<ChecklistItem> items
) {
    public record ChecklistItem(
            String code,
            String title,
            boolean completed,
            String hint,
            String route
    ) {
    }
}
