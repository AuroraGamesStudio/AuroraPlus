package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 玩家发布的借款需求，等待其他玩家放款。
 */
public final class LoanRequest {

    public static final String OPEN = "OPEN";
    public static final String FUNDED = "FUNDED";
    public static final String CANCELLED = "CANCELLED";

    private long id;
    private UUID borrower;
    private String borrowerName = "";
    private double amount;
    private double rate;
    private int days;
    private String status = OPEN;
    private long createdAt;

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public UUID borrower() {
        return borrower;
    }

    public void borrower(UUID borrower) {
        this.borrower = borrower;
    }

    public String borrowerName() {
        return borrowerName;
    }

    public void borrowerName(String borrowerName) {
        this.borrowerName = borrowerName == null ? "" : borrowerName;
    }

    public double amount() {
        return amount;
    }

    public void amount(double amount) {
        this.amount = amount;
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

    public double total() {
        return amount * (1.0D + rate);
    }

    public String status() {
        return status;
    }

    public void status(String status) {
        this.status = status;
    }

    public long createdAt() {
        return createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
