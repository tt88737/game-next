package com.gamenext.member.service;

/**
 * 兼容委托至公共 {@link com.gamenext.common.util.TotpUtils}。
 */
public final class TotpUtils {

    private TotpUtils() {
    }

    public static String generateSecret() {
        return com.gamenext.common.util.TotpUtils.generateSecret();
    }

    public static String buildOtpAuthUrl(String issuer, String account, String secret) {
        return com.gamenext.common.util.TotpUtils.buildOtpAuthUrl(issuer, account, secret);
    }

    public static boolean verifyCode(String base32Secret, String code) {
        return com.gamenext.common.util.TotpUtils.verifyCode(base32Secret, code);
    }

    public static String generateCurrentCode(String base32Secret) {
        return com.gamenext.common.util.TotpUtils.generateCurrentCode(base32Secret);
    }

    public static String generateCode(String base32Secret, long timeStep) {
        return com.gamenext.common.util.TotpUtils.generateCode(base32Secret, timeStep);
    }
}
