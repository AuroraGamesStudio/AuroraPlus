package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 玩家在极光银行的账户：存款、信用卡额度与信用分。
 */
public final class BankAccount {

    private UUID owner;
    private String name = "";
    private double balance;
    private double creditLimit = 1000.0D;
    private double creditDebt;
    private int creditScore = 600;
    private String cardNumber = "";
    private long lastInterest;
    private long lastCreditInterest;
    private boolean blacklisted;
    private long createdAt;

    public UUID owner() {
        return owner;
    }

    public void owner(UUID owner) {
        this.owner = owner;
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        this.name = name == null ? "" : name;
    }

    public double balance() {
        return balance;
    }

    public void balance(double balance) {
        this.balance = balance;
    }

    public double creditLimit() {
        return creditLimit;
    }

    public void creditLimit(double creditLimit) {
        this.creditLimit = creditLimit;
    }

    public double creditDebt() {
        return creditDebt;
    }

    public void creditDebt(double creditDebt) {
        this.creditDebt = creditDebt;
    }

    public double availableCredit() {
        return Math.max(0.0D, creditLimit - creditDebt);
    }

    public int creditScore() {
        return creditScore;
    }

    public void creditScore(int creditScore) {
        this.creditScore = Math.max(0, Math.min(1000, creditScore));
    }

    public String cardNumber() {
        return cardNumber;
    }

    public void cardNumber(String cardNumber) {
        this.cardNumber = cardNumber == null ? "" : cardNumber;
    }

    public long lastInterest() {
        return lastInterest;
    }

    public void lastInterest(long lastInterest) {
        this.lastInterest = lastInterest;
    }

    public long lastCreditInterest() {
        return lastCreditInterest;
    }

    public void lastCreditInterest(long lastCreditInterest) {
        this.lastCreditInterest = lastCreditInterest;
    }

    public boolean blacklisted() {
        return blacklisted;
    }

    public void blacklisted(boolean blacklisted) {
        this.blacklisted = blacklisted;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
