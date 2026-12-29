package com.gamenext.system.dto;

import java.util.Map;

public record I18nOverridesVO(
        Map<String, String> zhCn,
        Map<String, String> enUs
) {
}
