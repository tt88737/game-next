package com.gamenext.member.validation;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.util.StringUtils;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 本地化支付收款账户格式校验器（与 H5 端 localPayValidator.ts 同构）。
 */
public final class LocalPayValidator {

    public static final Set<String> ALLOWED_PIX_KEY_TYPES = Set.of("CPF", "EMAIL", "PHONE", "RANDOM");

    private static final Pattern BANK_CARD_PATTERN = Pattern.compile("^\\d{10,24}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern BR_PHONE_PATTERN = Pattern.compile("^(\\+?55\\d{10,11}|\\d{10,11})$");
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    );
    private static final Pattern UPI_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,64}$");
    private static final Pattern IFSC_PATTERN = Pattern.compile("^[A-Z]{4}0[A-Z0-9]{6}$");
    private static final Pattern PH_MOBILE_PATTERN = Pattern.compile("^(09|\\+?639)\\d{9}$");
    private static final Pattern TRC20_PATTERN = Pattern.compile("^T[1-9A-HJ-NP-Za-km-z]{33}$");
    private static final Pattern ERC20_PATTERN = Pattern.compile("^0x[0-9a-fA-F]{40}$");

    private LocalPayValidator() {
    }

    /**
     * 按账户类型校验收款账户参数，非法时抛出 40001 (PARAM_ERROR)。
     */
    public static void validate(
            String accountType,
            String cardNo,
            String walletAccount,
            String ifscCode,
            String network,
            String pixKeyType,
            String taxId
    ) {
        String normType = accountType == null ? "" : accountType.trim().toUpperCase(Locale.ROOT);
        String effectiveCardNo = StringUtils.hasText(cardNo) ? cardNo.trim() : "";
        String effectiveWallet = StringUtils.hasText(walletAccount) ? walletAccount.trim() : effectiveCardNo;
        String normIfsc = StringUtils.hasText(ifscCode) ? ifscCode.trim().toUpperCase(Locale.ROOT) : "";
        String normNetwork = StringUtils.hasText(network) ? network.trim().toUpperCase(Locale.ROOT) : "";

        switch (normType) {
            case "BANK", "BANK_CARD" -> {
                if (!BANK_CARD_PATTERN.matcher(effectiveCardNo).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "银行卡号须为 10~24 位数字");
                }
            }
            case "PIX" -> validatePix(pixKeyType, taxId, effectiveWallet);
            case "UPI" -> {
                if (effectiveWallet.length() > 128 || !UPI_PATTERN.matcher(effectiveWallet).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "UPI VPA 格式不正确（总长度不超过 128，示例：name@upi）");
                }
                if (StringUtils.hasText(normIfsc) && !IFSC_PATTERN.matcher(normIfsc).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "IFSC 代码格式不正确（须为 11 位，如 SBIN0001234）");
                }
            }
            case "GCASH", "PAYMAYA" -> {
                if (!PH_MOBILE_PATTERN.matcher(effectiveWallet).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, normType + " 手机号格式不正确（示例：09171234567 或 +639171234567）");
                }
            }
            case "USDT", "USDT_TRC20" -> {
                if ("ERC20".equals(normNetwork)) {
                    if (!ERC20_PATTERN.matcher(effectiveWallet).matches()) {
                        throw new BizException(ErrorCode.PARAM_ERROR, "USDT ERC20 地址格式不正确（须以 0x 开头共 42 位）");
                    }
                } else {
                    if (!TRC20_PATTERN.matcher(effectiveWallet).matches()) {
                        throw new BizException(ErrorCode.PARAM_ERROR, "USDT TRC20 地址格式不正确（须以 T 开头共 34 位 Base58）");
                    }
                }
            }
            case "EWALLET" -> {
                if (effectiveWallet.length() < 4 || effectiveWallet.length() > 128) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "电子钱包账号长度须在 4~128 字符之间");
                }
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的收款账户类型：" + normType);
        }
    }

    private static void validatePix(String pixKeyType, String taxId, String walletAccount) {
        String keyType = pixKeyType == null ? "" : pixKeyType.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PIX_KEY_TYPES.contains(keyType)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "PIX 密钥类型仅支持 CPF / EMAIL / PHONE / RANDOM");
        }
        String normalizedTaxId = normalizeDigits(taxId);
        if (!isValidCpf(normalizedTaxId)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "巴西 CPF 税号校验失败，请检查 11 位数字");
        }
        if (!StringUtils.hasText(walletAccount)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "PIX 收款密钥不能为空");
        }
        switch (keyType) {
            case "CPF" -> {
                String normalizedKey = normalizeDigits(walletAccount);
                if (!isValidCpf(normalizedKey) || !normalizedKey.equals(normalizedTaxId)) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "PIX CPF 密钥须为合法 CPF 且与税号保持一致");
                }
            }
            case "EMAIL" -> {
                if (walletAccount.length() > 128 || !EMAIL_PATTERN.matcher(walletAccount).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "PIX 邮箱格式不正确（总长度不超过 128）");
                }
            }
            case "PHONE" -> {
                String compact = walletAccount.replaceAll("[\\s()-]", "");
                if (!BR_PHONE_PATTERN.matcher(compact).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "PIX 手机号格式不正确（示例：+5511987654321）");
                }
            }
            case "RANDOM" -> {
                if (!UUID_PATTERN.matcher(walletAccount).matches()) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "PIX 随机密钥须为标准 UUID 格式");
                }
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "PIX 密钥类型不支持：" + keyType);
        }
    }

    /**
     * 巴西 CPF 11 位 mod-11 校验，拒绝全同数字与非法长度。
     */
    public static boolean isValidCpf(String raw) {
        String digits = normalizeDigits(raw);
        if (digits.length() != 11) {
            return false;
        }
        // 拒绝 00000000000 ~ 99999999999 等全同数字
        if (digits.chars().distinct().count() == 1) {
            return false;
        }
        int sum1 = 0;
        for (int i = 0; i < 9; i++) {
            sum1 += (digits.charAt(i) - '0') * (10 - i);
        }
        int d1 = 11 - (sum1 % 11);
        if (d1 >= 10) {
            d1 = 0;
        }
        if (d1 != (digits.charAt(9) - '0')) {
            return false;
        }
        int sum2 = 0;
        for (int i = 0; i < 10; i++) {
            sum2 += (digits.charAt(i) - '0') * (11 - i);
        }
        int d2 = 11 - (sum2 % 11);
        if (d2 >= 10) {
            d2 = 0;
        }
        return d2 == (digits.charAt(10) - '0');
    }

    public static String normalizeDigits(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("\\D", "");
    }
}
