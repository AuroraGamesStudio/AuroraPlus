package com.aurora.studio.plus.config;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * config.yml 的强类型读取入口，reload 时会整体刷新缓存。
 */
public final class ConfigManager {

    private final AuroraPlusPlugin plugin;

    private String guiTitle;
    private String defaultSort;
    private int maxListings;
    private int listingHours;
    private double minPrice;
    private double maxPrice;
    private double taxRate;
    private String taxMode;
    private boolean confirmPurchase;
    private boolean announceSales;
    private int expiryIntervalSeconds;
    private int auctionHours;
    private double bidIncrementPercent;
    private int auctionExtendSeconds;
    private boolean autoClaimOnJoin;    private int mailboxLimit;
    private String currencyName;
    private String currencySymbol;
    private boolean internalEconomyEnabled;
    private double startingBalance;
    private boolean allowDamagedItems;
    private boolean searchSellerName;
    private Set<Material> blockedMaterials;
    private boolean recorderEnabled;
    private int recordKeepDays;
    private boolean signShopEnabled;
    private boolean stockEnabled;
    private int stockUpdateSeconds;
    private int stockHistoryPoints;
    private double stockFeeRate;
    private double stockMinPrice;
    private double stockMaxPrice;
    private List<String> stockDefaults;

    private boolean financeEnabled;
    private int financeTaskSeconds;
    private double bankInterestRate;
    private int bankInterestMinutes;
    private double creditBaseLimit;
    private double creditScoreStep;
    private double creditMaxLimit;
    private double creditInterestRate;
    private int creditInterestMinutes;
    private double loanMaxMultiplier;
    private double loanBaseRate;
    private int loanTermDays;
    private double loanOverduePenalty;
    private int loanGraceDays;
    private int teamMaxMembers;
    private int teamMaxPerPlayer;
    private double teamMaxLoan;
    private double lotteryTicketPrice;
    private int lotteryDrawMinutes;
    private boolean gambleEnabled;
    private double gambleMinBet;
    private double gambleMaxBet;

