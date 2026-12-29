package com.gamenext.member.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class VipOverviewVO {

    private Integer vipLevel;
    private Long vipExp;
    private Long nextLevelExp;
    private BigDecimal washRate;
    private List<VipLevelItemVO> levels;

    @Data
    public static class VipLevelItemVO {
        private Integer levelId;
        private String levelName;
        private Long requiredExp;
        private BigDecimal upgradeBonus;
        private BigDecimal weeklyBonus;
        private BigDecimal monthlyBonus;
        private BigDecimal washRate;
        private Boolean unlocked;
        private Boolean upgradeClaimed;
        private Boolean weeklyClaimed;
        private Boolean monthlyClaimed;
    }
}
