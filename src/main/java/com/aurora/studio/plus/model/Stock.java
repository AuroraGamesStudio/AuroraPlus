package com.aurora.studio.plus.model;

/**
 * 一支可交易的股票。
 */
public final class Stock {

    private String symbol = "";
    private String name = "";
    private double price;
    private double basePrice;
    private double volatility = 0.03D;
    private double drift;
    private boolean enabled = true;
    private long updatedAt;

    /** 由服务层按历史价计算，不入库。 */
    private double changePercent;

    public String symbol() {
        return symbol;
    }

    public void symbol(String symbol) {
        this.symbol = symbol == null ? "" : symbol.toUpperCase(java.util.Locale.ROOT);
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        this.name = name;
    }

    public double price() {
        return price;
    }

    public void price(double price) {
        this.price = price;
    }

    public double basePrice() {
        return basePrice;
    }

    public void basePrice(double basePrice) {
        this.basePrice = basePrice;
    }

    public double volatility() {
        return volatility;
    }

    public void volatility(double volatility) {
        this.volatility = volatility;
    }

    public double drift() {
        return drift;
    }

    public void drift(double drift) {
        this.drift = drift;
    }

    public boolean enabled() {
        return enabled;
    }

    public void enabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public void updatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    public double changePercent() {
        return changePercent;
    }

    public void changePercent(double changePercent) {
        this.changePercent = changePercent;
    }
}
