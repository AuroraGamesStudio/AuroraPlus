package com.aurora.studio.plus.web;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.webshopx.payment.api.PaymentCreateRequest;
import com.webshopx.payment.api.PaymentCreateResult;
import com.webshopx.payment.api.PaymentListener;
import com.webshopx.payment.api.PaymentMethod;
import com.webshopx.payment.api.PaymentNotify;
import com.webshopx.payment.api.PaymentNotifyResult;
import com.webshopx.payment.api.PaymentQueryRequest;
import com.webshopx.payment.api.PaymentQueryResult;
import com.webshopx.payment.api.WebShopXPaymentApi;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 通过 Bukkit ServicesManager 找到 WebShopX-Payments 注册的 WebShopXPaymentApi，
 * 用它来给网页充值创建支付单并接收支付通知。
 *
 * <p>本类只在检测到 WebShopX-Payments 插件时才由 WebServer 加载，
 * 没装时不会触碰 WebShopX 的类。</p>
 */
public final class WsxPaymentsBridge implements PaymentBridge, PaymentListener {

    private static final String CONSUMER_ID = "auroraplus-web";

    private final AuroraPlusPlugin plugin;
    private final WebShopXPaymentApi api;

    public WsxPaymentsBridge(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        RegisteredServiceProvider<WebShopXPaymentApi> registration =
                Bukkit.getServicesManager().getRegistration(WebShopXPaymentApi.class);
        if (registration == null || registration.getProvider() == null) {
            throw new IllegalStateException("WebShopX-Payments 还没有注册 WebShopXPaymentApi 服务");
        }
        this.api = registration.getProvider();
        this.api.registerListener(CONSUMER_ID, this);
    }

    @Override
    public String providerName() {
        String name = api.displayName();
        return name == null || name.isBlank() ? "WebShopX Payments" : name;
    }

    @Override
    public List<Map<String, String>> methods() {
        List<Map<String, String>> list = new ArrayList<>();
        try {
            for (PaymentMethod method : api.supportedMethods()) {
                Map<String, String> item = new LinkedHashMap<>();
                item.put("id", method.name());
                item.put("code", method.name().toLowerCase(Locale.ROOT));
                list.add(item);
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    @Override
    public CreateResult create(String orderId, UUID playerUuid, String playerName,
                               long amountMinor, String currency, String methodId) {
        CreateResult out = new CreateResult();
        try {
            PaymentCreateRequest request = new PaymentCreateRequest();
            request.setMerchantOrderId(orderId);
            request.setUserId(playerUuid == null ? playerName : playerUuid.toString());
            request.setPlayerUuid(playerUuid);

            String code = methodId == null ? "" : methodId.trim().toLowerCase(Locale.ROOT);
            PaymentMethod method = null;
            try {
                method = PaymentMethod.valueOf(code.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
            if (method != null) {
                request.setPreferredMethod(method);
            }
            request.setMethodCode(code);
            request.setSubject("AuroraPlus 充值");
            request.setDescription("玩家 " + playerName + " 的网页充值");
            request.setAmountMinor(amountMinor);
            request.setCurrency(currency);
            request.setExpiresAt(Instant.now().plusSeconds(900L));
            Map<String, String> metadata = new HashMap<>();
            metadata.put("player", playerName == null ? "" : playerName);
            metadata.put("source", "AuroraPlus-Web");
            request.setMetadata(metadata);

            PaymentCreateResult result = api.createPayment(request);
            if (result == null) {
                out.success = false;
                out.errorCode = "NO_RESULT";
                out.message = "支付服务没有返回结果";
                return out;
            }
            out.success = result.isSuccess();
            out.errorCode = result.getErrorCode();
            out.message = result.getMessage();
            out.payUrl = result.getPayUrl();
            out.qrCodeUrl = result.getQrCodeUrl();
            out.providerOrderId = result.getProviderOrderId();
            return out;
        } catch (Throwable throwable) {
            out.success = false;
            out.errorCode = "EXCEPTION";
            out.message = throwable.getClass().getSimpleName() + ": " + throwable.getMessage();
            return out;
        }
    }

    @Override
    public String queryStatus(String orderId) {
        try {
            PaymentQueryRequest request = new PaymentQueryRequest();
            request.setMerchantOrderId(orderId);
            PaymentQueryResult result = api.queryPayment(request);
            if (result != null && result.isSuccess() && result.getStatus() != null) {
                return result.getStatus().name();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @Override
    public void close() {
        try {
            api.unregisterListener(CONSUMER_ID);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public PaymentNotifyResult onPaymentNotify(PaymentNotify notify) {
        PaymentNotifyResult result = new PaymentNotifyResult();
        try {
            if (notify != null && plugin.webServer() != null) {
                String status = notify.getStatus() == null ? "UNKNOWN" : notify.getStatus().name();
                plugin.webServer().onPaymentNotify(notify.getMerchantOrderId(), status, notify.getMethodCode());
            }
            result.setSuccess(true);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("处理 WebShopX-Payments 支付通知失败：" + throwable.getMessage());
            result.setSuccess(false);
            result.setCode("ERROR");
            result.setMessage(String.valueOf(throwable.getMessage()));
        }
        return result;
    }
}