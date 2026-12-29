package com.gamenext.finance.gateway;

import com.gamenext.finance.entity.FinancePayChannel;
import com.gamenext.finance.gateway.model.GatewayPayNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayRequest;
import com.gamenext.finance.gateway.model.GatewayPayResult;
import com.gamenext.finance.gateway.model.GatewayPayoutNotifyResult;
import com.gamenext.finance.gateway.model.GatewayPayoutRequest;
import com.gamenext.finance.gateway.model.GatewayPayoutResult;

import java.util.Map;

/**
 * 支付与代付网关 SPI 接口。
 */
public interface PaymentGatewayAdapter {

    /**
     * 网关适配器唯一标识（与 finance_pay_channel.gateway_code 对应）。
     */
    String getGatewayCode();

    /**
     * 创建三方充值订单（返回收银台链接/二维码/表单参数）。
     */
    GatewayPayResult createPayOrder(FinancePayChannel channel, GatewayPayRequest request);

    /**
     * 验签并解析三方充值异步回调。
     */
    GatewayPayNotifyResult verifyAndParsePayNotify(FinancePayChannel channel,
                                                     Map<String, String> headers,
                                                     String rawBody);

    /**
     * 提交三方代付请求。
     */
    GatewayPayoutResult submitPayout(FinancePayChannel channel, GatewayPayoutRequest request);

    /**
     * 验签并解析三方代付异步回调。
     */
    GatewayPayoutNotifyResult verifyAndParsePayoutNotify(FinancePayChannel channel,
                                                           Map<String, String> headers,
                                                           String rawBody);
}
