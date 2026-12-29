package com.gamenext.game.gateway.transfer;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 三方游戏目录同步项。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ThirdGameCatalogItem {

    private String externalGameId;
    private String gameCode;
    private String gameName;
    private String categoryCode;
    private String coverUrl;
    private Integer supportDemo;
    private String deviceType;
    private Integer status;
}
