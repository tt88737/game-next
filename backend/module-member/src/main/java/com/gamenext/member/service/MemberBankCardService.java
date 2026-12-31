package com.gamenext.member.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.api.SysConfigQueryApi;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.member.dto.BankCardCreateReq;
import com.gamenext.member.dto.BankCardVO;
import com.gamenext.member.entity.MemberBankCard;
import com.gamenext.member.mapper.MemberBankCardMapper;
import com.gamenext.member.validation.LocalPayValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MemberBankCardService {

    private static final Set<String> ALLOWED_ACCOUNT_TYPES = Set.of(
            "BANK", "BANK_CARD", "USDT", "USDT_TRC20", "EWALLET", "PIX", "UPI", "GCASH", "PAYMAYA"
    );

    private final MemberBankCardMapper memberBankCardMapper;
    private final SysConfigQueryApi sysConfigQueryApi;
    private final ObjectMapper objectMapper;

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
                c.getPixKeyType() == null ? "" : c.getPixKeyType(),
                c.getTaxId() == null ? "" : c.getTaxId(),
                c.getWalletAccount() == null ? "" : c.getWalletAccount(),
                c.getIsDefault(),
                c.getCreateTime()
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createBankCard(BankCardCreateReq req) {
        Long userId = SecurityUtils.getCurrentUserId();
        String accountType = StringUtils.hasText(req.getAccountType())
                ? req.getAccountType().trim().toUpperCase(Locale.ROOT)
                : "BANK";
        if (!ALLOWED_ACCOUNT_TYPES.contains(accountType)) {
            throw new BizException(ErrorCode.PARAM_ERROR,
                    "账户类型仅支持 BANK/BANK_CARD/USDT/USDT_TRC20/EWALLET/PIX/UPI/GCASH/PAYMAYA");
        }
        assertWithdrawAccountTypeEnabled(accountType);

        String rawCardNo = req.getCardNo() == null ? "" : req.getCardNo().trim();
        String rawWallet = req.getWalletAccount() == null ? "" : req.getWalletAccount().trim();
        String effectiveCardNo = StringUtils.hasText(rawCardNo) ? rawCardNo : rawWallet;
        String effectiveWallet = StringUtils.hasText(rawWallet) ? rawWallet : rawCardNo;
        String ifscCode = req.getIfscCode() == null ? "" : req.getIfscCode().trim().toUpperCase(Locale.ROOT);
        String network = req.getNetwork() == null ? "" : req.getNetwork().trim().toUpperCase(Locale.ROOT);
        String pixKeyType = req.getPixKeyType() == null ? "" : req.getPixKeyType().trim().toUpperCase(Locale.ROOT);
        String rawTaxId = req.getTaxId() == null ? "" : req.getTaxId().trim();
        String taxId = "PIX".equals(accountType) ? LocalPayValidator.normalizeDigits(rawTaxId) : rawTaxId;

        if (!StringUtils.hasText(effectiveCardNo)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "收款账号/卡号不能为空");
        }
        LocalPayValidator.validate(accountType, effectiveCardNo, effectiveWallet, ifscCode, network, pixKeyType, taxId);

        // PIX 手机号入库前清洗空格、括号与短横线（与校验口径一致）
        if ("PIX".equals(accountType) && "PHONE".equals(pixKeyType)) {
            effectiveWallet = effectiveWallet.replaceAll("[\\s()-]", "");
            effectiveCardNo = effectiveCardNo.replaceAll("[\\s()-]", "");
        }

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
        card.setCardNo(effectiveCardNo);
        card.setIfscCode(ifscCode);
        card.setAccountType(accountType);
        card.setNetwork(network);
        card.setPixKeyType(StringUtils.hasText(pixKeyType) ? pixKeyType : null);
        card.setTaxId(StringUtils.hasText(taxId) ? taxId : null);
        card.setWalletAccount(StringUtils.hasText(effectiveWallet) ? effectiveWallet : null);
        card.setIsDefault(isDefault);
        card.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        memberBankCardMapper.insert(card);
        return card.getId();
    }

    private void assertWithdrawAccountTypeEnabled(String accountType) {
        String raw = sysConfigQueryApi.getString("site_feature_flags_json", null);
        if (!StringUtils.hasText(raw)) {
            return;
        }
        try {
            Map<String, Object> flags = objectMapper.readValue(raw, new TypeReference<>() {});
            Object wtObj = flags.get("enabledWithdrawTypes");
            if (!(wtObj instanceof List<?> list) || list.isEmpty()) {
                return;
            }
            List<String> enabled = list.stream()
                    .filter(String.class::isInstance)
                    .map(s -> ((String) s).trim().toUpperCase(Locale.ROOT))
                    .toList();
            boolean allowed = switch (accountType) {
                case "BANK", "BANK_CARD" -> enabled.contains("BANK_CARD");
                case "USDT", "USDT_TRC20" -> enabled.contains("USDT_TRC20");
                case "PIX" -> enabled.contains("PIX");
                case "UPI" -> enabled.contains("UPI");
                case "GCASH" -> enabled.contains("GCASH");
                case "PAYMAYA" -> enabled.contains("PAYMAYA");
                case "EWALLET" -> enabled.contains("UPI") || enabled.contains("PIX")
                        || enabled.contains("GCASH") || enabled.contains("PAYMAYA");
                default -> false;
            };
            if (!allowed) {
                throw new BizException(ErrorCode.FORBIDDEN, "当前站点未开启该收款账户类型：" + accountType);
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "站点提现策略配置异常，请联系管理员");
        }
    }
}
