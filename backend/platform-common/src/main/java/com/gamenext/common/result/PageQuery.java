package com.gamenext.common.result;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 扁平分页查询参数，内置条数上限保护。
 */
@Data
public class PageQuery {

    public static final int MAX_PAGE_SIZE = 100;

    @Min(value = 1, message = "页码最小为 1")
    private long pageNo = 1;

    @Min(value = 1, message = "每页条数最小为 1")
    @Max(value = MAX_PAGE_SIZE, message = "每页条数最大为 100")
    private long pageSize = 20;
}
