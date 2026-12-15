package com.aurora.studio.plus.gui;

import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.SortMode;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

/**
 * 市场界面持有者，用来在点击事件里还原"当前是哪个界面、第几页、什么筛选条件"。
 */
public final class MarketHolder implements InventoryHolder {

    public enum View {
        MAIN, BROWSE, DETAIL, AUCTION, AUCTION_DETAIL, MY_LISTINGS, MAILBOX, STATS, PROFILE, RECORDS,
        STOCKS, STOCK_DETAIL, STOCK_PORTFOLIO
    }

    private final View view;
    private Inventory inventory;

    private int page;
    private String category = "ALL";
    private String keyword = "";
    private SortMode sort = SortMode.NEWEST;
    private long listingId;
    private java.util.UUID profileUuid;
    private String profileName = "";
    private String stockSymbol = "";

    private List<Listing> listings = new ArrayList<>();
    private List<MailboxEntry> mailbox = new ArrayList<>();

    public MarketHolder(View view) {
        this.view = view;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void inventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public View view() {
        return view;
    }

    public int page() {
        return page;
    }

    public MarketHolder page(int page) {
        this.page = page;
        return this;
    }

    public String category() {
        return category;
    }

    public MarketHolder category(String category) {
        this.category = category;
        return this;
    }

    public String keyword() {
        return keyword;
    }

    public MarketHolder keyword(String keyword) {
        this.keyword = keyword == null ? "" : keyword;
        return this;
    }

    public SortMode sort() {
        return sort;
    }

    public MarketHolder sort(SortMode sort) {
        this.sort = sort;
        return this;
    }

    public long listingId() {
        return listingId;
    }

    public MarketHolder listingId(long listingId) {
        this.listingId = listingId;
        return this;
    }

    public java.util.UUID profileUuid() {
        return profileUuid;
    }

    public MarketHolder profileUuid(java.util.UUID profileUuid) {
        this.profileUuid = profileUuid;
        return this;
    }

    public String profileName() {
        return profileName;
    }

    public MarketHolder profileName(String profileName) {
        this.profileName = profileName == null ? "" : profileName;
        return this;
    }

    public String stockSymbol() {
        return stockSymbol;
    }

    public MarketHolder stockSymbol(String stockSymbol) {
        this.stockSymbol = stockSymbol == null ? "" : stockSymbol;
        return this;
    }

    public List<Listing> listings() {
        return listings;
    }

    public MarketHolder listings(List<Listing> listings) {
        this.listings = listings == null ? new ArrayList<>() : listings;
        return this;
    }

    public List<MailboxEntry> mailbox() {
        return mailbox;
    }

    public MarketHolder mailbox(List<MailboxEntry> mailbox) {
        this.mailbox = mailbox == null ? new ArrayList<>() : mailbox;
        return this;
    }
}
