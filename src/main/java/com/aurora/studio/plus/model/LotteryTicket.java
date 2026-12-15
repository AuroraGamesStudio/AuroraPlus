package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 一张三位数彩票。
 */
public final class LotteryTicket {

    private long id;
    private UUID owner;
    private String ownerName = "";
    private int number;
    private long roundId;
    private long createdAt;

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

    public String ownerName() {
        return ownerName;
    }

    public void ownerName(String ownerName) {
        this.ownerName = ownerName == null ? "" : ownerName;
    }

    public int number() {
        return number;
    }

    public void number(int number) {
        this.number = number;
    }

    public long roundId() {
        return roundId;
    }

    public void roundId(long roundId) {
        this.roundId = roundId;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
