package com.gamenext.game.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class AdminIssuePageQuery extends PageQuery {

    private String gameKind;
    private String roomCode;
    private Integer status;
}
