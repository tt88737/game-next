package com.gamenext.game.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.*;

/**
 * 统一彩票开奖结果生成、预设校验与赔率判赢引擎。
 */
public final class LotteryRulesEngine {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final char[] HEX_CHARS = "0123456789abcdef".toCharArray();

    private static final BigDecimal ODDS_2X = new BigDecimal("2.0000");
    private static final BigDecimal ODDS_1_5X = new BigDecimal("1.5000");
    private static final BigDecimal ODDS_4_5X = new BigDecimal("4.5000");
    private static final BigDecimal ODDS_9X = new BigDecimal("9.0000");
    private static final BigDecimal ODDS_DT_SIDE = new BigDecimal("1.9500");
    private static final BigDecimal ODDS_DT_TIE = new BigDecimal("8.0000");

    private static final Map<Integer, BigDecimal> K3_SUM_ODDS = Map.ofEntries(
            Map.entry(3, new BigDecimal("207.3600")),
            Map.entry(4, new BigDecimal("69.1200")),
            Map.entry(5, new BigDecimal("34.5600")),
            Map.entry(6, new BigDecimal("20.7400")),
            Map.entry(7, new BigDecimal("13.8300")),
            Map.entry(8, new BigDecimal("9.8800")),
            Map.entry(9, new BigDecimal("8.3000")),
            Map.entry(10, new BigDecimal("7.6800")),
            Map.entry(11, new BigDecimal("7.6800")),
            Map.entry(12, new BigDecimal("8.3000")),
            Map.entry(13, new BigDecimal("9.8800")),
            Map.entry(14, new BigDecimal("13.8300")),
            Map.entry(15, new BigDecimal("20.7400")),
            Map.entry(16, new BigDecimal("34.5600")),
            Map.entry(17, new BigDecimal("69.1200")),
            Map.entry(18, new BigDecimal("207.3600"))
    );

    private LotteryRulesEngine() {
    }

    public record DrawOutcome(String drawResult, String drawDetailJson) {
    }

