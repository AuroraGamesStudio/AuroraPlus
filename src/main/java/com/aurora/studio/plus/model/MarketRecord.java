package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 一条交易/操作记录。
 */
public final class MarketRecord {

    private long id;
    private RecordType type = RecordType.LIST;
    private UUID actorUuid;
    private String actorName;
    private UUID targetUuid;
    private String targetName;
    private String itemName = "";
    private int amount;
    private double money;
    private String currency = "INTERNAL";
    private long createdAt;
    private String note = "";

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public RecordType type() {
        return type;
    }

    public void type(RecordType type) {
        this.type = type;
    }

    public UUID actorUuid() {
        return actorUuid;
    }

    public void actorUuid(UUID actorUuid) {
        this.actorUuid = actorUuid;
    }

    public String actorName() {
        return actorName;
    }

    public void actorName(String actorName) {
        this.actorName = actorName;
    }

    public UUID targetUuid() {
        return targetUuid;
    }

    public void targetUuid(UUID targetUuid) {
        this.targetUuid = targetUuid;
    }

    public String targetName() {
        return targetName;
    }

    public void targetName(String targetName) {
        this.targetName = targetName;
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

    public double money() {
        return money;
    }

    public void money(double money) {
        this.money = money;
    }

    public String currency() {
        return currency;
    }

    public void currency(String currency) {
        this.currency = currency;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public String note() {
        return note;
    }

    public void note(String note) {
        this.note = note;
    }
}
