package com.gamenext.game.dto;

import lombok.Data;

import java.util.List;

@Data
public class H5ThirdMetaVO {

    private List<GameCategoryVO> categories;
    private List<GameProviderVO> providers;
}
