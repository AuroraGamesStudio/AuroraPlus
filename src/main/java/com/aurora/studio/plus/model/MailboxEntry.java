package com.aurora.studio.plus.model;

import java.util.Locale;
import java.util.UUID;

/**
 * 邮箱中的一条待领取记录：物品或钱。
 */
public final class MailboxEntry {

    public enum Type {
        ITEM, MONEY;

        public static Type byName(String name) {
            if (name == null) {
                return ITEM;
            }
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return ITEM;
            }
        }
    }

    private long id;
    private UUID owner;
    private Type type = Type.ITEM;
    private String payload;
    private double amount;
    private String currency = "INTERNAL";
    private long createdAt;
    private String note = "";

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public UUID owner() {
        return owner;
    }

    public void owner(UUID owner) {
        this.owner = owner;
    }

    public Type type() {
        return type;
    }

    public void type(Type type) {
        this.type = type;
    }

    public String payload() {
        return payload;
    }

    public void payload(String payload) {
        this.payload = payload;
    }

    public double amount() {
        return amount;
    }

    public void amount(double amount) {
        this.amount = amount;
    }

    public String currency() {
        return currency;
    }

    public void currency(String currency) {
        this.currency = currency == null ? "INTERNAL" : currency;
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
