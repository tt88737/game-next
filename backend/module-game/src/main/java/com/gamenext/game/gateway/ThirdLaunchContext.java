package com.gamenext.game.gateway;

import com.gamenext.game.entity.GameProvider;
import com.gamenext.game.entity.GameThirdCatalog;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ThirdLaunchContext {

    private Long userId;
    private String memberAccount;
    private String sessionId;
    private String mode;
    private String device;
    private String returnUrl;
    private GameProvider provider;
    private GameThirdCatalog catalog;
}
