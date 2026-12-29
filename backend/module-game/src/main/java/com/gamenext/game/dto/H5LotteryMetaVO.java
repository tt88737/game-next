package com.gamenext.game.dto;

import lombok.Data;

import java.util.List;

@Data
public class H5LotteryMetaVO {

    private List<LotteryRoomConfigVO> rooms;
    private List<LotteryPlayConfigVO> plays;
}
