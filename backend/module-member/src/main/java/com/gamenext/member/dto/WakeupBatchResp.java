package com.gamenext.member.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class WakeupBatchResp {

    private int processedCount;
    private int messageCount;
    private int bonusCount;
}
