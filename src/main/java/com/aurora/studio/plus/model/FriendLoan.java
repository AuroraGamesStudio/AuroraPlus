package com.aurora.studio.plus.model;

import java.util.UUID;

/** 好友之间的借款。 */
public final class FriendLoan {
    public static final String ACTIVE = "ACTIVE";
    public static final String OVERDUE = "OVERDUE";
    public static final String PAID = "PAID";
    public static final String DEFAULTED = "DEFAULTED";

    public long id;
    public UUID lender;
    public String lenderName;
    public UUID borrower;
    public String borrowerName;
    public double principal;
    public double remaining;
    public double rate;
    public long dueAt;
    public String status = ACTIVE;
    public long overdueAt;
    public long createdAt;

    public boolean active() {
        return ACTIVE.equals(status) || OVERDUE.equals(status) || DEFAULTED.equals(status);
    }
}
