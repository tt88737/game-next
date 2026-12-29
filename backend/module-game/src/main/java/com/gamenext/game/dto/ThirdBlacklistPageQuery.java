package com.gamenext.game.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ThirdBlacklistPageQuery extends PageQuery {

    private Long userId;
    private String providerCode;

    public void setPage(long page) {
        setPageNo(page);
    }

    public void setSize(long size) {
        setPageSize(size);
    }
}
