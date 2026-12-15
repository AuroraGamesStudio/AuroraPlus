package com.aurora.studio.plus.model;

import java.util.Locale;

/**
 * 市场支持的货币类型。
 */
public enum MoneyCurrency {

    VAULT("vault", "Vault 经济"),
    POINTS("points", "点券"),
    INTERNAL("internal", "内置货币");

    private final String id;
    private final String displayName;

    MoneyCurrency(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public static MoneyCurrency byId(String id) {
        if (id == null) {
            return INTERNAL;
        }
        String normalized = id.toLowerCase(Locale.ROOT);
        for (MoneyCurrency currency : values()) {
            if (currency.id.equals(normalized)) {
                return currency;
            }
        }
        return INTERNAL;
    }
}
