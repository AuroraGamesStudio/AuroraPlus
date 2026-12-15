package com.aurora.studio.plus.model;

/**
 * 一期彩票。status 为 OPEN 时接受投注。
 */
public final class LotteryRound {

    public static final String OPEN = "OPEN";
    public static final String DRAWN = "DRAWN";

    private long id;
    private double pot;
    private int winningNumber = -1;
    private String status = OPEN;
    private long createdAt;
    private long drawnAt;

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public double pot() {
        return pot;
    }

    public void pot(double pot) {
        this.pot = pot;
    }

    public int winningNumber() {
        return winningNumber;
    }

    public void winningNumber(int winningNumber) {
        this.winningNumber = winningNumber;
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

    public long drawnAt() {
        return drawnAt;
    }

    public void drawnAt(long drawnAt) {
        this.drawnAt = drawnAt;
    }
}