    public ConfigManager(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();

        this.guiTitle = c.getString("settings.gui-title", "&8极光全球市场");
        this.defaultSort = c.getString("settings.default-sort", "NEWEST").toUpperCase(Locale.ROOT);
        this.maxListings = Math.max(1, c.getInt("settings.max-listings-per-player", 10));
        this.listingHours = Math.max(1, c.getInt("settings.listing-duration-hours", 48));
        this.minPrice = Math.max(0.0D, c.getDouble("settings.min-price", 1.0D));
        this.maxPrice = Math.max(this.minPrice, c.getDouble("settings.max-price", 100000000.0D));
        this.taxRate = Math.min(1.0D, Math.max(0.0D, c.getDouble("settings.tax-rate", 0.05D)));
        this.taxMode = c.getString("settings.tax-mode", "SELLER").toUpperCase(Locale.ROOT);
        this.confirmPurchase = c.getBoolean("settings.confirm-purchase", true);
        this.announceSales = c.getBoolean("settings.announce-sales", false);
        this.allowDamagedItems = c.getBoolean("settings.allow-damaged-items", true);
        this.searchSellerName = c.getBoolean("settings.search-by-seller-name", true);

        this.expiryIntervalSeconds = Math.max(10, c.getInt("settings.expiry-check-interval-seconds", 60));
        this.auctionHours = Math.max(1, c.getInt("auction.duration-hours", 24));
        this.bidIncrementPercent = Math.max(1.0D, c.getDouble("auction.min-increment-percent", 5.0D));
        this.auctionExtendSeconds = Math.max(0, c.getInt("auction.extend-seconds", 60));
        this.autoClaimOnJoin = c.getBoolean("mailbox.auto-claim-on-join", true);
        this.mailboxLimit = Math.max(10, c.getInt("mailbox.max-entries-per-player", 100));

        this.currencyName = c.getString("economy.internal.currency-name", "金币");
        this.currencySymbol = c.getString("economy.internal.currency-symbol", "⛃");
        this.internalEconomyEnabled = c.getBoolean("economy.internal.enabled", true);
        this.startingBalance = c.getDouble("economy.internal.starting-balance", 1000.0D);
        this.recorderEnabled = c.getBoolean("recorder.enabled", true);
        this.recordKeepDays = Math.max(0, c.getInt("recorder.keep-days", 30));
        this.signShopEnabled = c.getBoolean("sign-shop.enabled", true);
        this.stockEnabled = c.getBoolean("stock.enabled", true);
        this.stockUpdateSeconds = Math.max(10, c.getInt("stock.update-seconds", 60));
        this.stockHistoryPoints = Math.max(5, c.getInt("stock.history-points", 60));
        this.stockFeeRate = Math.min(0.5D, Math.max(0.0D, c.getDouble("stock.fee-rate", 0.01D)));
        this.stockMinPrice = Math.max(0.01D, c.getDouble("stock.min-price", 1.0D));
        this.stockMaxPrice = Math.max(this.stockMinPrice, c.getDouble("stock.max-price", 1000000.0D));
        this.financeEnabled = c.getBoolean("finance.enabled", true);
        this.financeTaskSeconds = Math.max(10, c.getInt("finance.task-seconds", 60));
        this.bankInterestRate = Math.max(0.0D, c.getDouble("finance.bank.interest-rate", 0.005D));
        this.bankInterestMinutes = Math.max(1, c.getInt("finance.bank.interest-minutes", 30));
        this.creditBaseLimit = Math.max(0.0D, c.getDouble("finance.credit.base-limit", 1000.0D));
        this.creditScoreStep = Math.max(0.0D, c.getDouble("finance.credit.score-step", 10.0D));
        this.creditMaxLimit = Math.max(this.creditBaseLimit,
                c.getDouble("finance.credit.max-limit", 50000.0D));
        this.creditInterestRate = Math.max(0.0D, c.getDouble("finance.credit.interest-rate", 0.02D));
        this.creditInterestMinutes = Math.max(1, c.getInt("finance.credit.interest-minutes", 1440));
        this.loanMaxMultiplier = Math.max(1.0D, c.getDouble("finance.loan.max-multiplier", 3.0D));
        this.loanBaseRate = Math.max(0.0D, c.getDouble("finance.loan.base-rate", 0.08D));
        this.loanTermDays = Math.max(1, c.getInt("finance.loan.term-days", 7));
        this.loanOverduePenalty = Math.max(0.0D, c.getDouble("finance.loan.overdue-penalty", 0.10D));
        this.loanGraceDays = Math.max(1, c.getInt("finance.loan.grace-days", 3));
        this.teamMaxMembers = Math.max(2, c.getInt("finance.team.max-members", 20));
        this.teamMaxPerPlayer = Math.max(1, c.getInt("finance.team.max-teams-per-player", 3));
        this.teamMaxLoan = Math.max(100.0D, c.getDouble("finance.team.max-loan", 1000000.0D));
        this.lotteryTicketPrice = Math.max(1.0D, c.getDouble("finance.lottery.ticket-price", 100.0D));
        this.lotteryDrawMinutes = Math.max(1, c.getInt("finance.lottery.draw-minutes", 10));
        this.gambleEnabled = c.getBoolean("finance.gamble.enabled", true);
        this.gambleMinBet = Math.max(1.0D, c.getDouble("finance.gamble.min-bet", 10.0D));
        this.gambleMaxBet = Math.max(this.gambleMinBet, c.getDouble("finance.gamble.max-bet", 10000.0D));

        this.stockDefaults = c.getStringList("stock.defaults");
        if (this.stockDefaults.isEmpty()) {
            // 旧版 config.yml 没有 stock 段时，用内置默认股票兜底，升级后即可直接使用
            this.stockDefaults = java.util.List.of(
                    "AURORA:极光科技:100:0.04:0.001",
                    "CAT:猫猫矿业:50:0.06:0.0005",
                    "TOY:玩具工坊:25:0.08:0",
                    "ICE:冰雪能源:180:0.03:0.0008",
                    "MOON:月光传媒:75:0.05:-0.0005");
        }

        Set<Material> blocked = new HashSet<>();
        List<String> blockedNames = c.getStringList("settings.blocked-materials");
        for (String name : blockedNames) {
            Material material = Material.matchMaterial(name);
            if (material != null) {
                blocked.add(material);
            } else {
                plugin.getLogger().warning("config.yml 中无法识别的物品：" + name);
            }
        }
        blocked.add(Material.AIR);
        this.blockedMaterials = Collections.unmodifiableSet(blocked);
    }

