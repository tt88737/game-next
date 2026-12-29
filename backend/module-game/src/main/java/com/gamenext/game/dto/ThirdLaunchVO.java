package com.gamenext.game.dto;

import lombok.Data;

@Data
public class ThirdLaunchVO {

    private String sessionId;
    private String gameCode;
    private String providerCode;
    private String walletMode;
    private String mode;
    private String launchUrl;
    private boolean isSim;
}
