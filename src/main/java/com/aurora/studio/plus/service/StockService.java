package com.aurora.studio.plus.service;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.model.Stock;
import com.aurora.studio.plus.model.StockHolding;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/**
 * 虚拟股市：股价随机游走 + 均值回归，玩家低买高卖赚差价。
 */
public final class StockService {

    private static final String SPARK = "▁▂▃▄▅▆▇█";

    public enum BuyResult {
        SUCCESS, UNKNOWN, DISABLED, INVALID_AMOUNT, NOT_ENOUGH_MONEY, DB_ERROR
    }

    public enum SellResult {
        SUCCESS, UNKNOWN, INVALID_AMOUNT, NO_SHARES, DB_ERROR
    }

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase database;
    private final Random random = new Random();

    public StockService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.db();
    }

    public boolean enabled() {
        return plugin.configs().stockEnabled();
    }

    /** 第一次运行时按配置里的 defaults 建几只股票。 */
    public void seedDefaults() {
        if (database.countStocks() > 0) {
            return;
        }
        for (String line : plugin.configs().stockDefaults()) {
            String[] parts = line.split(":");
            if (parts.length < 3) {
                continue;
            }
            Stock stock = new Stock();
            stock.symbol(parts[0].trim());
            stock.name(parts[1].trim());
            try {
                stock.price(Double.parseDouble(parts[2].trim()));
                stock.basePrice(stock.price());
                if (parts.length > 3) {
                    stock.volatility(Double.parseDouble(parts[3].trim()));
                }
                if (parts.length > 4) {
                    stock.drift(Double.parseDouble(parts[4].trim()));
                }
            } catch (NumberFormatException ex) {
                plugin.getLogger().warning("股票默认配置格式错误：" + line);
                continue;
            }
            stock.enabled(true);
            stock.updatedAt(System.currentTimeMillis());
            database.insertStock(stock);
            database.addStockHistory(stock.symbol(), stock.price(), stock.updatedAt());
            plugin.getLogger().info("已创建默认股票 " + stock.symbol() + "（" + stock.name() + "）");
        }
    }

    public List<Stock> all() {
        List<Stock> stocks = database.stocks();
        for (Stock stock : stocks) {
            stock.changePercent(changePercent(stock));
        }
        return stocks;
    }

    public Stock get(String symbol) {
        if (symbol == null || symbol.isEmpty()) {
            return null;
        }
        Stock stock = database.findStock(symbol.toUpperCase(Locale.ROOT));
        if (stock != null) {
            stock.changePercent(changePercent(stock));
        }
        return stock;
    }

    public double changePercent(Stock stock) {
        List<Double> history = database.stockHistory(stock.symbol(), 2);
        if (history.size() < 2) {
            return 0.0D;
        }
        double previous = history.get(0);
        if (previous <= 0) {
            return 0.0D;
        }
        return round((stock.price() - previous) / previous * 100.0D);
    }

    public List<Double> history(String symbol, int limit) {
        return database.stockHistory(symbol, limit);
    }

    /** 价格跳动一次。 */
    public void tick() {
        long now = System.currentTimeMillis();
        double min = plugin.configs().stockMinPrice();
        double max = plugin.configs().stockMaxPrice();
        for (Stock stock : database.stocks()) {
            if (!stock.enabled()) {
                continue;
            }
            double shock = random.nextGaussian() * stock.volatility();
            double pull = (stock.basePrice() - stock.price()) / Math.max(1.0D, stock.basePrice()) * 0.08D;
            double rate = stock.drift() + shock + pull;
            double next = stock.price() * (1.0D + rate);
            next = Math.max(min, Math.min(max, round(next)));
            database.updateStockPrice(stock.symbol(), next, now);
            database.addStockHistory(stock.symbol(), next, now);
            database.pruneStockHistory(stock.symbol(), plugin.configs().stockHistoryPoints());
        }
    }

    public BuyResult buy(Player player, String symbol, long shares) {
        if (!validShares(shares)) {
            return BuyResult.INVALID_AMOUNT;
        }
        Stock stock = get(symbol);
        if (stock == null) {
            return BuyResult.UNKNOWN;
        }
        if (!stock.enabled()) {
            return BuyResult.DISABLED;
        }
        EconomyProvider economy = plugin.economies().get(plugin.economies().defaultCurrency());
        double cost = round(stock.price() * shares * (1.0D + plugin.configs().stockFeeRate()));
        if (!economy.has(player.getUniqueId(), cost)) {
            player.sendMessage(plugin.messages().prefixed("stock.not-enough-money",
                    "cost", economy.format(cost),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return BuyResult.NOT_ENOUGH_MONEY;
        }
        if (!economy.withdraw(player.getUniqueId(), cost)) {
            return BuyResult.NOT_ENOUGH_MONEY;
        }
        StockHolding holding = database.findHolding(player.getUniqueId(), stock.symbol());
        if (holding == null) {
            holding = new StockHolding();
            holding.owner(player.getUniqueId());
            holding.symbol(stock.symbol());
            holding.shares(shares);
            holding.avgCost(cost / shares);
        } else {
            double totalCost = holding.avgCost() * holding.shares() + cost;
            holding.shares(holding.shares() + shares);
            holding.avgCost(totalCost / holding.shares());
        }
        database.saveHolding(holding);

        plugin.records().log(RecordType.STOCK_BUY, player.getUniqueId(), player.getName(), null, null,
                stock.symbol(), (int) Math.min(shares, Integer.MAX_VALUE), cost,
                plugin.economies().defaultCurrency().id(), "买入 " + stock.name());
        player.sendMessage(plugin.messages().prefixed("stock.bought",
                "code", stock.symbol(),
                "shares", shares,
                "cost", economy.format(cost),
                "avg", economy.format(holding.avgCost())));
        return BuyResult.SUCCESS;
    }

    public SellResult sell(Player player, String symbol, long shares) {
        if (!validShares(shares)) {
            return SellResult.INVALID_AMOUNT;
        }
        Stock stock = get(symbol);
        if (stock == null) {
            return SellResult.UNKNOWN;
        }
        StockHolding holding = database.findHolding(player.getUniqueId(), stock.symbol());
        if (holding == null || holding.shares() < shares) {
            return SellResult.NO_SHARES;
        }
        double income = round(stock.price() * shares * (1.0D - plugin.configs().stockFeeRate()));
        holding.shares(holding.shares() - shares);
        database.saveHolding(holding);

        EconomyProvider economy = plugin.economies().get(plugin.economies().defaultCurrency());
        economy.deposit(player.getUniqueId(), income);

        plugin.records().log(RecordType.STOCK_SELL, player.getUniqueId(), player.getName(), null, null,
                stock.symbol(), (int) Math.min(shares, Integer.MAX_VALUE), income,
                plugin.economies().defaultCurrency().id(), "卖出 " + stock.name());
        player.sendMessage(plugin.messages().prefixed("stock.sold",
                "code", stock.symbol(),
                "shares", shares,
                "income", economy.format(income)));
        return SellResult.SUCCESS;
    }

    public List<StockHolding> holdings(UUID owner) {
        return database.holdings(owner);
    }

    public double marketValue(UUID owner) {
        double value = 0.0D;
        for (StockHolding holding : database.holdings(owner)) {
            Stock stock = database.findStock(holding.symbol());
            if (stock != null) {
                value += stock.price() * holding.shares();
            }
        }
        return round(value);
    }

    public double costValue(UUID owner) {
        double value = 0.0D;
        for (StockHolding holding : database.holdings(owner)) {
            value += holding.avgCost() * holding.shares();
        }
        return round(value);
    }

    public String sparkline(List<Double> prices) {
        if (prices == null || prices.isEmpty()) {
            return "";
        }
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (double price : prices) {
            min = Math.min(min, price);
            max = Math.max(max, price);
        }
        StringBuilder builder = new StringBuilder();
        double span = Math.max(1.0E-9D, max - min);
        for (double price : prices) {
            int index = (int) Math.round((price - min) / span * (SPARK.length() - 1));
            builder.append(SPARK.charAt(Math.max(0, Math.min(SPARK.length() - 1, index))));
        }
        return builder.toString();
    }

    private boolean validShares(long shares) {
        return shares > 0 && shares <= 10_000_000L;
    }

    /** 管理命令用：新建股票。 */
    public boolean create(String symbol, String name, double price, double volatility, double drift) {
        if (symbol == null || symbol.isBlank() || name == null || name.isBlank()) {
            return false;
        }
        if (database.findStock(symbol) != null) {
            return false;
        }
        double safePrice = Math.max(plugin.configs().stockMinPrice(),
                Math.min(plugin.configs().stockMaxPrice(), price));
        Stock stock = new Stock();
        stock.symbol(symbol.trim().toUpperCase(Locale.ROOT));
        stock.name(name.trim());
        stock.price(safePrice);
        stock.basePrice(safePrice);
        stock.volatility(Math.max(0.001D, Math.min(0.5D, volatility)));
        stock.drift(Math.max(-0.2D, Math.min(0.2D, drift)));
        stock.enabled(true);
        stock.updatedAt(System.currentTimeMillis());
        database.insertStock(stock);
        database.addStockHistory(stock.symbol(), safePrice, stock.updatedAt());
        return true;
    }

    public void setPrice(String symbol, double price) {
        Stock stock = database.findStock(symbol);
        if (stock == null) {
            return;
        }
        double safePrice = Math.max(plugin.configs().stockMinPrice(),
                Math.min(plugin.configs().stockMaxPrice(), price));
        long now = System.currentTimeMillis();
        database.updateStockPrice(stock.symbol(), safePrice, now);
        database.addStockHistory(stock.symbol(), safePrice, now);
    }

    public void delete(String symbol) {
        database.deleteStock(symbol);
    }

    private double round(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }
}
