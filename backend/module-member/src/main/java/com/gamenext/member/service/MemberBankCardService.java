package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.BankCardCreateReq;
import com.gamenext.member.dto.BankCardVO;
import com.gamenext.member.entity.MemberBankCard;
import com.gamenext.member.mapper.MemberBankCardMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MemberBankCardService {

    private static final Set<String> ALLOWED_ACCOUNT_TYPES = Set.of("BANK", "USDT", "EWALLET");

    private final MemberBankCardMapper memberBankCardMapper;

    public List<BankCardVO> listMyBankCards() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<MemberBankCard> cards = memberBankCardMapper.selectList(
                new LambdaQueryWrapper<MemberBankCard>()
                        .eq(MemberBankCard::getUserId, userId)
                        .orderByDesc(MemberBankCard::getIsDefault)
                        .orderByDesc(MemberBankCard::getId)
        );
        return cards.stream().map(c -> new BankCardVO(
                c.getId(),
                c.getBankName(),
                c.getAccountName(),
                c.getCardNo(),
                c.getIfscCode(),
                StringUtils.hasText(c.getAccountType()) ? c.getAccountType() : "BANK",
                c.getNetwork() == null ? "" : c.getNetwork(),
                c.getIsDefault(),
                c.getCreateTime()
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createBankCard(BankCardCreateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        String accountType = StringUtils.hasText(req.getAccountType())
                ? req.getAccountType().trim().toUpperCase()
                : "BANK";
        if (!ALLOWED_ACCOUNT_TYPES.contains(accountType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "账户类型仅支持 BANK/USDT/EWALLET");
        }
        String network = req.getNetwork() == null ? "" : req.getNetwork().trim();
        int isDefault = (req.getIsDefault() != null && req.getIsDefault() == 1) ? 1 : 0;

        if (isDefault == 1) {
            memberBankCardMapper.update(
                    null,
                    new LambdaUpdateWrapper<MemberBankCard>()
                            .eq(MemberBankCard::getUserId, userId)
                            .set(MemberBankCard::getIsDefault, 0)
            );
        }

        MemberBankCard card = new MemberBankCard();
        card.setUserId(userId);
        card.setBankName(req.getBankName().trim());
        card.setAccountName(req.getAccountName().trim());
        card.setCardNo(req.getCardNo().trim());
        card.setIfscCode(req.getIfscCode() == null ? "" : req.getIfscCode().trim());
        card.setAccountType(accountType);
        card.setNetwork(network);
        card.setIsDefault(isDefault);
        card.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberBankCardMapper.insert(card);
        return card.getId();
    }
}
