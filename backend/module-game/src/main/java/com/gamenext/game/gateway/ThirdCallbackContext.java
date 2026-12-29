package com.gamenext.game.gateway;

import com.gamenext.game.entity.GameProvider;
import lombok.Builder;
import lombok.Data;

import java.util.Map;

@Data
@Builder
public class ThirdCallbackContext {

    private String providerCode;
    private String action;
    private String clientIp;
    private String rawBody;
    private Map<String, String> headers;
    private GameProvider provider;
}
