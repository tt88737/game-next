package com.gamenext.system.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ReplenishmentPageQuery extends PageQuery {

    private String status;
    private String utrNo;
    private String username;

    public void setPage(long page) {
        setPageNo(page);
    }

    public void setSize(long size) {
        setPageSize(size);
    }
}
