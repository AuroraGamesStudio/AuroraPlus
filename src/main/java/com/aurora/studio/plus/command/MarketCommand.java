package com.aurora.studio.plus.command;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.config.MessageManager;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.economy.InternalEconomy;
import com.aurora.studio.plus.gui.GuiManager;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.service.MarketService;
import com.aurora.studio.plus.util.Items;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /market 主命令与子命令。
 */
public final class MarketCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUB_COMMANDS = Arrays.asList(
            "help", "sell", "auction", "bid", "buy", "search", "my", "mailbox", "stats", "profile",
            "transaction", "signshop", "sellinventory", "buyinventory", "stock", "balance", "pay", "admin",
            "finance", "bank", "loan", "lend", "credit", "debit", "lottery", "gamble", "team", "browse");

    private final AuroraPlusPlugin plugin;
    private final GuiManager gui;
    private final MarketService market;
    private final SqlDatabase database;
    private final EconomyProvider economy;
    private final MessageManager messages;
    private final FinanceCommand financeCommand;

    public MarketCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.gui = plugin.gui();
        this.market = plugin.market();
        this.database = plugin.db();
        this.economy = plugin.economy();
        this.messages = plugin.messages();
        this.financeCommand = new FinanceCommand(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sendHelp(sender);
                return true;
            }
            if (!has(player, "auroraplus.use")) {
                player.sendMessage(messages.prefixed("general.no-permission"));
                return true;
            }
            gui.openMain(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> sendHelp(sender);
            case "sell" -> handleSell(sender, args);
            case "auction" -> handleAuction(sender, args);
            case "bid" -> handleBid(sender, args);
            case "buy" -> handleBuy(sender, args);
            case "search" -> handleSearch(sender, args);
            case "browse", "list" -> handleBrowse(sender);
            case "my", "merchandise" -> handleMy(sender);
            case "mailbox" -> handleMailbox(sender, args);
            case "stats" -> handleStats(sender);
            case "profile", "merchant" -> handleProfile(sender, args);
            case "transaction", "transactions", "records" -> handleTransactions(sender, args);
            case "sellinventory", "sellall" -> handleSellInventory(sender, args);
            case "buyinventory" -> handleBuyInventory(sender, args);
            case "signshop", "sign" -> handleSignShop(sender);
            case "stock", "stocks", "股市" -> handleStock(sender, args);
            case "finance", "金融", "bank", "银行", "loan", "贷款", "lend", "借贷",
                 "credit", "信用卡", "debit", "储蓄卡", "lottery", "彩票",
                 "gamble", "赌博", "博彩", "team", "团队" -> financeCommand.handle(sender, sub, args);
            case "balance", "money" -> handleBalance(sender);
            case "pay" -> handlePay(sender, args);
            case "click" -> handleVirtualClick(sender, args);
            case "close" -> handleVirtualClose(sender);
            case "admin" -> handleAdmin(sender, args);
            default -> sender.sendMessage(messages.prefixed("general.unknown-subcommand"));
        }
        return true;
    }

    // ------------------------------------------------------------------

    /** 3D 页面点击回传（由界面插件内部调用，玩家手动敲也只影响自己的页面）。 */
    private void handleVirtualClick(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            return;
        }
        if (args.length < 2) {
            return;
        }
        int slot;
        try {
            slot = Integer.parseInt(args[1]);
        } catch (NumberFormatException exception) {
            return;
        }
        plugin.gui().virtualClick(player, slot);
    }

    private void handleVirtualClose(CommandSender sender) {
        if (sender instanceof Player player) {
            plugin.gui().virtualClose(player);
        }
    }

    private void handleSell(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.sell")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(messages.prefixed("sell.usage"));
            return;
        }
        double price;
        com.aurora.studio.plus.model.MoneyCurrency currency = plugin.economies().parseToken(
                args[1].replaceAll("[0-9.]", ""));
        try {
            price = Double.parseDouble(args[1].replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[1]));
            return;
        }
        Integer amount = null;
        if (args.length >= 3) {
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException ex) {
                player.sendMessage(messages.prefixed("general.invalid-number", "input", args[2]));
                return;
            }
        }

        MarketService.ListResult result = market.list(player, price, amount, currency.id());
        switch (result) {
            case SUCCESS -> {
            }
            case NO_ITEM -> player.sendMessage(messages.prefixed("sell.no-item"));
            case BLOCKED -> player.sendMessage(messages.prefixed("sell.blocked"));
            case DAMAGED -> player.sendMessage(messages.prefixed("sell.damaged"));
            case PRICE_RANGE -> player.sendMessage(messages.prefixed("sell.price-range",
                    "min", economy.format(plugin.configs().minPrice()),
                    "max", economy.format(plugin.configs().maxPrice())));
            case LIMIT_REACHED -> player.sendMessage(messages.prefixed("sell.too-many",
                    "limit", market.listingLimit(player)));
            case INVALID_AMOUNT -> player.sendMessage(messages.prefixed("sell.invalid-amount"));
            default -> player.sendMessage(messages.prefixed("general.database-error"));
        }
    }

    private void handleAuction(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.sell")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            gui.openAuction(player, 0);
            return;
        }
        double startPrice;
        try {
            startPrice = Double.parseDouble(args[1]);
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[1]));
            return;
        }
        Double buyout = null;
        if (args.length >= 3) {
            try {
                buyout = Double.parseDouble(args[2]);
            } catch (NumberFormatException ex) {
                player.sendMessage(messages.prefixed("general.invalid-number", "input", args[2]));
                return;
            }
        }

        MarketService.ListResult result = market.listAuction(player, startPrice, buyout);
        switch (result) {
            case SUCCESS -> {
            }
            case NO_ITEM -> player.sendMessage(messages.prefixed("sell.no-item"));
            case BLOCKED -> player.sendMessage(messages.prefixed("sell.blocked"));
            case DAMAGED -> player.sendMessage(messages.prefixed("sell.damaged"));
            case PRICE_RANGE -> player.sendMessage(messages.prefixed("auction.price-range",
                    "min", economy.format(plugin.configs().minPrice()),
                    "max", economy.format(plugin.configs().maxPrice())));
            case LIMIT_REACHED -> player.sendMessage(messages.prefixed("sell.too-many",
                    "limit", market.listingLimit(player)));
            default -> player.sendMessage(messages.prefixed("general.database-error"));
        }
    }

    private void handleBid(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(messages.prefixed("auction.bid-usage"));
            return;
        }
        long id;
        double amount;
        try {
            id = Long.parseLong(args[1]);
            amount = Double.parseDouble(args[2]);
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[1]));
            return;
        }

        MarketService.BidResult result = market.bid(player, id, amount);
        switch (result) {
            case SUCCESS -> {
            }
            case NOT_FOUND -> player.sendMessage(messages.prefixed("auction.gone"));
            case NOT_AUCTION -> player.sendMessage(messages.prefixed("auction.not-auction"));
            case OWN_LISTING -> player.sendMessage(messages.prefixed("buy.own"));
            default -> {
            }
        }
    }

    private void handleBuy(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.buy")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(messages.prefixed("buy.usage"));
            return;
        }
        long id;
        try {
            id = Long.parseLong(args[1]);
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[1]));
            return;
        }
        MarketService.PurchaseResult result = market.purchase(player, id);
        switch (result) {
            case SUCCESS -> {
            }
            case NOT_FOUND -> player.sendMessage(messages.prefixed("buy.gone"));
            case OWN_LISTING -> player.sendMessage(messages.prefixed("buy.own"));
            case INVENTORY_FULL -> player.sendMessage(messages.prefixed("buy.inventory-full"));
            default -> {
            }
        }
    }

    private void handleBrowse(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.use")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        gui.openBrowse(player, "ALL", "", 0);
    }

    private void handleSearch(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (args.length < 2) {
            gui.promptSearch(player);
            return;
        }
        String keyword = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
        gui.openBrowse(player, "ALL", keyword.toLowerCase(Locale.ROOT), 0);
    }

    private void handleMy(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        gui.openMyListings(player, 0);
    }

    private void handleMailbox(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (args.length >= 2 && args[1].equalsIgnoreCase("claim")) {
            int claimed = market.claimAll(player);
            player.sendMessage(messages.prefixed(claimed > 0 ? "mailbox.auto-claimed" : "mailbox.empty",
                    "count", claimed));
            return;
        }
        gui.openMailbox(player, 0);
    }

    private void handleStats(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        gui.openStats(player);
    }

    private void handleBalance(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        player.sendMessage(messages.prefixed("balance.self",
                "balance", economy.format(economy.balance(player.getUniqueId())),
                "currency", plugin.configs().currencyName()));
    }

    private void handlePay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!(economy instanceof InternalEconomy)) {
            player.sendMessage(messages.prefixed("pay.vault-managed"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(messages.prefixed("pay.usage"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage(messages.prefixed("pay.unknown-player", "player", args[1]));
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(args[2]);
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[2]));
            return;
        }
        if (amount <= 0.0D) {
            player.sendMessage(messages.prefixed("pay.invalid-amount"));
            return;
        }
        if (!economy.has(player.getUniqueId(), amount)) {
            player.sendMessage(messages.prefixed("pay.not-enough"));
            return;
        }
        if (!economy.withdraw(player.getUniqueId(), amount)) {
            player.sendMessage(messages.prefixed("pay.not-enough"));
            return;
        }
        economy.deposit(target.getUniqueId(), amount);
        player.sendMessage(messages.prefixed("pay.sent",
                "player", target.getName(), "amount", economy.format(amount)));
        target.sendMessage(messages.prefixed("pay.received",
                "player", player.getName(), "amount", economy.format(amount)));
    }


    // ------------------------------------------------------------------
    // 商家档案 / 交易记录 / 批量操作 / 牌子商店
    // ------------------------------------------------------------------

    private void handleProfile(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.use")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        org.bukkit.OfflinePlayer target = player;
        if (args.length >= 2) {
            target = Bukkit.getOfflinePlayer(args[1]);
        }
        gui.openProfile(player, target);
    }

    private void handleTransactions(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player) && args.length < 2) {
            sender.sendMessage(Text.color("&c控制台请使用 /market admin records <玩家>"));
            return;
        }
        java.util.UUID target;
        String name;
        if (args.length >= 2 && sender.hasPermission("auroraplus.admin")) {
            org.bukkit.OfflinePlayer offline = Bukkit.getOfflinePlayer(args[1]);
            target = offline.getUniqueId();
            name = args[1];
        } else if (sender instanceof Player player2) {
            target = player2.getUniqueId();
            name = player2.getName();
        } else {
            return;
        }
        java.util.List<com.aurora.studio.plus.model.MarketRecord> records = plugin.db().records(target, 0, 10);
        sender.sendMessage(Text.color("&8&l▬▬▬ &d&l" + name + " 的交易记录 &8&l▬▬▬"));
        for (String line : plugin.records().describe(records)) {
            sender.sendMessage(Text.color(line));
        }
        sender.sendMessage(Text.color("&7共 &e" + plugin.db().countRecords(target)
                + " &7条，使用 &e/market profile " + name + " &7查看完整档案。"));
    }

    private void handleSellInventory(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.sell")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Text.color("&e用法：&f/market sellinventory <单价> &7例：/market sellinventory 10$"));
            return;
        }
        com.aurora.studio.plus.model.MoneyCurrency currency = plugin.economies().parseToken(
                args[1].replaceAll("[0-9.]", ""));
        double unit;
        try {
            unit = Double.parseDouble(args[1].replaceAll("[^0-9.]", ""));
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("general.invalid-number", "input", args[1]));
            return;
        }
        if (unit < plugin.configs().minPrice()) {
            player.sendMessage(messages.prefixed("sell.price-range",
                    "min", plugin.economies().format(currency, plugin.configs().minPrice()),
                    "max", plugin.economies().format(currency, plugin.configs().maxPrice())));
            return;
        }
        int listed = market.sellInventory(player, unit, currency.id());
        player.sendMessage(messages.prefixed("sell.bulk-done", "count", listed,
                "price", plugin.economies().format(currency, unit)));
    }

    private void handleBuyInventory(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.buy")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Text.color("&e用法：&f/market buyinventory <玩家>"));
            return;
        }
        org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(messages.prefixed("buy.own"));
            return;
        }
        int bought = market.buyInventory(player, target.getUniqueId());
        player.sendMessage(messages.prefixed("buy.bulk-done", "count", bought, "player", args[1]));
    }

    private void handleSignShop(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        java.util.List<com.aurora.studio.plus.model.SignShop> shops = plugin.signShops().of(player);
        player.sendMessage(Text.color("&8&l▬▬▬ &b&l我的牌子商店 &8&l▬▬▬"));
        if (shops.isEmpty()) {
            player.sendMessage(Text.color("  &7暂无。手持物品，在牌子上写："));
            player.sendMessage(Text.color("  &f第一行 &e[市场] &f第二行 &e单价 &f第三行 &e数量"));
            return;
        }
        for (com.aurora.studio.plus.model.SignShop shop : shops) {
            player.sendMessage(Text.color("  &f&l▶ &6" + shop.itemName() + " &7x" + shop.amount()
                    + " &8| &e" + plugin.economies().format(shop.currencyType(), shop.price())
                    + " &8| &7" + shop.world() + " " + shop.x() + "," + shop.y() + "," + shop.z()
                    + (shop.active() ? " &a在售" : " &c售罄")));
        }
    }

    // ------------------------------------------------------------------
    // 股市
    // ------------------------------------------------------------------

    private void handleStock(CommandSender sender, String[] args) {
        if (!plugin.stocks().enabled()) {
            sender.sendMessage(messages.prefixed("stock.disabled"));
            return;
        }
        if (sender instanceof Player player && !has(player, "auroraplus.stock")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            if (sender instanceof Player player) {
                gui.openStocks(player, 0);
            } else {
                sender.sendMessage(Text.color("&e/market stock info <代码> | portfolio | admin ..."));
            }
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "buy" -> stockTrade(sender, args, true);
            case "sell" -> stockTrade(sender, args, false);
            case "info" -> stockInfo(sender, args);
            case "portfolio", "my", "holdings" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(messages.prefixed("general.player-only"));
                    return;
                }
                gui.openPortfolio(player, 0);
            }
            case "admin" -> stockAdmin(sender, args);
            default -> sender.sendMessage(messages.prefixed("general.unknown-subcommand"));
        }
    }

    private void stockTrade(CommandSender sender, String[] args, boolean buy) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("general.player-only"));
            return;
        }
        if (!has(player, "auroraplus.stock")) {
            player.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 4) {
            player.sendMessage(Text.color("&e用法：&f/market stock " + (buy ? "buy" : "sell")
                    + " <代码> <股数>"));
            return;
        }
        long shares;
        try {
            shares = Long.parseLong(args[3].replaceAll("[^0-9]", ""));
        } catch (NumberFormatException ex) {
            player.sendMessage(messages.prefixed("stock.invalid-amount"));
            return;
        }
        if (buy) {
            com.aurora.studio.plus.service.StockService.BuyResult result = plugin.stocks().buy(player, args[2], shares);
            switch (result) {
                case UNKNOWN -> player.sendMessage(messages.prefixed("stock.unknown", "code", args[2]));
                case DISABLED -> player.sendMessage(messages.prefixed("stock.disabled"));
                case INVALID_AMOUNT -> player.sendMessage(messages.prefixed("stock.invalid-amount"));
                default -> {
                }
            }
        } else {
            com.aurora.studio.plus.service.StockService.SellResult result = plugin.stocks().sell(player, args[2], shares);
            switch (result) {
                case UNKNOWN -> player.sendMessage(messages.prefixed("stock.unknown", "code", args[2]));
                case INVALID_AMOUNT -> player.sendMessage(messages.prefixed("stock.invalid-amount"));
                case NO_SHARES -> {
                    var holding = plugin.db().findHolding(player.getUniqueId(), args[2]);
                    player.sendMessage(messages.prefixed("stock.no-shares",
                            "shares", holding == null ? 0 : holding.shares()));
                }
                default -> {
                }
            }
        }
    }

    private void stockInfo(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.color("&e用法：&f/market stock info <代码>"));
            return;
        }
        com.aurora.studio.plus.model.Stock stock = plugin.stocks().get(args[2]);
        if (stock == null) {
            sender.sendMessage(messages.prefixed("stock.unknown", "code", args[2]));
            return;
        }
        String currency = plugin.economies().defaultCurrency().id();
        com.aurora.studio.plus.economy.EconomyProvider eco = plugin.economies().get(currency);
        sender.sendMessage(Text.color("&8&l▬▬▬ &6&l" + stock.symbol() + " &7" + stock.name() + " &8&l▬▬▬"));
        sender.sendMessage(Text.color("  &f&l▶ &6现价: &e" + eco.format(stock.price())
                + "  &f&l▶ &6涨跌: " + (stock.changePercent() >= 0 ? "&c+" : "&a")
                + String.format(Locale.ROOT, "%.2f", stock.changePercent()) + "%"));
        sender.sendMessage(Text.color("  &f&l▶ &6基准: &7" + eco.format(stock.basePrice())
                + "  &f&l▶ &6波动率: &7" + Math.round(stock.volatility() * 1000) / 10.0D + "%"));
        if (sender instanceof Player player) {
            com.aurora.studio.plus.model.StockHolding holding = plugin.db().findHolding(player.getUniqueId(), stock.symbol());
            if (holding != null) {
                sender.sendMessage(Text.color("  &f&l▶ &6持股: &e" + holding.shares() + " &7股"
                        + "  &f&l▶ &6均价: &e" + eco.format(holding.avgCost())));
            }
        }
        java.util.List<Double> history = plugin.stocks().history(stock.symbol(), 40);
        if (!history.isEmpty()) {
            sender.sendMessage(Text.color("  &f&l▶ &6走势: &b" + plugin.stocks().sparkline(history)));
        }
    }

    private void stockAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin")) {
            sender.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 3) {
            sender.sendMessage(Text.color("&e/market stock admin create <代码> <名称> <价格> [波动率] [漂移]"));
            sender.sendMessage(Text.color("&e/market stock admin delete <代码> | setprice <代码> <价格> | list"));
            return;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> {
                if (args.length < 6) {
                    sender.sendMessage(Text.color("&e用法：/market stock admin create <代码> <名称> <价格> [波动率] [漂移]"));
                    return;
                }
                double price;
                try {
                    price = Double.parseDouble(args[5]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(messages.prefixed("general.invalid-number", "input", args[5]));
                    return;
                }
                double volatility = 0.04D;
                double drift = 0.0D;
                try {
                    if (args.length > 6) {
                        volatility = Double.parseDouble(args[6]);
                    }
                    if (args.length > 7) {
                        drift = Double.parseDouble(args[7]);
                    }
                } catch (NumberFormatException ex) {
                    sender.sendMessage(messages.prefixed("general.invalid-number", "input", args[6]));
                    return;
                }
                if (plugin.stocks().create(args[3], args[4], price, volatility, drift)) {
                    sender.sendMessage(messages.prefixed("stock.created", "code", args[3].toUpperCase(Locale.ROOT)));
                } else {
                    sender.sendMessage(messages.prefixed("stock.exists", "code", args[3].toUpperCase(Locale.ROOT)));
                }
            }
            case "delete" -> {
                if (args.length < 4) {
                    sender.sendMessage(Text.color("&e用法：/market stock admin delete <代码>"));
                    return;
                }
                plugin.stocks().delete(args[3]);
                sender.sendMessage(messages.prefixed("stock.deleted", "code", args[3].toUpperCase(Locale.ROOT)));
            }
            case "setprice" -> {
                if (args.length < 5) {
                    sender.sendMessage(Text.color("&e用法：/market stock admin setprice <代码> <价格>"));
                    return;
                }
                double price;
                try {
                    price = Double.parseDouble(args[4]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(messages.prefixed("general.invalid-number", "input", args[4]));
                    return;
                }
                if (plugin.stocks().get(args[3]) == null) {
                    sender.sendMessage(messages.prefixed("stock.unknown", "code", args[3]));
                    return;
                }
                plugin.stocks().setPrice(args[3], price);
                sender.sendMessage(messages.prefixed("stock.price-set",
                        "code", args[3].toUpperCase(Locale.ROOT),
                        "price", plugin.economies().format(plugin.economies().defaultCurrency(), price)));
            }
            case "list" -> {
                java.util.List<com.aurora.studio.plus.model.Stock> stocks = plugin.stocks().all();
                if (stocks.isEmpty()) {
                    sender.sendMessage(messages.prefixed("stock.empty"));
                    return;
                }
                for (com.aurora.studio.plus.model.Stock stock : stocks) {
                    sender.sendMessage(Text.color("  &f&l▶ &e" + stock.symbol() + " &7" + stock.name()
                            + " &8| &f" + plugin.economies().format(
                            plugin.economies().defaultCurrency(), stock.price())));
                }
            }
            default -> sender.sendMessage(messages.prefixed("general.unknown-subcommand"));
        }
    }

    // ------------------------------------------------------------------
    // 管理命令
    // ------------------------------------------------------------------

    private void handleAdmin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin")) {
            sender.sendMessage(messages.prefixed("general.no-permission"));
            return;
        }
        if (args.length < 2) {
            sender.sendMessage(Text.color("&e/market admin reload|remove <编号>|balance <玩家> <set|give> <金额>|purge <天数>|info"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "records" -> {
                if (args.length < 3) {
                    sender.sendMessage(Text.color("&e/market admin records <玩家> [页码]"));
                    return;
                }
                org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);
                int page = 0;
                if (args.length >= 4) {
                    try {
                        page = Math.max(0, Integer.parseInt(args[3]) - 1);
                    } catch (NumberFormatException ignored) {
                    }
                }
                java.util.List<com.aurora.studio.plus.model.MarketRecord> records = plugin.db().records(target.getUniqueId(), page * 10, 10);
                sender.sendMessage(Text.color("&8&l▬▬▬ &d&l" + args[2] + " 的记录 &7第 " + (page + 1) + " 页 &8&l▬▬▬"));
                for (String line : plugin.records().describe(records)) {
                    sender.sendMessage(Text.color(line));
                }
            }
            case "reload" -> {
                plugin.reloadAll();
                sender.sendMessage(messages.prefixed("general.reload"));
            }
            case "remove" -> {
                if (args.length < 3) {
                    sender.sendMessage(Text.color("&c用法: /market admin remove <编号>"));
                    return;
                }
                long id;
                try {
                    id = Long.parseLong(args[2]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(messages.prefixed("general.invalid-number", "input", args[2]));
                    return;
                }
                Listing listing = database.findListing(id);
                if (listing == null) {
                    sender.sendMessage(messages.prefixed("cancel.gone"));
                    return;
                }
                if (!database.setStatus(id, Listing.Status.CANCELLED)) {
                    sender.sendMessage(messages.prefixed("cancel.gone"));
                    return;
                }
                ItemStack item = com.aurora.studio.plus.util.ItemSerializer.decode(listing.itemData());
                com.aurora.studio.plus.model.MailboxEntry entry = new com.aurora.studio.plus.model.MailboxEntry();
                entry.owner(listing.sellerUuid());
                entry.type(com.aurora.studio.plus.model.MailboxEntry.Type.ITEM);
                entry.payload(listing.itemData());
                entry.amount(listing.amount());
                entry.createdAt(System.currentTimeMillis());
                entry.note("管理员下架");
                database.insertMailbox(entry);
                sender.sendMessage(messages.prefixed("admin.removed", "id", id,
                        "item", item == null ? listing.itemName() : Items.displayName(item)));
            }
            case "balance" -> {
                if (!(economy instanceof InternalEconomy)) {
                    sender.sendMessage(messages.prefixed("admin.vault-balance"));
                    return;
                }
                if (args.length < 5) {
                    sender.sendMessage(Text.color("&c用法: /market admin balance <玩家> <set|give> <金额>"));
                    return;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[2]);
                if (target.getUniqueId() == null) {
                    sender.sendMessage(messages.prefixed("pay.unknown-player", "player", args[2]));
                    return;
                }
                double amount;
                try {
                    amount = Double.parseDouble(args[4]);
                } catch (NumberFormatException ex) {
                    sender.sendMessage(messages.prefixed("general.invalid-number", "input", args[4]));
                    return;
                }
                double current = economy.balance(target.getUniqueId());
                if (args[3].equalsIgnoreCase("set")) {
                    database.setBalance(target.getUniqueId(), amount);
                } else {
                    database.setBalance(target.getUniqueId(), current + amount);
                }
                sender.sendMessage(messages.prefixed("admin.balance-set",
                        "player", args[2],
                        "balance", economy.format(economy.balance(target.getUniqueId()))));
            }
            case "purge" -> {
                int days = 7;
                if (args.length >= 3) {
                    try {
                        days = Math.max(1, Integer.parseInt(args[2]));
                    } catch (NumberFormatException ignored) {
                    }
                }
                long before = System.currentTimeMillis() - days * 24L * 3600_000L;
                int removed = database.purgeHistory(before);
                sender.sendMessage(messages.prefixed("admin.purged", "count", removed, "days", days));
            }
            case "info" -> {
                sender.sendMessage(Text.color("&b&lAuroraMarket &7v" + plugin.getDescription().getVersion()));
                sender.sendMessage(Text.color("&7经济: &f" + economy.name()));
                sender.sendMessage(Text.color("&7数据库: &f" + plugin.getConfig().getString("database.type", "SQLITE")));
                sender.sendMessage(Text.color("&7在售: &f" + database.totalActive()
                        + " &7成交: &f" + database.totalSold()));
            }
            default -> sender.sendMessage(messages.prefixed("general.unknown-subcommand"));
        }
    }

    private void sendHelp(CommandSender sender) {
        java.util.List<String> lines = messages.list("help.lines");
        boolean hasStock = false;
        for (String line : lines) {
            sender.sendMessage(line);
            if (line.toLowerCase(Locale.ROOT).contains("market stock")) {
                hasStock = true;
            }
        }
        if (!hasStock) {
            sender.sendMessage(Text.color("&f/market stock &7- 打开股市 / 买卖股票"));
        }
    }

    private boolean has(Player player, String permission) {
        return player.hasPermission(permission) || player.hasPermission("auroraplus.admin");
    }

    // ------------------------------------------------------------------
    // Tab 补全
    // ------------------------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : SUB_COMMANDS) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    result.add(sub);
                }
            }
            return result;
        }
        if (args.length == 2) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "sell" -> result.add("<总价>");
                case "auction" -> result.add("<起拍价>");
                case "bid" -> result.add("<编号>");
                case "buy" -> result.add("<编号>");
                case "search" -> result.add("<关键词>");
                case "pay" -> Bukkit.getOnlinePlayers().forEach(p -> result.add(p.getName()));
                case "admin" -> result.addAll(Arrays.asList("reload", "remove", "balance", "purge", "info"));
                case "mailbox" -> result.add("claim");
                case "stock" -> result.addAll(Arrays.asList("buy", "sell", "info", "portfolio", "admin"));
                default -> {
                }
            }
        } else if (args.length == 3) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "sell" -> result.add("<数量>");
                case "auction" -> result.add("<一口价>");
                case "bid" -> result.add("<金额>");
                case "pay" -> result.add("<金额>");
                case "stock" -> {
                    String action = args[1].toLowerCase(Locale.ROOT);
                    if (action.equals("admin")) {
                        result.addAll(Arrays.asList("create", "delete", "setprice", "list"));
                    } else if (action.equals("buy") || action.equals("sell") || action.equals("info")) {
                        for (com.aurora.studio.plus.model.Stock stock : plugin.stocks().all()) {
                            result.add(stock.symbol());
                        }
                    }
                }
                case "admin" -> {
                    if (args[1].equalsIgnoreCase("balance")) {
                        Bukkit.getOnlinePlayers().forEach(p -> result.add(p.getName()));
                    }
                }
                default -> {
                }
            }
        } else if (args.length == 4 && args[0].equalsIgnoreCase("admin")
                && args[1].equalsIgnoreCase("balance")) {
            result.addAll(Arrays.asList("set", "give"));
        }
        return result;
    }
}
