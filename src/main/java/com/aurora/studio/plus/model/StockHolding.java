package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 玩家持仓。
 */
public final class StockHolding {

    private UUID owner;
    private String symbol = "";
    private long shares;
    private double avgCost;

    public UUID owner() {
        return owner;
    }

    public void owner(UUID owner) {
        this.owner = owner;
    }

    public String symbol() {
        return symbol;
    }

    public void symbol(String symbol) {
        this.symbol = symbol;
    }

    public long shares() {
        return shares;
    }

    public void shares(long shares) {
        this.shares = shares;
    }

    public double avgCost() {
        return avgCost;
    }

    public void avgCost(double avgCost) {
        this.avgCost = avgCost;
    }
}
