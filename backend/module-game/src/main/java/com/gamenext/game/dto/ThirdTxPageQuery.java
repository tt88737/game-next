package com.gamenext.game.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ThirdTxPageQuery extends PageQuery {

    private String providerCode;
    private Long userId;
    private String roundOrderNo;
    private String externalTxId;
    private String action;

    public void setPage(long page) {
        setPageNo(page);
    }

    public void setSize(long size) {
        setPageSize(size);
    }
}
