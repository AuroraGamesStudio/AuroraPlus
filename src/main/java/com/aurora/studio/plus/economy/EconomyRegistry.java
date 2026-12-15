package com.aurora.studio.plus.economy;

import com.aurora.studio.plus.model.MoneyCurrency;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 货币注册表：按类型保存经济实现、符号与默认货币。
 */
public final class EconomyRegistry {

    private static final DecimalFormat FALLBACK = new DecimalFormat("#,##0.##");

    private final Map<MoneyCurrency, EconomyProvider> providers = new EnumMap<>(MoneyCurrency.class);
    private final Map<MoneyCurrency, String> symbols = new EnumMap<>(MoneyCurrency.class);
    private MoneyCurrency defaultCurrency = MoneyCurrency.INTERNAL;

    public void register(MoneyCurrency currency, EconomyProvider provider) {
        if (provider != null) {
            providers.put(currency, provider);
        }
    }

    public void symbol(MoneyCurrency currency, String symbol) {
        if (symbol != null && !symbol.isEmpty()) {
            symbols.put(currency, symbol);
        }
    }

    public void defaultCurrency(MoneyCurrency currency) {
        this.defaultCurrency = providers.containsKey(currency) ? currency : firstAvailable();
    }

    public MoneyCurrency defaultCurrency() {
        if (providers.containsKey(defaultCurrency)) {
            return defaultCurrency;
        }
        return firstAvailable();
    }

    private MoneyCurrency firstAvailable() {
        for (MoneyCurrency currency : MoneyCurrency.values()) {
            if (providers.containsKey(currency)) {
                return currency;
            }
        }
        return MoneyCurrency.INTERNAL;
    }

    public boolean available(MoneyCurrency currency) {
        return providers.containsKey(currency);
    }

    public List<MoneyCurrency> enabled() {
        List<MoneyCurrency> list = new ArrayList<>();
        for (MoneyCurrency currency : MoneyCurrency.values()) {
            if (providers.containsKey(currency)) {
                list.add(currency);
            }
        }
        return list;
    }

    /** 取指定货币的实现，找不到时退回默认货币，保证不会出现空指针。 */
    public EconomyProvider get(MoneyCurrency currency) {
        EconomyProvider provider = providers.get(currency);
        if (provider != null) {
            return provider;
        }
        provider = providers.get(defaultCurrency());
        if (provider != null) {
            return provider;
        }
        return providers.values().iterator().next();
    }

    public EconomyProvider get(String currencyId) {
        return get(MoneyCurrency.byId(currencyId));
    }

    public String symbol(MoneyCurrency currency) {
        return symbols.getOrDefault(currency, "⛃");
    }

    public String format(MoneyCurrency currency, double amount) {
        String symbol = symbol(currency);
        return symbol + FALLBACK.format(amount);
    }

    /** 解析 "100p"、"100$"、"100点券" 这类带符号的价格。 */
    public MoneyCurrency parseToken(String token) {
        if (token == null) {
            return defaultCurrency();
        }
        String lower = token.toLowerCase(Locale.ROOT).trim();
        for (MoneyCurrency currency : MoneyCurrency.values()) {
            String symbol = symbol(currency).toLowerCase(Locale.ROOT);
            boolean matched = (!symbol.isEmpty() && lower.equals(symbol)) || lower.equals(currency.id());
            if (matched && providers.containsKey(currency)) {
                return currency;
            }
        }
        return defaultCurrency();
    }
}
