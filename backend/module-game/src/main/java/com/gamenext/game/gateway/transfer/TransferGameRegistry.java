package com.gamenext.game.gateway.transfer;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Transfer 游戏厂商适配器注册表：自动收集所有 TransferGameAdapter Bean 并按大写 providerCode 索引。
 */
@Component
public class TransferGameRegistry {

    private final Map<String, TransferGameAdapter> adapterMap;

    public TransferGameRegistry(List<TransferGameAdapter> adapters) {
        Map<String, TransferGameAdapter> map = new LinkedHashMap<>();
        if (adapters != null) {
            for (TransferGameAdapter adapter : adapters) {
                if (adapter == null || !StringUtils.hasText(adapter.providerCode())) {
                    continue;
                }
                String code = adapter.providerCode().trim().toUpperCase(Locale.ROOT);
                map.put(code, adapter);
            }
        }
        this.adapterMap = Collections.unmodifiableMap(map);
    }

    public TransferGameAdapter getAdapter(String providerCode) {
        return findAdapter(providerCode)
                .orElseThrow(() -> new BizException(ErrorCode.BIZ_ERROR, "暂不支持该厂商 Transfer 适配器: " + providerCode));
    }

    public Optional<TransferGameAdapter> findAdapter(String providerCode) {
        if (!StringUtils.hasText(providerCode)) {
            return Optional.empty();
        }
        return Optional.ofNullable(adapterMap.get(providerCode.trim().toUpperCase(Locale.ROOT)));
    }

    public Set<String> allCodes() {
        return adapterMap.keySet();
    }

    public int size() {
        return adapterMap.size();
    }
}
