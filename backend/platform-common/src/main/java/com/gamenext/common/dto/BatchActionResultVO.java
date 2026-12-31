package com.gamenext.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 通用批量操作响应结构。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchActionResultVO {

    private int total;
    private int successCount;
    private int failCount;
    @Builder.Default
    private List<ItemResult> results = new ArrayList<>();

    public static BatchActionResultVO of(List<ItemResult> results) {
        int success = 0;
        int fail = 0;
        for (ItemResult item : results) {
            if (item.isSuccess()) {
                success++;
            } else {
                fail++;
            }
        }
        return BatchActionResultVO.builder()
                .total(results.size())
                .successCount(success)
                .failCount(fail)
                .results(results)
                .build();
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemResult {
        private Long id;
        private boolean success;
        private String message;

        public static ItemResult ok(Long id, String message) {
            return new ItemResult(id, true, message == null ? "OK" : message);
        }

        public static ItemResult fail(Long id, String message) {
            return new ItemResult(id, false, message == null ? "操作失败" : message);
        }
    }
}
