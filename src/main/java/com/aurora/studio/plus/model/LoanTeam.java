package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 玩家组成的贷款团队：普通贷款团队或高利贷团队，使用团队资金池放款。
 */
public final class LoanTeam {

    public static final String NORMAL = "NORMAL";
    public static final String SHARK = "SHARK";

    private long id;
    private String name = "";
    private String type = NORMAL;
    private UUID owner;
    private String ownerName = "";
    private double pool;
    private double rate;
    private int days;
    private double penaltyRate;
    private int minCredit;
    private long createdAt;

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        this.name = name == null ? "" : name;
    }

    public String type() {
        return type;
    }

    public void type(String type) {
        this.type = type;
    }

    public boolean shark() {
        return SHARK.equals(type);
    }

    public String typeName() {
        return shark() ? "高利贷团队" : "普通贷款团队";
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

    public double pool() {
        return pool;
    }

    public void pool(double pool) {
        this.pool = pool;
    }

    public double rate() {
        return rate;
    }

    public void rate(double rate) {
        this.rate = rate;
    }

    public int days() {
        return days;
    }

    public void days(int days) {
        this.days = days;
    }

    public double penaltyRate() {
        return penaltyRate;
    }

    public void penaltyRate(double penaltyRate) {
        this.penaltyRate = penaltyRate;
    }

    public int minCredit() {
        return minCredit;
    }

    public void minCredit(int minCredit) {
        this.minCredit = minCredit;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
