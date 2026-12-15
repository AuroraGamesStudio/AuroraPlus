package com.aurora.studio.plus.model;

import java.util.UUID;

/**
 * 一笔贷款：lender 为空表示银行贷款，否则为玩家之间的借贷。
 */
public final class Loan {

    public static final String ACTIVE = "ACTIVE";
    public static final String OVERDUE = "OVERDUE";
    public static final String PAID = "PAID";
    public static final String DEFAULTED = "DEFAULTED";

    private long id;
    private UUID borrower;
    private String borrowerName = "";
    private UUID lender;
    private String lenderName = "";
    private double principal;
    private double remaining;
    private double rate;
    private long dueAt;
    private String status = ACTIVE;
    private long teamId;
    private long overdueAt;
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

    public UUID lender() {
        return lender;
    }

    public void lender(UUID lender) {
        this.lender = lender;
    }

    public String lenderName() {
        return lenderName;
    }

    public void lenderName(String lenderName) {
        this.lenderName = lenderName == null ? "" : lenderName;
    }

    public boolean bankLoan() {
        return lender == null && teamId == 0;
    }

    public boolean teamLoan() {
        return teamId > 0;
    }

    public double principal() {
        return principal;
    }

    public void principal(double principal) {
        this.principal = principal;
    }

    public double remaining() {
        return remaining;
    }

    public void remaining(double remaining) {
        this.remaining = remaining;
    }

    public double rate() {
        return rate;
    }

    public void rate(double rate) {
        this.rate = rate;
    }

    public long dueAt() {
        return dueAt;
    }

    public void dueAt(long dueAt) {
        this.dueAt = dueAt;
    }

    public long teamId() {
        return teamId;
    }

    public void teamId(long teamId) {
        this.teamId = teamId;
    }

    public long overdueAt() {
        return overdueAt;
    }

    public void overdueAt(long overdueAt) {
        this.overdueAt = overdueAt;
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