    /**
     * 校验后台预设开奖号格式，并返回规范化后的存储字符串。
     */
    public static String normalizePresetResult(String gameKind, String presetResult) {
        if (!StringUtils.hasText(presetResult)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "预设开奖结果不能为空");
        }
        String trimmed = presetResult.trim();
        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO ->
                    String.valueOf(parseSingleDigit(trimmed, 0, 9));
            case LotteryRoomConfig.KIND_FIVE_D -> {
                int[] digits = parseDigits(trimmed, 5, 0, 9);
                yield joinDigits(digits);
            }
            case LotteryRoomConfig.KIND_K3 -> {
                int[] dice = parseDigits(trimmed, 3, 1, 6);
                yield joinDigits(dice);
            }
            case LotteryRoomConfig.KIND_DRAGON_TIGER -> {
                int[] dt = parseDragonTigerPoints(trimmed);
                yield formatDragonTigerResult(dt[0], dt[1]);
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "未知彩种: " + gameKind);
        };
    }

    /**
     * 生成开奖结果与扩展详情 JSON；若存在 presetResult 则优先按预设开奖。
     */
    public static DrawOutcome generateDrawOutcome(String gameKind, String presetResult, ObjectMapper objectMapper) {
        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO -> buildWinGoOutcome(presetResult, false, objectMapper);
            case LotteryRoomConfig.KIND_TRX_WINGO -> buildWinGoOutcome(presetResult, true, objectMapper);
            case LotteryRoomConfig.KIND_FIVE_D -> buildFiveDOutcome(presetResult, objectMapper);
            case LotteryRoomConfig.KIND_K3 -> buildK3Outcome(presetResult, objectMapper);
            case LotteryRoomConfig.KIND_DRAGON_TIGER -> buildDragonTigerOutcome(presetResult, objectMapper);
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "未知彩种: " + gameKind);
        };
    }

    /**
     * 下注前校验玩法与投注内容合法性。
     */
    public static void validateBet(String gameKind, String playCode, String betContent) {
        String play = playCode == null ? "" : playCode.trim().toUpperCase();
        String content = betContent == null ? "" : betContent.trim().toUpperCase();
        if (!StringUtils.hasText(play) || !StringUtils.hasText(content)) {
            throw new BizException(ErrorCode.PARAM_ERROR, "玩法与投注内容不能为空");
        }
        switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO -> {
                switch (play) {
                    case "COLOR" -> {
                        if (!Set.of("RED", "GREEN", "VIOLET").contains(content)) {
                            throw new BizException(ErrorCode.PARAM_ERROR, "颜色玩法仅支持 RED/GREEN/VIOLET");
                        }
                    }
                    case "BIG_SMALL" -> {
                        if (!Set.of("BIG", "SMALL").contains(content)) {
                            throw new BizException(ErrorCode.PARAM_ERROR, "大小玩法仅支持 BIG/SMALL");
                        }
                    }
                    case "NUMBER" -> parseSingleDigit(content, 0, 9);
                    default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的 WinGo 玩法: " + playCode);
                }
            }
            case LotteryRoomConfig.KIND_FIVE_D -> {
                if (Set.of("POS_A", "POS_B", "POS_C", "POS_D", "POS_E", "A", "B", "C", "D", "E").contains(play)) {
                    if (!Set.of("BIG", "SMALL", "ODD", "EVEN").contains(content)) {
                        parseSingleDigit(content, 0, 9);
                    }
                } else if ("SUM".equals(play)) {
                    if (!Set.of("BIG", "SMALL", "ODD", "EVEN").contains(content)) {
                        throw new BizException(ErrorCode.PARAM_ERROR, "5D 总和玩法仅支持 BIG/SMALL/ODD/EVEN");
                    }
                } else {
                    throw new BizException(ErrorCode.PARAM_ERROR, "不支持的 5D 玩法: " + playCode);
                }
            }
            case LotteryRoomConfig.KIND_K3 -> {
                switch (play) {
                    case "SUM" -> {
                        if (!Set.of("BIG", "SMALL", "ODD", "EVEN").contains(content)) {
                            int sum = parseSingleDigit(content, 3, 18);
                            if (!K3_SUM_ODDS.containsKey(sum)) {
                                throw new BizException(ErrorCode.PARAM_ERROR, "K3 和值范围 3~18");
                            }
                        }
                    }
                    case "TWO_DIFF" -> {
                        int[] nums = parseDigits(content, 2, 1, 6);
                        if (nums[0] == nums[1]) {
                            throw new BizException(ErrorCode.PARAM_ERROR, "二不同号必须选择两个不同数字");
                        }
                    }
                    case "TWO_SAME" -> {
                        String[] parts = splitTokens(content);
                        if (parts.length == 1) {
                            parseSingleDigit(parts[0], 1, 6);
                        } else if (parts.length == 2) {
                            int a = parseSingleDigit(parts[0], 1, 6);
                            int b = parseSingleDigit(parts[1], 1, 6);
                            if (a != b) {
                                throw new BizException(ErrorCode.PARAM_ERROR, "二同号复选格式如 1,1");
                            }
                        } else if (parts.length == 3) {
                            int[] nums = parseDigits(content, 3, 1, 6);
                            Arrays.sort(nums);
                            boolean valid = (nums[0] == nums[1] && nums[1] != nums[2])
                                    || (nums[1] == nums[2] && nums[0] != nums[1]);
                            if (!valid) {
                                throw new BizException(ErrorCode.PARAM_ERROR, "二同号单选需为两同加一异，如 1,1,2");
                            }
                        } else {
                            throw new BizException(ErrorCode.PARAM_ERROR, "无效的二同号投注内容");
                        }
                    }
                    case "THREE_SAME" -> {
                        if (!"ANY".equals(content)) {
                            String[] parts = splitTokens(content);
                            if (parts.length == 1 && content.length() == 1) {
                                parseSingleDigit(content, 1, 6);
                            } else {
                                int[] nums = parseDigits(content, 3, 1, 6);
                                if (!(nums[0] == nums[1] && nums[1] == nums[2])) {
                                    throw new BizException(ErrorCode.PARAM_ERROR, "三同号单选三个数字必须相同");
                                }
                            }
                        }
                    }
                    case "THREE_DIFF" -> {
                        int[] nums = parseDigits(content, 3, 1, 6);
                        if (nums[0] == nums[1] || nums[1] == nums[2] || nums[0] == nums[2]) {
                            throw new BizException(ErrorCode.PARAM_ERROR, "三不同号三个数字必须互不相同");
                        }
                    }
                    case "THREE_CONSEC" -> {
                        if (!"ANY".equals(content)) {
                            throw new BizException(ErrorCode.PARAM_ERROR, "三连号通选内容需为 ANY");
                        }
                    }
                    default -> throw new BizException(ErrorCode.PARAM_ERROR, "不支持的 K3 玩法: " + playCode);
                }
            }
            case LotteryRoomConfig.KIND_DRAGON_TIGER -> {
                if (!"SIDE".equals(play)) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "不支持的龙虎斗玩法: " + playCode);
                }
                if (!Set.of("DRAGON", "TIGER", "TIE").contains(content)) {
                    throw new BizException(ErrorCode.PARAM_ERROR, "龙虎斗仅支持 DRAGON/TIGER/TIE");
                }
            }
            default -> throw new BizException(ErrorCode.PARAM_ERROR, "未知彩种: " + gameKind);
        }
    }

    /**
     * 计算命中赔率（未中奖返回 BigDecimal.ZERO）。
     */
    public static BigDecimal evaluateOdds(String gameKind, String playCode, String betContent, String drawResult) {
        String play = playCode.trim().toUpperCase();
        String content = betContent.trim().toUpperCase();

        return switch (gameKind) {
            case LotteryRoomConfig.KIND_WINGO, LotteryRoomConfig.KIND_TRX_WINGO ->
                    evaluateWinGoOdds(play, content, Integer.parseInt(drawResult));
            case LotteryRoomConfig.KIND_FIVE_D ->
                    evaluateFiveDOdds(play, content, parseDigits(drawResult, 5, 0, 9));
            case LotteryRoomConfig.KIND_K3 ->
                    evaluateK3Odds(play, content, parseDigits(drawResult, 3, 1, 6));
            case LotteryRoomConfig.KIND_DRAGON_TIGER ->
                    evaluateDragonTigerOdds(play, content, parseDragonTigerPoints(drawResult));
            default -> BigDecimal.ZERO;
        };
    }

    private static BigDecimal evaluateWinGoOdds(String play, String content, int number) {
        return switch (play) {
            case "COLOR" -> switch (content) {
                case "GREEN" -> {
                    if (number == 5) yield ODDS_1_5X;
                    if (number == 1 || number == 3 || number == 7 || number == 9) yield ODDS_2X;
                    yield BigDecimal.ZERO;
                }
                case "RED" -> {
                    if (number == 0) yield ODDS_1_5X;
                    if (number == 2 || number == 4 || number == 6 || number == 8) yield ODDS_2X;
                    yield BigDecimal.ZERO;
                }
                case "VIOLET" -> (number == 0 || number == 5) ? ODDS_4_5X : BigDecimal.ZERO;
                default -> BigDecimal.ZERO;
            };
            case "BIG_SMALL" -> {
                if ("BIG".equals(content) && number >= 5) yield ODDS_2X;
                if ("SMALL".equals(content) && number <= 4) yield ODDS_2X;
                yield BigDecimal.ZERO;
            }
            case "NUMBER" -> Integer.parseInt(content) == number ? ODDS_9X : BigDecimal.ZERO;
            default -> BigDecimal.ZERO;
        };
    }

    private static BigDecimal evaluateFiveDOdds(String play, String content, int[] digits) {
        if ("SUM".equals(play)) {
            int sum = 0;
            for (int d : digits) {
                sum += d;
            }
            return switch (content) {
                case "BIG" -> sum >= 23 ? ODDS_2X : BigDecimal.ZERO;
                case "SMALL" -> sum <= 22 ? ODDS_2X : BigDecimal.ZERO;
                case "ODD" -> sum % 2 == 1 ? ODDS_2X : BigDecimal.ZERO;
                case "EVEN" -> sum % 2 == 0 ? ODDS_2X : BigDecimal.ZERO;
                default -> BigDecimal.ZERO;
            };
        }
        int posIndex = switch (play) {
            case "POS_A", "A" -> 0;
            case "POS_B", "B" -> 1;
            case "POS_C", "C" -> 2;
            case "POS_D", "D" -> 3;
            case "POS_E", "E" -> 4;
            default -> -1;
        };
        if (posIndex < 0) {
            return BigDecimal.ZERO;
        }
        int d = digits[posIndex];
        return switch (content) {
            case "BIG" -> d >= 5 ? ODDS_2X : BigDecimal.ZERO;
            case "SMALL" -> d <= 4 ? ODDS_2X : BigDecimal.ZERO;
            case "ODD" -> d % 2 == 1 ? ODDS_2X : BigDecimal.ZERO;
            case "EVEN" -> d % 2 == 0 ? ODDS_2X : BigDecimal.ZERO;
            default -> Integer.parseInt(content) == d ? ODDS_9X : BigDecimal.ZERO;
        };
    }

    private static BigDecimal evaluateK3Odds(String play, String content, int[] dice) {
        int[] sortedDice = Arrays.copyOf(dice, dice.length);
        Arrays.sort(sortedDice);
        int sum = dice[0] + dice[1] + dice[2];

        return switch (play) {
            case "SUM" -> switch (content) {
                case "BIG" -> sum >= 11 ? ODDS_2X : BigDecimal.ZERO;
                case "SMALL" -> sum <= 10 ? ODDS_2X : BigDecimal.ZERO;
                case "ODD" -> sum % 2 == 1 ? ODDS_2X : BigDecimal.ZERO;
                case "EVEN" -> sum % 2 == 0 ? ODDS_2X : BigDecimal.ZERO;
                default -> Integer.parseInt(content) == sum
                        ? K3_SUM_ODDS.getOrDefault(sum, BigDecimal.ZERO)
                        : BigDecimal.ZERO;
            };
            case "TWO_DIFF" -> {
                int[] pick = parseDigits(content, 2, 1, 6);
                boolean has0 = contains(dice, pick[0]);
                boolean has1 = contains(dice, pick[1]);
                yield (has0 && has1) ? new BigDecimal("6.9100") : BigDecimal.ZERO;
            }
            case "TWO_SAME" -> {
                String[] parts = splitTokens(content);
                if (parts.length <= 2) {
                    int target = Integer.parseInt(parts[0]);
                    int count = countValue(dice, target);
                    yield count >= 2 ? new BigDecimal("13.8300") : BigDecimal.ZERO;
                } else {
                    int[] pick = parseDigits(content, 3, 1, 6);
                    Arrays.sort(pick);
                    yield Arrays.equals(pick, sortedDice) ? new BigDecimal("69.1200") : BigDecimal.ZERO;
                }
            }
            case "THREE_SAME" -> {
                boolean allSame = dice[0] == dice[1] && dice[1] == dice[2];
                if ("ANY".equals(content)) {
                    yield allSame ? new BigDecimal("34.5600") : BigDecimal.ZERO;
                }
                int target = content.length() == 1 ? Integer.parseInt(content) : parseDigits(content, 3, 1, 6)[0];
                yield (allSame && dice[0] == target) ? new BigDecimal("207.3600") : BigDecimal.ZERO;
            }
            case "THREE_DIFF" -> {
                int[] pick = parseDigits(content, 3, 1, 6);
                Arrays.sort(pick);
                yield Arrays.equals(pick, sortedDice) ? new BigDecimal("34.5600") : BigDecimal.ZERO;
            }
            case "THREE_CONSEC" -> {
                boolean consec = sortedDice[0] + 1 == sortedDice[1] && sortedDice[1] + 1 == sortedDice[2];
                yield consec ? new BigDecimal("8.6400") : BigDecimal.ZERO;
            }
            default -> BigDecimal.ZERO;
        };
    }

    private static DrawOutcome buildWinGoOutcome(String presetResult, boolean withBlockHash, ObjectMapper objectMapper) {
        int num = StringUtils.hasText(presetResult)
                ? parseSingleDigit(presetResult.trim(), 0, 9)
                : RANDOM.nextInt(10);
        String color;
        if (num == 0) {
            color = "RED,VIOLET";
        } else if (num == 5) {
            color = "GREEN,VIOLET";
        } else if (num % 2 == 1) {
            color = "GREEN";
        } else {
            color = "RED";
        }
        String bigSmall = num >= 5 ? "BIG" : "SMALL";

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("number", num);
        detail.put("color", color);
        detail.put("bigSmall", bigSmall);
        if (withBlockHash) {
            detail.put("blockHash", generateBlockHashEndingWith(num));
        }
        return new DrawOutcome(String.valueOf(num), toJson(objectMapper, detail));
    }

    private static DrawOutcome buildFiveDOutcome(String presetResult, ObjectMapper objectMapper) {
        int[] digits;
        if (StringUtils.hasText(presetResult)) {
            digits = parseDigits(presetResult.trim(), 5, 0, 9);
        } else {
            digits = new int[5];
            for (int i = 0; i < 5; i++) {
                digits[i] = RANDOM.nextInt(10);
            }
        }
        int sum = 0;
        for (int d : digits) {
            sum += d;
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("digits", digits);
        detail.put("sum", sum);
        detail.put("sumBigSmall", sum >= 23 ? "BIG" : "SMALL");
        detail.put("sumOddEven", sum % 2 == 1 ? "ODD" : "EVEN");
        return new DrawOutcome(joinDigits(digits), toJson(objectMapper, detail));
    }

    private static DrawOutcome buildK3Outcome(String presetResult, ObjectMapper objectMapper) {
        int[] dice;
        if (StringUtils.hasText(presetResult)) {
            dice = parseDigits(presetResult.trim(), 3, 1, 6);
        } else {
            dice = new int[3];
            for (int i = 0; i < 3; i++) {
                dice[i] = RANDOM.nextInt(6) + 1;
            }
        }
        int sum = dice[0] + dice[1] + dice[2];
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("dice", dice);
        detail.put("sum", sum);
        detail.put("sumBigSmall", sum >= 11 ? "BIG" : "SMALL");
        detail.put("sumOddEven", sum % 2 == 1 ? "ODD" : "EVEN");
        return new DrawOutcome(joinDigits(dice), toJson(objectMapper, detail));
    }

    private static BigDecimal evaluateDragonTigerOdds(String play, String content, int[] dt) {
        if (!"SIDE".equals(play)) {
            return BigDecimal.ZERO;
        }
        String winner = resolveDragonTigerWinner(dt[0], dt[1]);
        if (!winner.equals(content)) {
            return BigDecimal.ZERO;
        }
        return "TIE".equals(winner) ? ODDS_DT_TIE : ODDS_DT_SIDE;
    }

    private static DrawOutcome buildDragonTigerOutcome(String presetResult, ObjectMapper objectMapper) {
        int dragon;
        int tiger;
        if (StringUtils.hasText(presetResult)) {
            int[] dt = parseDragonTigerPoints(presetResult.trim());
            dragon = dt[0];
            tiger = dt[1];
        } else {
            dragon = RANDOM.nextInt(13) + 1;
            tiger = RANDOM.nextInt(13) + 1;
        }
        String winner = resolveDragonTigerWinner(dragon, tiger);
        String sizeLabel = switch (winner) {
            case "DRAGON" -> "龙";
            case "TIGER" -> "虎";
            default -> "和";
        };
        String resultNum = formatDragonTigerResult(dragon, tiger);
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("dragon", dragon);
        detail.put("tiger", tiger);
        detail.put("winner", winner);
        detail.put("result_num", resultNum);
        detail.put("result_color", winner);
        detail.put("result_size", sizeLabel);
        return new DrawOutcome(resultNum, toJson(objectMapper, detail));
    }

    public static String resolveDragonTigerWinner(int dragon, int tiger) {
        if (dragon > tiger) {
            return "DRAGON";
        }
        if (dragon < tiger) {
            return "TIGER";
        }
        return "TIE";
    }

    public static String formatDragonTigerResult(int dragon, int tiger) {
        return "龙" + dragon + ":虎" + tiger;
    }

    public static int[] parseDragonTigerPoints(String raw) {
        String trimmed = raw.trim();
        String upper = trimmed.toUpperCase();
        if ("DRAGON".equals(upper)) {
            return new int[]{10, 5};
        }
        if ("TIGER".equals(upper)) {
            return new int[]{5, 10};
        }
        if ("TIE".equals(upper)) {
            return new int[]{7, 7};
        }
        String normalized = trimmed.replace("龙", "").replace("虎", "").replace("：", ":");
        String[] parts = normalized.contains(",") ? normalized.split(",") : normalized.split(":");
        if (parts.length != 2) {
            throw new BizException(ErrorCode.PARAM_ERROR, "龙虎斗开奖格式需为 龙9:虎5 或 9,5");
        }
        int dragon = parseSingleDigit(parts[0], 1, 13);
        int tiger = parseSingleDigit(parts[1], 1, 13);
        return new int[]{dragon, tiger};
    }

    private static String generateBlockHashEndingWith(int digit) {
        StringBuilder sb = new StringBuilder(64);
        for (int i = 0; i < 63; i++) {
            sb.append(HEX_CHARS[RANDOM.nextInt(HEX_CHARS.length)]);
        }
        sb.append(digit);
        return sb.toString();
    }

    private static int parseSingleDigit(String raw, int min, int max) {
        try {
            int val = Integer.parseInt(raw.trim());
            if (val < min || val > max) {
                throw new BizException(ErrorCode.PARAM_ERROR, "数字范围必须在 " + min + "~" + max + " 之间");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new BizException(ErrorCode.PARAM_ERROR, "无效的数字格式: " + raw);
        }
    }

    private static int[] parseDigits(String raw, int expectedCount, int min, int max) {
        String trimmed = raw.trim();
        String[] tokens;
        if (trimmed.contains(",")) {
            tokens = trimmed.split(",");
        } else if (trimmed.length() == expectedCount) {
            tokens = new String[expectedCount];
            for (int i = 0; i < expectedCount; i++) {
                tokens[i] = String.valueOf(trimmed.charAt(i));
            }
        } else {
            throw new BizException(ErrorCode.PARAM_ERROR, "号码格式错误，需包含 " + expectedCount + " 个数字");
        }
        if (tokens.length != expectedCount) {
            throw new BizException(ErrorCode.PARAM_ERROR, "号码数量错误，期望 " + expectedCount + " 个数字");
        }
        int[] result = new int[expectedCount];
        for (int i = 0; i < expectedCount; i++) {
            result[i] = parseSingleDigit(tokens[i], min, max);
        }
        return result;
    }

    private static String[] splitTokens(String raw) {
        String trimmed = raw.trim();
        if (trimmed.contains(",")) {
            return trimmed.split(",");
        }
        if (trimmed.length() > 1 && trimmed.chars().allMatch(Character::isDigit)) {
            String[] res = new String[trimmed.length()];
            for (int i = 0; i < trimmed.length(); i++) {
                res[i] = String.valueOf(trimmed.charAt(i));
            }
            return res;
        }
        return new String[]{trimmed};
    }

    private static String joinDigits(int[] digits) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < digits.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(digits[i]);
        }
        return sb.toString();
    }

    private static boolean contains(int[] arr, int target) {
        for (int v : arr) {
            if (v == target) return true;
        }
        return false;
    }

    private static int countValue(int[] arr, int target) {
        int c = 0;
        for (int v : arr) {
            if (v == target) c++;
        }
        return c;
    }

    private static String toJson(ObjectMapper objectMapper, Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
