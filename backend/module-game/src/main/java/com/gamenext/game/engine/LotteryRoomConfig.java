package com.gamenext.game.engine;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import lombok.Getter;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一彩票房间与周期配置（WINGO / TRX_WINGO / FIVE_D / K3 / DRAGON_TIGER）。
 */
@Getter
public class LotteryRoomConfig {

    public static final String KIND_WINGO = "WINGO";
    public static final String KIND_TRX_WINGO = "TRX_WINGO";
    public static final String KIND_FIVE_D = "FIVE_D";
    public static final String KIND_K3 = "K3";
    public static final String KIND_DRAGON_TIGER = "DRAGON_TIGER";

    private static final Map<String, LotteryRoomConfig> ROOMS;

    static {
        Map<String, LotteryRoomConfig> map = new LinkedHashMap<>();
        // WinGo: 30s / 1m / 3m / 5m / 10m
        register(map, KIND_WINGO, "100", 30);
        register(map, KIND_WINGO, "101", 60);
        register(map, KIND_WINGO, "102", 180);
        register(map, KIND_WINGO, "103", 300);
        register(map, KIND_WINGO, "104", 600);
        // TrxWinGo: 1m / 3m / 5m / 10m
        register(map, KIND_TRX_WINGO, "401", 60);
        register(map, KIND_TRX_WINGO, "402", 180);
        register(map, KIND_TRX_WINGO, "403", 300);
        register(map, KIND_TRX_WINGO, "404", 600);
        // 5D: 1m / 3m / 5m / 10m
        register(map, KIND_FIVE_D, "301", 60);
        register(map, KIND_FIVE_D, "302", 180);
        register(map, KIND_FIVE_D, "303", 300);
        register(map, KIND_FIVE_D, "304", 600);
        // K3: 1m / 3m / 5m / 10m
        register(map, KIND_K3, "201", 60);
        register(map, KIND_K3, "202", 180);
        register(map, KIND_K3, "203", 300);
        register(map, KIND_K3, "204", 600);
        // 龙虎斗: 1m / 3m / 5m / 10m
        register(map, KIND_DRAGON_TIGER, "501", 60);
        register(map, KIND_DRAGON_TIGER, "502", 180);
        register(map, KIND_DRAGON_TIGER, "503", 300);
        register(map, KIND_DRAGON_TIGER, "504", 600);
        ROOMS = Collections.unmodifiableMap(map);
    }

    private static void register(Map<String, LotteryRoomConfig> map, String gameKind, String roomCode, int intervalSeconds) {
        map.put(roomCode, new LotteryRoomConfig(gameKind, roomCode, intervalSeconds));
    }

    private final String gameKind;
    private final String roomCode;
    private final int intervalSeconds;

    private LotteryRoomConfig(String gameKind, String roomCode, int intervalSeconds) {
        this.gameKind = gameKind;
        this.roomCode = roomCode;
        this.intervalSeconds = intervalSeconds;
    }

    public static LotteryRoomConfig getRequiredRoom(String roomCode) {
        LotteryRoomConfig config = ROOMS.get(roomCode);
        if (config == null) {
            throw new BizException(ErrorCode.PARAM_ERROR, "不支持的彩票房间编码: " + roomCode);
        }
        return config;
    }

    public static Collection<LotteryRoomConfig> getAllRooms() {
        return ROOMS.values();
    }
}
