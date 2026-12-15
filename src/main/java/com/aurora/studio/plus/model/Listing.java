package com.aurora.studio.plus.model;

import java.util.Locale;
import java.util.UUID;

/**
 * 一条市场挂单。
 */
public final class Listing {

    public enum Status {
        ACTIVE, SOLD, EXPIRED, CANCELLED;

        public static Status byName(String name) {
            if (name == null) {
                return ACTIVE;
            }
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return ACTIVE;
            }
        }
    }

    public enum Mode {
        MARKET, AUCTION;

        public static Mode byName(String name) {
            if (name == null) {
                return MARKET;
            }
            try {
                return valueOf(name.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                return MARKET;
            }
        }
    }

    private long id;
    private UUID sellerUuid;
    private String sellerName;
    private String itemData;
    private String itemName;
    private int amount;
    private double price;
    private MarketCategory category = MarketCategory.MISC;
    private long listedAt;
    private long expiresAt;
    private Status status = Status.ACTIVE;
    private Mode mode = Mode.MARKET;
    private double bid;
    private UUID bidderUuid;
    private String bidderName;
    private double buyout;
    private String currency = "INTERNAL";
    private UUID buyerUuid;
    private String buyerName;
    private long soldAt;

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }

    public UUID sellerUuid() {
        return sellerUuid;
    }

    public void sellerUuid(UUID sellerUuid) {
        this.sellerUuid = sellerUuid;
    }

    public String sellerName() {
        return sellerName;
    }

    public void sellerName(String sellerName) {
        this.sellerName = sellerName;
    }

    public String itemData() {
        return itemData;
    }

    public void itemData(String itemData) {
        this.itemData = itemData;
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

    public double price() {
        return price;
    }

    public void price(double price) {
        this.price = price;
    }

    public MarketCategory category() {
        return category;
    }

    public void category(MarketCategory category) {
        this.category = category;
    }

    public long listedAt() {
        return listedAt;
    }

    public void listedAt(long listedAt) {
        this.listedAt = listedAt;
    }

    public long expiresAt() {
        return expiresAt;
    }

    public void expiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Status status() {
        return status;
    }

    public void status(Status status) {
        this.status = status;
    }

    public Mode mode() {
        return mode;
    }

    public void mode(Mode mode) {
        this.mode = mode;
    }

    public boolean isAuction() {
        return mode == Mode.AUCTION;
    }

    public double bid() {
        return bid;
    }

    public void bid(double bid) {
        this.bid = bid;
    }

    public UUID bidderUuid() {
        return bidderUuid;
    }

    public void bidderUuid(UUID bidderUuid) {
        this.bidderUuid = bidderUuid;
    }

    public String bidderName() {
        return bidderName;
    }

    public void bidderName(String bidderName) {
        this.bidderName = bidderName;
    }

    public double buyout() {
        return buyout;
    }

    public void buyout(double buyout) {
        this.buyout = buyout;
    }

    public String currency() {
        return currency;
    }

    public void currency(String currency) {
        this.currency = currency == null ? "INTERNAL" : currency;
    }

    public MoneyCurrency currencyType() {
        return MoneyCurrency.byId(currency);
    }

    public boolean hasBidder() {
        return bidderUuid != null;
    }

    /** 当前应支付的价格：有出价用出价，否则用起拍价。 */
    public double currentPrice() {
        return hasBidder() ? bid : price;
    }

    public UUID buyerUuid() {
        return buyerUuid;
    }
    public void buyerUuid(UUID buyerUuid) {
        this.buyerUuid = buyerUuid;
    }

    public String buyerName() {
        return buyerName;
    }

    public void buyerName(String buyerName) {
        this.buyerName = buyerName;
    }

    public long soldAt() {
        return soldAt;
    }

    public void soldAt(long soldAt) {
        this.soldAt = soldAt;
    }

    public boolean isActive() {
        return status == Status.ACTIVE;
    }

    public long remaining() {
        return Math.max(0L, expiresAt - System.currentTimeMillis());
    }

    public double unitPrice() {
        return amount <= 0 ? price : price / amount;
    }
}
