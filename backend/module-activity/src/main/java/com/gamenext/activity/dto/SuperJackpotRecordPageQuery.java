package com.gamenext.activity.dto;

import com.gamenext.common.result.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class SuperJackpotRecordPageQuery extends PageQuery {

    private String status;
    private Long userId;
    private String gameCode;

    public void setPage(long page) {
        setPageNo(page);
    }

    public void setSize(long size) {
        setPageSize(size);
    }
}