    public String guiTitle() {
        return guiTitle;
    }

    public String defaultSort() {
        return defaultSort;
    }

    public int maxListings() {
        return maxListings;
    }

    public int listingHours() {
        return listingHours;
    }

    public double minPrice() {
        return minPrice;
    }

    public double maxPrice() {
        return maxPrice;
    }

    public double taxRate() {
        return taxRate;
    }

    /** SELLER / BUYER / SPLIT */
    public String taxMode() {
        return taxMode;
    }

    public boolean confirmPurchase() {
        return confirmPurchase;
    }

    public boolean announceSales() {
        return announceSales;
    }

    public int expiryIntervalSeconds() {
        return expiryIntervalSeconds;
    }

    public int auctionHours() {
        return auctionHours;
    }

    public double bidIncrementPercent() {
        return bidIncrementPercent;
    }

    public int auctionExtendSeconds() {
        return auctionExtendSeconds;
    }

    public boolean autoClaimOnJoin() {
        return autoClaimOnJoin;
    }

    public int mailboxLimit() {
        return mailboxLimit;
    }

    public String currencyName() {
        return currencyName;
    }

    public String currencySymbol() {
        return currencySymbol;
    }

    public boolean internalEconomyEnabled() {
        return internalEconomyEnabled;
    }

    public double startingBalance() {
        return startingBalance;
    }

    public boolean recorderEnabled() {
        return recorderEnabled;
    }

    public int recordKeepDays() {
        return recordKeepDays;
    }

    public boolean signShopEnabled() {
        return signShopEnabled;
    }

    public boolean stockEnabled() {
        return stockEnabled;
    }

    public int stockUpdateSeconds() {
        return stockUpdateSeconds;
    }

    public int stockHistoryPoints() {
        return stockHistoryPoints;
    }

    public double stockFeeRate() {
        return stockFeeRate;
    }

    public double stockMinPrice() {
        return stockMinPrice;
    }

    public double stockMaxPrice() {
        return stockMaxPrice;
    }

    public List<String> stockDefaults() {
        return stockDefaults;
    }

    public boolean financeEnabled() {
        return financeEnabled;
    }

    public int financeTaskSeconds() {
        return financeTaskSeconds;
    }

    public double bankInterestRate() {
        return bankInterestRate;
    }

    public int bankInterestMinutes() {
        return bankInterestMinutes;
    }

    public double creditBaseLimit() {
        return creditBaseLimit;
    }

    public double creditScoreStep() {
        return creditScoreStep;
    }

    public double creditMaxLimit() {
        return creditMaxLimit;
    }

    public double creditInterestRate() {
        return creditInterestRate;
    }

    public int creditInterestMinutes() {
        return creditInterestMinutes;
    }

    public double loanMaxMultiplier() {
        return loanMaxMultiplier;
    }

    public double loanBaseRate() {
        return loanBaseRate;
    }

    public int loanTermDays() {
        return loanTermDays;
    }

    public double loanOverduePenalty() {
        return loanOverduePenalty;
    }

    public int loanGraceDays() {
        return loanGraceDays;
    }

    public int teamMaxMembers() {
        return teamMaxMembers;
    }

    public int teamMaxPerPlayer() {
        return teamMaxPerPlayer;
    }

    public double teamMaxLoan() {
        return teamMaxLoan;
    }

    public double lotteryTicketPrice() {
        return lotteryTicketPrice;
    }

    public int lotteryDrawMinutes() {
        return lotteryDrawMinutes;
    }

    public boolean gambleEnabled() {
        return gambleEnabled;
    }

    public double gambleMinBet() {
        return gambleMinBet;
    }

    public double gambleMaxBet() {
        return gambleMaxBet;
    }

    public boolean allowDamagedItems() {
        return allowDamagedItems;
    }

    public boolean searchSellerName() {
        return searchSellerName;
    }

    public boolean isBlocked(Material material) {
        return blockedMaterials.contains(material);
    }
}
