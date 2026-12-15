package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 牌子商店：玩家在牌子上写 [市场] / 单价 / 数量，右键即可购买。
 */
public final class SignShop {

    private long id;
    private String world = "";
    private int x;
    private int y;
    private int z;
    private UUID ownerUuid;
    private String ownerName = "";
    private String itemData = "";
    private String itemName = "";
    private int amount;
    private double price;
    private String currency = "INTERNAL";
    private boolean active = true;
    private long createdAt;

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public String world() {
        return world;
    }

    public void world(String world) {
        this.world = world;
    }

    public int x() {
        return x;
    }

    public void x(int x) {
        this.x = x;
    }

    public int y() {
        return y;
    }

    public void y(int y) {
        this.y = y;
    }

    public int z() {
        return z;
    }

    public void z(int z) {
        this.z = z;
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public void ownerUuid(UUID ownerUuid) {
        this.ownerUuid = ownerUuid;
    }

    public String ownerName() {
        return ownerName;
    }

    public void ownerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String itemData() {
        return itemData;
    }

    public void itemData(String itemData) {
        this.itemData = itemData;
    }

    public String itemName() {
        return itemName;
    }

    public void itemName(String itemName) {
        this.itemName = itemName;
    }

    public int amount() {
        return amount;
    }

    public void amount(int amount) {
        this.amount = amount;
    }

    public double price() {
        return price;
    }

    public void price(double price) {
        this.price = price;
    }

    public String currency() {
        return currency;
    }

    public void currency(String currency) {
        this.currency = currency;
    }

    public MoneyCurrency currencyType() {
        return MoneyCurrency.byId(currency);
    }

    public boolean active() {
        return active;
    }

    public void active(boolean active) {
        this.active = active;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String locationKey() {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
