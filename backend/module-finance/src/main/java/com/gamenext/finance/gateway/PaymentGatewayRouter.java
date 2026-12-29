package com.gamenext.finance.gateway;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import com.gamenext.finance.entity.FinancePayChannel;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class PaymentGatewayRouter {

    private final Map<String, PaymentGatewayAdapter> adapters;

    public PaymentGatewayRouter(List<PaymentGatewayAdapter> adapterList) {
        this.adapters = adapterList.stream()
                .collect(Collectors.toMap(
                        a -> a.getGatewayCode().toUpperCase(Locale.ROOT),
                        Function.identity(),
                        (a, b) -> a
                ));
    }

    public boolean isOnlineGateway(FinancePayChannel channel) {
        if (channel == null || !StringUtils.hasText(channel.getGatewayCode())) {
            return false;
        }
        String code = channel.getGatewayCode().trim().toUpperCase(Locale.ROOT);
        return !"OFFLINE".equals(code) && !"NONE".equals(code);
    }

    public PaymentGatewayAdapter getRequiredAdapter(String gatewayCode) {
        if (!StringUtils.hasText(gatewayCode)) {
            throw new BizException(ErrorCode.BIZ_ERROR, "未配置支付网关适配器");
        }
        PaymentGatewayAdapter adapter = adapters.get(gatewayCode.trim().toUpperCase(Locale.ROOT));
        if (adapter == null) {
            throw new BizException(ErrorCode.BIZ_ERROR, "不支持的支付网关适配器: " + gatewayCode);
        }
        return adapter;
    }
}
