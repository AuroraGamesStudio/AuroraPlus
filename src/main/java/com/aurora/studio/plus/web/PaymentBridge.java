package com.aurora.studio.plus.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 网页充值用的支付桥接接口。
 * 默认由 WebShopX-Payments 插件提供实现（见 {@link WsxPaymentsBridge}）；
 * 没装该插件时桥接对象为 null，网页端会提示未启用。
 */
public interface PaymentBridge {

    /** 支付提供者显示名。 */
    String providerName();

    /** 可用的支付方式：每项包含 id（PaymentMethod 枚举名）与 code（小写代号）。 */
    List<Map<String, String>> methods();

    /** 创建一笔支付；amountMinor 单位为分。 */
    CreateResult create(String orderId, UUID playerUuid, String playerName,
                        long amountMinor, String currency, String methodId);

    /** 主动查询支付状态，返回 PaymentStatus 枚举名；失败返回 null。 */
    String queryStatus(String orderId);

    /** 卸载时注销监听。 */
    void close();

    final class CreateResult {
        public boolean success;
        public String errorCode;
        public String message;
        public String payUrl;
        public String qrCodeUrl;
        public String providerOrderId;
    }
}