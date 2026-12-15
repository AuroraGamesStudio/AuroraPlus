package com.aurora.studio.plus.model;

import java.util.UUID;

/** 好友借款申请：borrower 向 lender 申请。 */
public final class FriendBorrowRequest {
    public long id;
    public UUID lender;
    public String lenderName;
    public UUID borrower;
    public String borrowerName;
    public double amount;
    public double rate;
    public int days;
    public long createdAt;
}
