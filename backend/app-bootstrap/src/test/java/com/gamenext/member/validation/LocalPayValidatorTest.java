package com.gamenext.member.validation;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LocalPayValidatorTest {

    @Test
    void validatesBrazilianCpfAlgorithm() {
        assertTrue(LocalPayValidator.isValidCpf("52998224725"));
        assertTrue(LocalPayValidator.isValidCpf("529.982.247-25"));
        assertFalse(LocalPayValidator.isValidCpf("11111111111"));
        assertFalse(LocalPayValidator.isValidCpf("00000000000"));
        assertFalse(LocalPayValidator.isValidCpf("52998224724"));
        assertFalse(LocalPayValidator.isValidCpf("529982247"));
    }

    @Test
    void validatesPixKeyTypes() {
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "PIX", "52998224725", "52998224725", "", "", "CPF", "529.982.247-25"));
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "PIX", "user@example.com", "user@example.com", "", "", "EMAIL", "52998224725"));
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "PIX", "+5511987654321", "+5511987654321", "", "", "PHONE", "52998224725"));
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "PIX", "550e8400-e29b-41d4-a716-446655440000",
                "550e8400-e29b-41d4-a716-446655440000", "", "", "RANDOM", "52998224725"));

        // CPF 校验位错误
        BizException badTax = assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "PIX", "user@example.com", "user@example.com", "", "", "EMAIL", "52998224724"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), badTax.getCode());

        // CPF key 与 taxId 不一致
        BizException mismatch = assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "PIX", "12345678909", "12345678909", "", "", "CPF", "52998224725"));
        assertEquals(ErrorCode.PARAM_ERROR.getCode(), mismatch.getCode());
    }

    @Test
    void validatesUpiGcashPayMayaAndUsdt() {
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "UPI", "alice.bob@okaxis", "alice.bob@okaxis", "SBIN0001234", "", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "UPI", "bad-vpa", "bad-vpa", "", "", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "UPI", "alice@okaxis", "alice@okaxis", "BADIFSC", "", "", ""));
        // UPI 64 + '@' + 64 = 129 字符，必须被拒绝以防 VARCHAR(128) 溢出
        String overLenUpi = "a".repeat(64) + "@" + "b".repeat(64);
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "UPI", overLenUpi, overLenUpi, "", "", "", ""));
        // EMAIL 总长度 > 128 必须被拒绝
        String overLenEmail = "u".repeat(120) + "@example.com";
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "PIX", overLenEmail, overLenEmail, "", "", "EMAIL", "52998224725"));

        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "GCASH", "09171234567", "09171234567", "", "", "", ""));
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "PAYMAYA", "+639171234567", "+639171234567", "", "", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "GCASH", "08171234567", "08171234567", "", "", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "PAYMAYA", "12345", "12345", "", "", "", ""));

        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "USDT_TRC20", "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb",
                "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb", "", "TRC20", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "USDT", "TShortBadAddress", "TShortBadAddress", "", "TRC20", "", ""));
        assertDoesNotThrow(() -> LocalPayValidator.validate(
                "USDT", "0x52908400098527886E0F7030069857D2E4169EE7",
                "0x52908400098527886E0F7030069857D2E4169EE7", "", "ERC20", "", ""));
        assertThrows(BizException.class, () -> LocalPayValidator.validate(
                "USDT", "0xinvalid", "0xinvalid", "", "ERC20", "", ""));
    }
}
