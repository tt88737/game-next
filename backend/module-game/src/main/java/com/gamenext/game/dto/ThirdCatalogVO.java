package com.gamenext.game.dto;

import lombok.Data;

@Data
public class ThirdCatalogVO {

    private Long id;
    private String gameCode;
    private String providerCode;
    private String categoryCode;
    private String gameName;
    private String coverUrl;
    private Integer status;
    private Integer sortOrder;
    private String externalGameId;
    private Integer supportDemo;
    private String deviceType;
}
