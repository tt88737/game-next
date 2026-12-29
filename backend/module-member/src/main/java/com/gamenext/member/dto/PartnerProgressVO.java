package com.gamenext.member.dto;

import com.gamenext.member.entity.MemberAgentApplication;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class PartnerProgressVO {

    private long directCount;
    private long activeDirectCount;
    private BigDecimal teamValidBet;
    private MemberAgentApplication latestApplication;
    private List<PartnerTierItem> tiers;

    @Data
    public static class PartnerTierItem {
        private Long id;
        private String tierName;
        private Integer minActiveMembers;
        private BigDecimal minTeamBet;
        private BigDecimal bonusAmount;
        private Integer sortOrder;
        private boolean reached;
    }
}
