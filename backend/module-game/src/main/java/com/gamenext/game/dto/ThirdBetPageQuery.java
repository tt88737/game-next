package com.gamenext.game.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ThirdBetPageQuery extends PageQuery {

    private String categoryCode;
    private String providerCode;
    private String gameCode;
    private Long userId;
    private String username;
    private String roundOrderNo;
    private String outcome;

    public void setPage(long page) {
        setPageNo(page);
    }

    public void setSize(long size) {
        setPageSize(size);
    }
}
