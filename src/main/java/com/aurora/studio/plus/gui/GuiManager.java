package com.aurora.studio.plus.gui;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.config.ConfigManager;
import com.aurora.studio.plus.config.MessageManager;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.MarketCategory;
import com.aurora.studio.plus.model.MarketRecord;
import com.aurora.studio.plus.model.MoneyCurrency;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.model.SortMode;
import com.aurora.studio.plus.model.Stock;
import com.aurora.studio.plus.model.StockHolding;
import com.aurora.studio.plus.service.MarketService;
import com.aurora.studio.plus.service.StockService;
import com.aurora.studio.plus.util.ItemSerializer;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 界面层：统一使用「黑色边框 + 7x4 商品网格 + 底部功能条」的布局，
 * 商品信息以 ▶ 条目的形式展示，风格与原版全球市场保持一致。
 */
public final class GuiManager implements Listener {

    /** 商品网格：第 1-4 行、第 2-8 列，共 28 格。 */
    private static final int[] GRID_SLOTS = new int[28];
    private static final int PAGE_SIZE = GRID_SLOTS.length;
    private static final long SEARCH_TIMEOUT = 60_000L;
    private static final String SEPARATOR = "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 7; column++) {
                GRID_SLOTS[index++] = 10 + row * 9 + column;
            }
        }
    }

    private final AuroraPlusPlugin plugin;
    private final ConfigManager configs;
    private final MessageManager messages;
    private final SqlDatabase database;
    private final EconomyProvider economy;
    private final MarketService market;

    private final Map<UUID, SortMode> sortPreferences = new HashMap<>();
    private final Map<UUID, Long> pendingSearch = new java.util.concurrent.ConcurrentHashMap<>();

    private record PendingStock(String symbol, String side, long createdAt) {
    }

    private final Map<UUID, PendingStock> pendingStocks = new java.util.concurrent.ConcurrentHashMap<>();

    public GuiManager(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.configs = plugin.configs();
        this.messages = plugin.messages();
        this.database = plugin.db();
        this.economy = plugin.economy();
        this.market = plugin.market();
    }

    // ==================================================================
    // 主菜单
    // ==================================================================

    public void openMain(Player player) {
        if (plugin.openExternalMain(player)) {
            return;
        }
        MarketHolder holder = new MarketHolder(MarketHolder.View.MAIN);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l极光市场 &5&l| &9&l主菜单"));
        holder.inventory(inventory);
        frame(inventory);

        MarketService.Stats stats = market.stats(player);
        inventory.setItem(4, icon(Material.NETHER_STAR, "&b&l极光全球市场 &7v" + plugin.getDescription().getVersion(), List.of(
                SEPARATOR,
                "  &f&l▶ &6在售商品: &e" + stats.active() + " &7件",
                "  &f&l▶ &6历史成交: &e" + stats.sold() + " &7笔",
                "  &f&l▶ &6我的上架: &e" + stats.myListings() + "&7/&e" + stats.myLimit(),
                "  &f&l▶ &6待领邮件: &e" + stats.mailbox() + " &7封",
                "  &f&l▶ &6我的余额: &e" + economy.format(economy.balance(player.getUniqueId())),
                SEPARATOR)));

        MarketCategory[] categories = MarketCategory.values();
        int[] slots = {11, 12, 13, 14, 20, 21, 22, 23};
        for (int i = 0; i < categories.length && i < slots.length; i++) {
            MarketCategory category = categories[i];
            int count = database.count(category.name(), null, "MARKET");
            inventory.setItem(slots[i], icon(category.icon(), "&e&l" + category.displayName(), List.of(
                    SEPARATOR,
                    "  &f&l▶ &6分类简介: &f" + category.description(),
                    "  &f&l▶ &6在售数量: &e" + count + " &7件",
                    SEPARATOR,
                    "",
                    "&a点击进入该分类")));
        }

        inventory.setItem(45, icon(Material.HOPPER, "&b排序方式", List.of(
                SEPARATOR,
                "  &f&l▶ &6当前排序: &e" + sortOf(player).displayName(),
                SEPARATOR,
                "",
                "&a点击切换")));
        inventory.setItem(46, icon(Material.COMPASS, "&b搜索商品", List.of(
                SEPARATOR,
                "  &f&l▶ &6功能: &f按名称搜索全服商品",
                SEPARATOR,
                "",
                "&a点击开始搜索")));
        inventory.setItem(47, icon(Material.CHEST, "&b我的货架", List.of(
                SEPARATOR,
                "  &f&l▶ &6当前上架: &e" + stats.myListings() + "&7/&e" + stats.myLimit(),
                SEPARATOR,
                "",
                "&a点击打开")));
        inventory.setItem(48, icon(Material.GOLD_INGOT, "&6&l股市", List.of(
                SEPARATOR,
                "  &f&l▶ &6低买高卖，赚取差价",
                "  &f&l▶ &6手续费: &e" + Math.round(configs.stockFeeRate() * 100) + "%",
                SEPARATOR)));
        inventory.setItem(49, icon(Material.BELL, "&6&l拍卖行", List.of(
                SEPARATOR,
                "  &f&l▶ &6在售拍品: &e" + database.count(null, null, "AUCTION") + " &7件",
                "  &f&l▶ &6玩法: &f竞价交易，价高者得",
                SEPARATOR,
                "",
                "&a点击进入拍卖行")));
        inventory.setItem(50, icon(Material.EMERALD, "&a&l极光金融", List.of(
                SEPARATOR,
                "  &f&l▶ &6银行、贷款、信用卡、储蓄卡",
                "  &f&l▶ &6彩票与十种游戏币玩法",
                "  &f&l▶ &6储蓄余额: &e" + plugin.economy().format(plugin.finance().account(player).balance()),
                "  &f&l▶ &6信用分: &e" + plugin.finance().account(player).creditScore(),
                SEPARATOR)));
        inventory.setItem(51, icon(Material.ENDER_CHEST, "&b我的邮箱", List.of(
                SEPARATOR,
                "  &f&l▶ &6待领取: &e" + stats.mailbox() + " &7封",
                SEPARATOR,
                "",
                "&a点击打开")));
        inventory.setItem(52, icon(Material.WRITTEN_BOOK, "&b我的统计", List.of(
                SEPARATOR,
                "  &f&l▶ &6查看个人交易数据",
                SEPARATOR,
                "",
                "&a点击打开")));
        inventory.setItem(53, icon(Material.BARRIER, "&c关闭", List.of()));

        show(player, inventory, holder);
    }

    // ==================================================================
    // 跳蚤市场（一口价）
    // ==================================================================

    public void openBrowse(Player player, String category, String keyword, int page) {
        String safeCategory = category == null || category.isEmpty() ? "ALL" : category;
        String safeKeyword = keyword == null ? "" : keyword;
        SortMode sort = sortOf(player);

        int total = database.count(safeCategory, safeKeyword, "MARKET");
        int maxPage = Math.max(0, (total - 1) / PAGE_SIZE);
        int safePage = Math.min(Math.max(0, page), maxPage);
        List<Listing> listings = database.query(safeCategory, safeKeyword, "MARKET", sort.orderBy(),
                safePage * PAGE_SIZE, PAGE_SIZE);

        MarketHolder holder = new MarketHolder(MarketHolder.View.BROWSE)
                .category(safeCategory).keyword(safeKeyword).sort(sort)
                .page(safePage).listings(listings);

        Inventory inventory = Bukkit.createInventory(holder, 54, Text.color(
                "&8&l市场界面 &5&l| &9&l" + (safePage + 1) + "&7&l/&9&l" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        for (int i = 0; i < listings.size() && i < PAGE_SIZE; i++) {
            inventory.setItem(GRID_SLOTS[i], renderListing(listings.get(i), player));
        }

        inventory.setItem(4, icon(Material.PAPER, "&b" + titleOf(safeCategory, safeKeyword), List.of(
                SEPARATOR,
                "  &f&l▶ &6分类: &f" + MarketCategory.byName(safeCategory).displayName(),
                "  &f&l▶ &6关键词: &f" + (safeKeyword.isEmpty() ? "无" : safeKeyword),
                "  &f&l▶ &6商品数量: &e" + total + " &7件",
                "  &f&l▶ &6排序方式: &e" + sort.displayName(),
                SEPARATOR)));

        bottomBar(inventory, safePage, maxPage);
        inventory.setItem(50, icon(Material.EMERALD, "&a&l极光金融", List.of(
                SEPARATOR,
                "  &f&l▶ &6银行、贷款、信用卡、储蓄卡",
                "  &f&l▶ &6彩票与十种游戏币玩法",
                "  &f&l▶ &6储蓄余额: &e" + plugin.economy().format(plugin.finance().account(player).balance()),
                "  &f&l▶ &6信用分: &e" + plugin.finance().account(player).creditScore(),
                SEPARATOR)));
        inventory.setItem(51, icon(Material.ENDER_CHEST, "&b我的邮箱", List.of(
                SEPARATOR,
                "  &f&l▶ &6待领取: &e" + market.mailboxCount(player) + " &7封",
                SEPARATOR)));
        inventory.setItem(52, icon(Material.HOPPER, "&b排序: &e" + sort.displayName(), List.of(
                SEPARATOR,
                "  &f&l▶ &6点击切换排序方式",
                SEPARATOR)));
        show(player, inventory, holder);
    }

    // ==================================================================
    // 商品详情
    // ==================================================================

    public void openDetail(Player player, Listing listing, MarketHolder context) {
        MarketHolder holder = new MarketHolder(MarketHolder.View.DETAIL)
                .listingId(listing.id())
                .category(context.category())
                .keyword(context.keyword())
                .page(context.page())
                .sort(context.sort());

        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l商品详情"));
        holder.inventory(inventory);
        frame(inventory);

        ItemStack display = ItemSerializer.decode(listing.itemData());
        if (display == null) {
            display = icon(Material.BARRIER, "&c数据损坏", List.of());
        } else {
            display.setAmount(listing.amount());
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add(SEPARATOR);
                lore.add(Text.color("  &f&l▶ &6商品类型: &f" + listing.category().displayName()));
                lore.add(Text.color("  &f&l▶ &6商家名称: &a" + listing.sellerName()));
                lore.add(Text.color("  &f&l▶ &6商品售价: &e" + plugin.economies().format(listing.currencyType(), listing.price())));
                lore.add(Text.color("  &f&l▶ &6单个售价: &e" + plugin.economies().format(listing.currencyType(), listing.unitPrice())));
                lore.add(Text.color("  &f&l▶ &6商品数量: &e" + listing.amount() + " &7个"));
                lore.add(Text.color("  &f&l▶ &6上市时间: &3" + TimeUtil.dateTime(listing.listedAt())));
                lore.add(Text.color("  &f&l▶ &6剩余时间: &d" + TimeUtil.duration(listing.remaining())));
                lore.add(Text.color(SEPARATOR));
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
        }
        inventory.setItem(13, display);

        MarketService.Payment payment = market.payment(listing.price());
        EconomyProvider detailEco = plugin.economies().get(listing.currencyType());
        boolean affordable = detailEco.has(player.getUniqueId(), payment.buyerPays());
        inventory.setItem(11, icon(affordable ? Material.EMERALD : Material.RED_STAINED_GLASS_PANE,
                affordable ? "&a&l确认购买" : "&c&l余额不足", List.of(
                        SEPARATOR,
                        "  &f&l▶ &6你需支付: &e" + detailEco.format(payment.buyerPays()),
                        "  &f&l▶ &6卖家实收: &e" + detailEco.format(payment.sellerGets()),
                        "  &f&l▶ &6我的余额: &e" + detailEco.format(detailEco.balance(player.getUniqueId())),
                        "  &f&l▶ &6交易税率: &e" + Math.round(configs.taxRate() * 100) + "%",
                        SEPARATOR,
                        "",
                        affordable ? "&a点击购买这件商品！" : "&c你没有足够的余额！")));
        inventory.setItem(15, icon(Material.ARROW, "&c返回列表", List.of()));

        show(player, inventory, holder);
    }

    // ==================================================================
    // 拍卖行
    // ==================================================================

    public void openAuction(Player player, int page) {
        SortMode sort = sortOf(player);
        int total = database.count(null, null, "AUCTION");
        int maxPage = Math.max(0, (total - 1) / PAGE_SIZE);
        int safePage = Math.min(Math.max(0, page), maxPage);
        List<Listing> listings = database.query(null, null, "AUCTION", sort.orderBy(),
                safePage * PAGE_SIZE, PAGE_SIZE);

        MarketHolder holder = new MarketHolder(MarketHolder.View.AUCTION)
                .page(safePage).sort(sort).listings(listings);

        Inventory inventory = Bukkit.createInventory(holder, 54, Text.color(
                "&8&l拍卖行 &5&l| &9&l" + (safePage + 1) + "&7&l/&9&l" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        for (int i = 0; i < listings.size() && i < PAGE_SIZE; i++) {
            inventory.setItem(GRID_SLOTS[i], renderAuctionListing(listings.get(i), player));
        }

        inventory.setItem(4, icon(Material.BELL, "&6&l拍卖行", List.of(
                SEPARATOR,
                "  &f&l▶ &6在售拍品: &e" + total + " &7件",
                "  &f&l▶ &6玩法: &f价高者得，被超越自动退款",
                "  &f&l▶ &6排序方式: &e" + sort.displayName(),
                SEPARATOR)));

        bottomBar(inventory, safePage, maxPage);
        inventory.setItem(51, icon(Material.CHEST, "&b跳蚤市场", List.of(
                SEPARATOR,
                "  &f&l▶ &6一口价商品区",
                SEPARATOR,
                "",
                "&a点击前往")));
        inventory.setItem(52, icon(Material.HOPPER, "&b排序: &e" + sort.displayName(), List.of(
                SEPARATOR,
                "  &f&l▶ &6点击切换排序方式",
                SEPARATOR)));
        show(player, inventory, holder);
    }

    public void openAuctionDetail(Player player, Listing listing, int page) {
        MarketHolder holder = new MarketHolder(MarketHolder.View.AUCTION_DETAIL)
                .listingId(listing.id()).page(page).listings(List.of(listing));

        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l拍卖详情"));
        holder.inventory(inventory);
        frame(inventory);

        ItemStack display = ItemSerializer.decode(listing.itemData());
        if (display == null) {
            display = icon(Material.BARRIER, "&c数据损坏", List.of());
        } else {
            display.setAmount(listing.amount());
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add(SEPARATOR);
                lore.add(Text.color("  &f&l▶ &6商品类型: &f" + listing.category().displayName()));
                lore.add(Text.color("  &f&l▶ &6商家名称: &a" + listing.sellerName()));
                lore.add(Text.color("  &f&l▶ &6起拍价格: &e" + plugin.economies().format(listing.currencyType(), listing.price())));
                lore.add(Text.color("  &f&l▶ &6当前价格: &e" + plugin.economies().format(listing.currencyType(), listing.currentPrice())));
                if (listing.hasBidder()) {
                    lore.add(Text.color("  &f&l▶ &6当前领先: &a" + listing.bidderName()));
                }
                if (listing.buyout() > 0) {
                    lore.add(Text.color("  &f&l▶ &6一口价格: &e" + plugin.economies().format(listing.currencyType(), listing.buyout())));
                }
                lore.add(Text.color("  &f&l▶ &6剩余时间: &d" + TimeUtil.duration(listing.remaining())));
                lore.add(Text.color(SEPARATOR));
                meta.setLore(lore);
                display.setItemMeta(meta);
            }
        }
        inventory.setItem(13, display);

        double min = market.minNextBid(listing);
        EconomyProvider auctionEco = plugin.economies().get(listing.currencyType());
        inventory.setItem(10, icon(Material.EMERALD, "&a&l出价 &7(&e" + auctionEco.format(min) + "&7)", List.of(
                SEPARATOR,
                "  &f&l▶ &6最低出价: &e" + auctionEco.format(min),
                "  &f&l▶ &6我的余额: &e" + auctionEco.format(auctionEco.balance(player.getUniqueId())),
                SEPARATOR,
                "",
                "&7出价金额会被暂时冻结，",
                "&7被超越后自动退回邮箱。",
                "",
                "&a点击以最低价出价")));

        if (listing.buyout() > 0) {
            inventory.setItem(11, icon(Material.GOLD_BLOCK, "&6&l一口价买下", List.of(
                    SEPARATOR,
                    "  &f&l▶ &6价格: &e" + plugin.economies().format(listing.currencyType(), listing.buyout()),
                    SEPARATOR,
                    "",
                    "&7立刻结束拍卖并拿到商品",
                    "",
                    "&a点击购买")));
        }
        inventory.setItem(15, icon(Material.ARROW, "&c返回拍卖行", List.of()));

        show(player, inventory, holder);
    }

    // ==================================================================
    // 我的货架
    // ==================================================================

    public void openMyListings(Player player, int page) {
        int total = database.countBySeller(player.getUniqueId());
        int maxPage = Math.max(0, (total - 1) / PAGE_SIZE);
        int safePage = Math.min(Math.max(0, page), maxPage);
        List<Listing> listings = database.bySeller(player.getUniqueId(), safePage * PAGE_SIZE, PAGE_SIZE);

        MarketHolder holder = new MarketHolder(MarketHolder.View.MY_LISTINGS)
                .page(safePage).listings(listings);

        Inventory inventory = Bukkit.createInventory(holder, 54, Text.color(
                "&8&l我的货架 &5&l| &9&l" + (safePage + 1) + "&7&l/&9&l" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        for (int i = 0; i < listings.size() && i < PAGE_SIZE; i++) {
            Listing listing = listings.get(i);
            ItemStack item = ItemSerializer.decode(listing.itemData());
            if (item == null) {
                inventory.setItem(GRID_SLOTS[i], icon(Material.BARRIER, "&c数据损坏 #" + listing.id(), List.of()));
                continue;
            }
            item.setAmount(listing.amount());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                lore.add(SEPARATOR);
                lore.add(Text.color("  &f&l▶ &6商品类型: &f" + listing.category().displayName()));
                lore.add(Text.color("  &f&l▶ &6交易方式: &f" + (listing.isAuction() ? "拍卖" : "一口价")));
                lore.add(Text.color("  &f&l▶ &6商品售价: &e" + plugin.economies().format(listing.currencyType(), listing.price())));
                if (listing.isAuction() && listing.hasBidder()) {
                    lore.add(Text.color("  &f&l▶ &6当前领先: &a" + listing.bidderName()
                            + " &7(" + plugin.economies().format(listing.currencyType(), listing.bid()) + ")"));
                }
                lore.add(Text.color("  &f&l▶ &6剩余时间: &d" + TimeUtil.duration(listing.remaining())));
                lore.add(Text.color("  &f&l▶ &6商品编号: &8#" + listing.id()));
                lore.add(Text.color(SEPARATOR));
                lore.add("");
                lore.add(Text.color("&c点击下架（物品进入邮箱）"));
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inventory.setItem(GRID_SLOTS[i], item);
        }

        inventory.setItem(4, icon(Material.CHEST, "&b&l我的货架", List.of(
                SEPARATOR,
                "  &f&l▶ &6上架数量: &e" + total + "&7/&e" + market.listingLimit(player),
                SEPARATOR)));

        bottomBar(inventory, safePage, maxPage);
        inventory.setItem(50, icon(Material.EMERALD, "&a&l极光金融", List.of(
                SEPARATOR,
                "  &f&l▶ &6银行、贷款、信用卡、储蓄卡",
                "  &f&l▶ &6彩票与十种游戏币玩法",
                "  &f&l▶ &6储蓄余额: &e" + plugin.economy().format(plugin.finance().account(player).balance()),
                "  &f&l▶ &6信用分: &e" + plugin.finance().account(player).creditScore(),
                SEPARATOR)));
        inventory.setItem(51, icon(Material.ENDER_CHEST, "&b我的邮箱", List.of(
                SEPARATOR,
                "  &f&l▶ &6待领取: &e" + market.mailboxCount(player) + " &7封",
                SEPARATOR)));
        show(player, inventory, holder);
    }

    // ==================================================================
    // 邮箱
    // ==================================================================

    public void openMailbox(Player player, int page) {
        int total = market.mailboxCount(player);
        int maxPage = Math.max(0, (total - 1) / PAGE_SIZE);
        int safePage = Math.min(Math.max(0, page), maxPage);
        List<MailboxEntry> entries = database.mailbox(player.getUniqueId(), safePage * PAGE_SIZE, PAGE_SIZE);

        MarketHolder holder = new MarketHolder(MarketHolder.View.MAILBOX)
                .page(safePage).mailbox(entries);

        Inventory inventory = Bukkit.createInventory(holder, 54, Text.color(
                "&8&l我的邮箱 &5&l| &9&l" + (safePage + 1) + "&7&l/&9&l" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        for (int i = 0; i < entries.size() && i < PAGE_SIZE; i++) {
            MailboxEntry entry = entries.get(i);
            if (entry.type() == MailboxEntry.Type.MONEY) {
                inventory.setItem(GRID_SLOTS[i], icon(Material.GOLD_INGOT, "&6&l售出货款", List.of(
                        SEPARATOR,
                        "  &f&l▶ &6金额: &e" + plugin.economies().get(
                        MoneyCurrency.byId(entry.currency())).format(entry.amount()),
                        "  &f&l▶ &6备注: &f" + entry.note(),
                        "  &f&l▶ &6时间: &3" + TimeUtil.dateTime(entry.createdAt()),
                        SEPARATOR,
                        "",
                        "&a点击领取")));
            } else {
                ItemStack item = ItemSerializer.decode(entry.payload());
                if (item == null) {
                    inventory.setItem(GRID_SLOTS[i], icon(Material.BARRIER, "&c数据损坏", List.of()));
                    continue;
                }
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                    lore.add(SEPARATOR);
                    lore.add(Text.color("  &f&l▶ &6备注: &f" + entry.note()));
                    lore.add(Text.color("  &f&l▶ &6时间: &3" + TimeUtil.dateTime(entry.createdAt())));
                    lore.add(Text.color(SEPARATOR));
                    lore.add("");
                    lore.add(Text.color("&a点击领取"));
                    meta.setLore(lore);
                    item.setItemMeta(meta);
                }
                inventory.setItem(GRID_SLOTS[i], item);
            }
        }

        inventory.setItem(4, icon(Material.ENDER_CHEST, "&b&l我的邮箱", List.of(
                SEPARATOR,
                "  &f&l▶ &6待领取: &e" + total + " &7封",
                SEPARATOR)));

        bottomBar(inventory, safePage, maxPage);
        inventory.setItem(51, icon(Material.HOPPER, "&b&l一键领取", List.of(
                SEPARATOR,
                "  &f&l▶ &6领取所有可放入背包的邮件",
                SEPARATOR,
                "",
                "&a点击领取")));
        show(player, inventory, holder);
    }

    // ==================================================================
    // 统计
    // ==================================================================

    public void openStats(Player player) {
        MarketHolder holder = new MarketHolder(MarketHolder.View.STATS);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l我的统计"));
        holder.inventory(inventory);
        frame(inventory);

        MarketService.Stats stats = market.stats(player);
        List<String> statsLore = new ArrayList<>();
        statsLore.add(SEPARATOR);
        statsLore.add("  &f&l▶ &6玩家名称: &a" + player.getName());
        statsLore.add("  &f&l▶ &6我的余额: &e" + economy.format(economy.balance(player.getUniqueId())));
        statsLore.add(SEPARATOR);
        statsLore.add("  &f&l▶ &6当前上架: &e" + stats.myListings() + "&7/&e" + stats.myLimit());
        statsLore.add("  &f&l▶ &6售出总额:");
        for (Map.Entry<String, Double> entry : stats.revenueByCurrency().entrySet()) {
            statsLore.add("    &7- &e" + plugin.economies().get(MoneyCurrency.byId(entry.getKey()))
                    .format(entry.getValue()));
        }
        if (stats.revenueByCurrency().isEmpty()) {
            statsLore.add("    &7- &7暂无");
        }
        statsLore.add("  &f&l▶ &6购买总额:");
        for (Map.Entry<String, Double> entry : stats.spentByCurrency().entrySet()) {
            statsLore.add("    &7- &e" + plugin.economies().get(MoneyCurrency.byId(entry.getKey()))
                    .format(entry.getValue()));
        }
        if (stats.spentByCurrency().isEmpty()) {
            statsLore.add("    &7- &7暂无");
        }
        statsLore.add("  &f&l▶ &6待领邮件: &e" + stats.mailbox() + " &7封");
        statsLore.add(SEPARATOR);
        statsLore.add("  &f&l▶ &6全服在售: &e" + stats.active() + " &7件");
        statsLore.add("  &f&l▶ &6全服成交: &e" + stats.sold() + " &7笔");
        statsLore.add(SEPARATOR);
        inventory.setItem(13, icon(Material.WRITTEN_BOOK, "&b&l我的交易统计", statsLore));
        inventory.setItem(22, icon(Material.ARROW, "&c返回主菜单", List.of()));

        show(player, inventory, holder);
    }

    // ==================================================================
    // 3D 页面出口
    // ==================================================================

    private final java.util.Map<java.util.UUID, MarketHolder> virtualPages = new java.util.concurrent.ConcurrentHashMap<>();

    /** 统一出口：有外部界面插件就把这页画成 3D 展示墙，否则正常开箱子。 */
    private void show(Player player, Inventory inventory, MarketHolder holder) {
        try {
            holder.inventory(inventory);
            if (plugin.renderExternalPage(player, titleOf(holder), inventory)) {
                virtualPages.put(player.getUniqueId(), holder);
                return;
            }
        } catch (Throwable throwable) {
            plugin.getLogger().fine("3D 页面渲染失败，回退箱子界面：" + throwable.getMessage());
        }
        virtualPages.remove(player.getUniqueId());
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    /** 3D 页面的标题（也用于区分页面）。 */
    private String titleOf(MarketHolder holder) {
        return switch (holder.view()) {
            case MAIN -> "全球市场";
            case BROWSE -> "商品列表 · " + holder.category();
            case DETAIL -> "商品详情";
            case AUCTION -> "拍卖行";
            case AUCTION_DETAIL -> "拍卖详情";
            case MY_LISTINGS -> "我的上架";
            case MAILBOX -> "邮箱";
            case STATS -> "交易统计";
            case PROFILE -> "商人资料";
            case RECORDS -> "交易记录";
            case STOCKS -> "股市行情";
            case STOCK_DETAIL -> "股票详情";
            case STOCK_PORTFOLIO -> "我的持仓";
        };
    }

    /** 3D 页面上点了第 slot 格：走和箱子里完全一样的逻辑。 */
    public boolean virtualClick(Player player, int slot) {
        MarketHolder holder = virtualPages.get(player.getUniqueId());
        if (holder == null) {
            return false;
        }
        switch (holder.view()) {
            case MAIN -> handleMain(player, slot);
            case BROWSE -> handleBrowse(player, holder, slot);
            case DETAIL -> handleDetail(player, holder, slot);
            case AUCTION -> handleAuction(player, holder, slot);
            case AUCTION_DETAIL -> handleAuctionDetail(player, holder, slot);
            case MY_LISTINGS -> handleMyListings(player, holder, slot);
            case MAILBOX -> handleMailbox(player, holder, slot);
            case STATS -> {
                if (slot == 22) {
                    openMain(player);
                }
            }
            case PROFILE -> handleProfile(player, holder, slot);
            case RECORDS -> handleRecords(player, holder, slot);
            case STOCKS -> handleStocks(player, holder, slot);
            case STOCK_DETAIL -> handleStockDetail(player, holder, slot);
            case STOCK_PORTFOLIO -> handlePortfolio(player, holder, slot);
            default -> {
            }
        }
        return true;
    }

    /** 关闭 3D 页面：清实体、清状态。 */
    public void virtualClose(Player player) {
        virtualPages.remove(player.getUniqueId());
        plugin.closeExternalPage(player);
    }

    // ==================================================================
    // 事件
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof MarketHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(top)) {
            return;
        }
        int slot = event.getRawSlot();
        switch (holder.view()) {
            case MAIN -> handleMain(player, slot);
            case BROWSE -> handleBrowse(player, holder, slot);
            case DETAIL -> handleDetail(player, holder, slot);
            case AUCTION -> handleAuction(player, holder, slot);
            case AUCTION_DETAIL -> handleAuctionDetail(player, holder, slot);
            case MY_LISTINGS -> handleMyListings(player, holder, slot);
            case MAILBOX -> handleMailbox(player, holder, slot);
            case STATS -> {
                if (slot == 22) {
                    openMain(player);
                }
            }
            case PROFILE -> handleProfile(player, holder, slot);
            case RECORDS -> handleRecords(player, holder, slot);
            case STOCKS -> handleStocks(player, holder, slot);
            case STOCK_DETAIL -> handleStockDetail(player, holder, slot);
            case STOCK_PORTFOLIO -> handlePortfolio(player, holder, slot);
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MarketHolder) {
            event.setCancelled(true);
        }
    }

    private void handleMain(Player player, int slot) {
        int[] slots = {11, 12, 13, 14, 20, 21, 22, 23};
        for (int i = 0; i < slots.length; i++) {
            if (slot == slots[i]) {
                openBrowse(player, MarketCategory.values()[i].name(), "", 0);
                return;
            }
        }
        switch (slot) {
            case 45 -> {
                toggleSort(player);
                openMain(player);
            }
            case 46 -> promptSearch(player);
            case 47 -> openMyListings(player, 0);
            case 48 -> openStocks(player, 0);
            case 49 -> openAuction(player, 0);
            case 50 -> plugin.financeGui().openHub(player);
            case 51 -> openMailbox(player, 0);
            case 52 -> openStats(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleBrowse(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            if (index < holder.listings().size()) {
                openDetail(player, holder.listings().get(index), holder);
            }
            return;
        }
        if (bottomBarClick(player, slot, holder.page())) {
            return;
        }
        switch (slot) {
            case 52 -> {
                toggleSort(player);
                openBrowse(player, holder.category(), holder.keyword(), holder.page());
            }
            default -> {
            }
        }
    }

    private void handleDetail(Player player, MarketHolder holder, int slot) {
        if (slot == 15) {
            openBrowse(player, holder.category(), holder.keyword(), holder.page());
            return;
        }
        if (slot != 11) {
            return;
        }
        MarketService.PurchaseResult result = market.purchase(player, holder.listingId());
        switch (result) {
            case SUCCESS -> openBrowse(player, holder.category(), holder.keyword(), holder.page());
            case NOT_FOUND -> {
                player.sendMessage(messages.prefixed("buy.gone"));
                openBrowse(player, holder.category(), holder.keyword(), holder.page());
            }
            case OWN_LISTING -> player.sendMessage(messages.prefixed("buy.own"));
            case INVENTORY_FULL -> player.sendMessage(messages.prefixed("buy.inventory-full"));
            default -> {
            }
        }
    }

    private void handleAuction(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            if (index < holder.listings().size()) {
                openAuctionDetail(player, holder.listings().get(index), holder.page());
            }
            return;
        }
        if (bottomBarClick(player, slot, holder.page())) {
            return;
        }
        switch (slot) {
            case 51 -> openBrowse(player, "ALL", "", 0);
            case 52 -> {
                toggleSort(player);
                openAuction(player, holder.page());
            }
            default -> {
            }
        }
    }

    private void handleAuctionDetail(Player player, MarketHolder holder, int slot) {
        if (slot == 15) {
            openAuction(player, holder.page());
            return;
        }
        if (holder.listings().isEmpty()) {
            openAuction(player, holder.page());
            return;
        }
        Listing listing = holder.listings().get(0);

        if (slot == 10) {
            MarketService.BidResult result = market.bid(player, listing.id(), market.minNextBid(listing));
            if (result == MarketService.BidResult.OWN_LISTING) {
                player.sendMessage(messages.prefixed("buy.own"));
                return;
            }
            Listing fresh = database.findListing(listing.id());
            if (result == MarketService.BidResult.NOT_FOUND || fresh == null || !fresh.isActive()) {
                player.sendMessage(messages.prefixed("auction.gone"));
                openAuction(player, holder.page());
                return;
            }
            openAuctionDetail(player, fresh, holder.page());
            return;
        }

        if (slot == 11 && listing.buyout() > 0) {
            MarketService.PurchaseResult result = market.buyout(player, listing.id());
            switch (result) {
                case SUCCESS -> openAuction(player, holder.page());
                case NOT_FOUND -> {
                    player.sendMessage(messages.prefixed("auction.gone"));
                    openAuction(player, holder.page());
                }
                case OWN_LISTING -> player.sendMessage(messages.prefixed("buy.own"));
                case INVENTORY_FULL -> player.sendMessage(messages.prefixed("buy.inventory-full"));
                default -> {
                }
            }
        }
    }

    private void handleMyListings(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            if (index < holder.listings().size()) {
                Listing listing = holder.listings().get(index);
                MarketService.CancelResult result = market.cancel(player, listing.id());
                if (result == MarketService.CancelResult.SUCCESS) {
                    openMyListings(player, holder.page());
                } else if (result == MarketService.CancelResult.NOT_YOURS) {
                    player.sendMessage(messages.prefixed("cancel.not-yours"));
                } else {
                    player.sendMessage(messages.prefixed("cancel.gone"));
                }
            }
            return;
        }
        if (bottomBarClick(player, slot, holder.page())) {
            return;
        }
        if (slot == 51) {
            openMailbox(player, 0);
        }
    }

    private void handleMailbox(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            if (index < holder.mailbox().size()) {
                MailboxEntry entry = holder.mailbox().get(index);
                MarketService.ClaimResult result = market.claim(player, entry.id());
                if (result == MarketService.ClaimResult.INVENTORY_FULL) {
                    player.sendMessage(messages.prefixed("mailbox.item-full"));
                    return;
                }
                if (result == MarketService.ClaimResult.NOT_FOUND) {
                    player.sendMessage(messages.prefixed("mailbox.empty"));
                }
                openMailbox(player, holder.page());
            }
            return;
        }
        if (bottomBarClick(player, slot, holder.page())) {
            return;
        }
        if (slot == 51) {
            int claimed = market.claimAll(player);
            if (claimed == 0) {
                player.sendMessage(messages.prefixed("mailbox.empty"));
            }
            openMailbox(player, holder.page());
        }
    }

    /** 底部功能条：上一页 / 翻页信息 / 下一页 / 返回 / 关闭。返回 true 表示已处理。 */
    private boolean bottomBarClick(Player player, int slot, int page) {
        switch (slot) {
            case 45 -> {
                refreshPage(player, page - 1);
                return true;
            }
            case 50 -> {
                refreshPage(player, page + 1);
                return true;
            }
            case 48 -> {
                openMain(player);
                return true;
            }
            case 46 -> {
                promptSearch(player);
                return true;
            }
            case 47 -> {
                openMyListings(player, 0);
                return true;
            }
            case 53 -> {
                player.closeInventory();
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /** 底部翻页时按当前界面类型重建。 */
    private void refreshPage(Player player, int page) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof MarketHolder holder) {
            switch (holder.view()) {
                case BROWSE -> openBrowse(player, holder.category(), holder.keyword(), page);
                case AUCTION -> openAuction(player, page);
                case MY_LISTINGS -> openMyListings(player, page);
                case MAILBOX -> openMailbox(player, page);
                default -> {
                }
            }
        }
    }

    // ==================================================================
    // 搜索输入
    // ==================================================================

    public void promptSearch(Player player) {
        pendingSearch.put(player.getUniqueId(), System.currentTimeMillis());
        player.closeInventory();
        player.sendMessage(messages.prefixed("search.prompt"));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        if (event.isCancelled()) {
            return;
        }
        UUID uuid = event.getPlayer().getUniqueId();
        PendingStock pendingStock = pendingStocks.remove(uuid);
        if (pendingStock != null) {
            event.setCancelled(true);
            Player chatPlayer = event.getPlayer();
            if (System.currentTimeMillis() - pendingStock.createdAt() > SEARCH_TIMEOUT) {
                Bukkit.getScheduler().runTask(plugin, () ->
                        chatPlayer.sendMessage(messages.prefixed("stock.timeout")));
                return;
            }
            String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player player = chatPlayer;
                if (text.isEmpty() || text.equalsIgnoreCase("cancel")) {
                    player.sendMessage(messages.prefixed("stock.cancelled"));
                    openStockDetail(player, pendingStock.symbol(), 0);
                    return;
                }
                long shares;
                try {
                    shares = Long.parseLong(text.replaceAll("[^0-9]", ""));
                } catch (NumberFormatException ex) {
                    player.sendMessage(messages.prefixed("stock.invalid-amount"));
                    openStockDetail(player, pendingStock.symbol(), 0);
                    return;
                }
                if ("buy".equals(pendingStock.side())) {
                    StockService.BuyResult result = plugin.stocks().buy(player, pendingStock.symbol(), shares);
                    switch (result) {
                        case UNKNOWN -> player.sendMessage(messages.prefixed("stock.unknown",
                                "code", pendingStock.symbol()));
                        case DISABLED -> player.sendMessage(messages.prefixed("stock.disabled"));
                        case INVALID_AMOUNT -> player.sendMessage(messages.prefixed("stock.invalid-amount"));
                        default -> {
                        }
                    }
                } else {
                    StockService.SellResult result = plugin.stocks().sell(player, pendingStock.symbol(), shares);
                    if (result == StockService.SellResult.NO_SHARES) {
                        StockHolding holding = database.findHolding(player.getUniqueId(), pendingStock.symbol());
                        player.sendMessage(messages.prefixed("stock.no-shares",
                                "shares", holding == null ? 0 : holding.shares()));
                    } else if (result == StockService.SellResult.INVALID_AMOUNT) {
                        player.sendMessage(messages.prefixed("stock.invalid-amount"));
                    } else if (result == StockService.SellResult.UNKNOWN) {
                        player.sendMessage(messages.prefixed("stock.unknown", "code", pendingStock.symbol()));
                    }
                }
                openStockDetail(player, pendingStock.symbol(), 0);
            });
            return;
        }

        Long start = pendingSearch.remove(uuid);
        if (start == null) {
            return;
        }
        event.setCancelled(true);
        if (System.currentTimeMillis() - start > SEARCH_TIMEOUT) {
            Bukkit.getScheduler().runTask(plugin, () ->
                    event.getPlayer().sendMessage(messages.prefixed("search.timeout")));
            return;
        }
        String input = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = event.getPlayer();
            if (input.isEmpty() || input.equalsIgnoreCase("cancel")) {
                player.sendMessage(messages.prefixed("search.cancelled"));
                return;
            }
            openBrowse(player, "ALL", input.toLowerCase(Locale.ROOT), 0);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingSearch.remove(event.getPlayer().getUniqueId());
        pendingStocks.remove(event.getPlayer().getUniqueId());
    }

    // ==================================================================
    // 工具
    // ==================================================================

    private void toggleSort(Player player) {
        SortMode next = sortOf(player).next();
        sortPreferences.put(player.getUniqueId(), next);
        player.sendMessage(messages.prefixed("gui.sort-changed", "sort", next.displayName()));
    }

    private SortMode sortOf(Player player) {
        return sortPreferences.computeIfAbsent(player.getUniqueId(),
                uuid -> SortMode.byName(configs.defaultSort()));
    }

    public SortMode sortOf(UUID uuid) {
        return sortPreferences.getOrDefault(uuid, SortMode.byName(configs.defaultSort()));
    }

    private String titleOf(String category, String keyword) {
        if (keyword != null && !keyword.isEmpty()) {
            return "搜索: " + keyword;
        }
        return MarketCategory.byName(category).displayName();
    }

    private int gridIndex(int rawSlot) {
        for (int i = 0; i < GRID_SLOTS.length; i++) {
            if (GRID_SLOTS[i] == rawSlot) {
                return i;
            }
        }
        return -1;
    }

    private ItemStack renderListing(Listing listing, Player viewer) {
        ItemStack item = ItemSerializer.decode(listing.itemData());
        if (item == null) {
            return icon(Material.BARRIER, "&c数据损坏 #" + listing.id(), List.of());
        }
        item.setAmount(listing.amount());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(SEPARATOR);
            lore.add(Text.color("  &f&l▶ &6商品类型: &f" + listing.category().displayName()));
            lore.add(Text.color("  &f&l▶ &6商家名称: &a" + listing.sellerName()));
            lore.add(Text.color("  &f&l▶ &6商品售价: &e" + plugin.economies().format(listing.currencyType(), listing.price())));
            lore.add(Text.color("  &f&l▶ &6单个售价: &e" + plugin.economies().format(listing.currencyType(), listing.unitPrice())));
            lore.add(Text.color("  &f&l▶ &6上市时间: &3" + TimeUtil.dateTime(listing.listedAt())));
            lore.add(Text.color("  &f&l▶ &6剩余时间: &d" + TimeUtil.duration(listing.remaining())));
            lore.add(Text.color(SEPARATOR));
            lore.add("");
            if (listing.sellerUuid().equals(viewer.getUniqueId())) {
                lore.add(Text.color("&c这是你自己的商品！"));
            } else if (!plugin.economies().get(listing.currencyType())
                    .has(viewer.getUniqueId(), market.payment(listing.price()).buyerPays())) {
                lore.add(Text.color("&c你没有足够的余额！"));
            } else {
                lore.add(Text.color("&a点击购买这件商品！"));
            }
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack renderAuctionListing(Listing listing, Player viewer) {
        ItemStack item = ItemSerializer.decode(listing.itemData());
        if (item == null) {
            return icon(Material.BARRIER, "&c数据损坏 #" + listing.id(), List.of());
        }
        item.setAmount(listing.amount());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add(SEPARATOR);
            lore.add(Text.color("  &f&l▶ &6商品类型: &f" + listing.category().displayName()));
            lore.add(Text.color("  &f&l▶ &6商家名称: &a" + listing.sellerName()));
            lore.add(Text.color("  &f&l▶ &6起拍价格: &e" + plugin.economies().format(listing.currencyType(), listing.price())));
            lore.add(Text.color("  &f&l▶ &6当前价格: &e" + plugin.economies().format(listing.currencyType(), listing.currentPrice())));
            if (listing.hasBidder()) {
                lore.add(Text.color("  &f&l▶ &6当前领先: &a" + listing.bidderName()));
            }
            if (listing.buyout() > 0) {
                lore.add(Text.color("  &f&l▶ &6一口价格: &e" + plugin.economies().format(listing.currencyType(), listing.buyout())));
            }
            lore.add(Text.color("  &f&l▶ &6剩余时间: &d" + TimeUtil.duration(listing.remaining())));
            lore.add(Text.color(SEPARATOR));
            lore.add("");
            lore.add(Text.color(listing.sellerUuid().equals(viewer.getUniqueId())
                    ? "&c这是你自己的拍品！" : "&a点击参与竞价！"));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }


    // ==================================================================
    // 股市
    // ==================================================================

    public void openStocks(Player player, int page) {
        if (!plugin.stocks().enabled()) {
            player.sendMessage(messages.prefixed("stock.disabled"));
            return;
        }
        List<Stock> stocks = new ArrayList<>();
        for (Stock stock : plugin.stocks().all()) {
            if (stock.enabled()) {
                stocks.add(stock);
            }
        }
        int maxPage = Math.max(0, (stocks.size() - 1) / GRID_SLOTS.length);
        int current = Math.max(0, Math.min(page, maxPage));

        MarketHolder holder = new MarketHolder(MarketHolder.View.STOCKS).page(current);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l股市 &5&l| &9&l" + (current + 1) + "&7&l/" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        EconomyProvider eco = plugin.economies().get(plugin.economies().defaultCurrency());
        double value = plugin.stocks().marketValue(player.getUniqueId());
        double cost = plugin.stocks().costValue(player.getUniqueId());
        double profit = value - cost;
        inventory.setItem(4, icon(Material.GOLD_INGOT, "&6&l极光证券交易所", List.of(
                SEPARATOR,
                "  &f&l▶ &6上市股票: &e" + stocks.size() + " &7支",
                "  &f&l▶ &6我的持仓: &e" + eco.format(value),
                "  &f&l▶ &6持仓成本: &e" + eco.format(cost),
                "  &f&l▶ &6浮动盈亏: " + (profit >= 0 ? "&c+" : "&a") + eco.format(profit),
                "  &f&l▶ &6交易手续费: &e" + Math.round(plugin.configs().stockFeeRate() * 100) + "%",
                SEPARATOR)));

        int start = current * GRID_SLOTS.length;
        int index = 0;
        for (int i = start; i < stocks.size() && index < GRID_SLOTS.length; i++, index++) {
            inventory.setItem(GRID_SLOTS[index], renderStock(stocks.get(i), player));
        }
        if (stocks.isEmpty()) {
            inventory.setItem(GRID_SLOTS[0], icon(Material.BARRIER, "&7暂无股票", List.of(
                    SEPARATOR,
                    "  &f&l▶ &6等待管理员创建",
                    SEPARATOR)));
        }

        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (current + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(47, icon(Material.CHEST, "&b&l我的持仓", List.of(
                SEPARATOR, "  &f&l▶ &6查看持股与盈亏", SEPARATOR)));
        inventory.setItem(48, icon(Material.OAK_DOOR, "&c&l返回主菜单", List.of()));
        inventory.setItem(49, icon(Material.PAPER, "&f&l第 &e" + (current + 1) + " &f&l/ &e" + (maxPage + 1) + " &f&l页", List.of(
                SEPARATOR, "  &f&l▶ &6共 &e" + stocks.size() + " &6支股票", SEPARATOR)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (current + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        show(player, inventory, holder);
    }

    private ItemStack renderStock(Stock stock, Player player) {
        EconomyProvider eco = plugin.economies().get(plugin.economies().defaultCurrency());
        double change = stock.changePercent();
        List<String> lore = new ArrayList<>();
        lore.add(SEPARATOR);
        lore.add("  &f&l▶ &6股票代码: &e" + stock.symbol());
        lore.add("  &f&l▶ &6股票名称: &f" + stock.name());
        lore.add("  &f&l▶ &6当前股价: &e" + eco.format(stock.price()));
        lore.add("  &f&l▶ &6今日涨跌: " + trend(change));
        StockHolding holding = database.findHolding(player.getUniqueId(), stock.symbol());
        if (holding != null) {
            lore.add("  &f&l▶ &6我的持股: &e" + holding.shares() + " &7股");
            lore.add("  &f&l▶ &6持仓均价: &e" + eco.format(holding.avgCost()));
            double value = stock.price() * holding.shares();
            double profit = value - holding.avgCost() * holding.shares();
            lore.add("  &f&l▶ &6持仓市值: &e" + eco.format(value));
            lore.add("  &f&l▶ &6浮动盈亏: " + (profit >= 0 ? "&c+" : "&a") + eco.format(profit));
        } else {
            lore.add("  &f&l▶ &6我的持股: &7无");
        }
        List<Double> history = plugin.stocks().history(stock.symbol(), 24);
        if (!history.isEmpty()) {
            lore.add("  &f&l▶ &6近期走势: &b" + plugin.stocks().sparkline(history));
        }
        lore.add(SEPARATOR);
        lore.add("");
        lore.add("&a点击查看详情 / 买卖");

        String color = change > 0.0001D ? "&c&l" : change < -0.0001D ? "&a&l" : "&e&l";
        return icon(Material.PAPER, color + stock.symbol() + " &7" + stock.name(), lore);
    }

    public void openStockDetail(Player player, String symbol, int backPage) {
        Stock stock = plugin.stocks().get(symbol);
        if (stock == null) {
            player.sendMessage(messages.prefixed("stock.unknown", "code", symbol));
            openStocks(player, backPage);
            return;
        }
        EconomyProvider eco = plugin.economies().get(plugin.economies().defaultCurrency());
        MarketHolder holder = new MarketHolder(MarketHolder.View.STOCK_DETAIL)
                .stockSymbol(stock.symbol())
                .page(backPage);
        Inventory inventory = Bukkit.createInventory(holder, 27,
                Text.color("&8&l股市 &5&l| &9&l" + stock.symbol()));
        holder.inventory(inventory);
        frame(inventory);

        StockHolding holding = database.findHolding(player.getUniqueId(), stock.symbol());
        List<String> lore = new ArrayList<>();
        lore.add(SEPARATOR);
        lore.add("  &f&l▶ &6股票代码: &e" + stock.symbol());
        lore.add("  &f&l▶ &6股票名称: &f" + stock.name());
        lore.add("  &f&l▶ &6当前股价: &e" + eco.format(stock.price()));
        lore.add("  &f&l▶ &6今日涨跌: " + trend(stock.changePercent()));
        lore.add("  &f&l▶ &6基准价格: &7" + eco.format(stock.basePrice()));
        lore.add("  &f&l▶ &6波动率: &7" + Math.round(stock.volatility() * 1000) / 10.0D + "%");
        if (holding != null) {
            double value = stock.price() * holding.shares();
            double profit = value - holding.avgCost() * holding.shares();
            lore.add(SEPARATOR);
            lore.add("  &f&l▶ &6我的持股: &e" + holding.shares() + " &7股");
            lore.add("  &f&l▶ &6持仓均价: &e" + eco.format(holding.avgCost()));
            lore.add("  &f&l▶ &6持仓市值: &e" + eco.format(value));
            lore.add("  &f&l▶ &6浮动盈亏: " + (profit >= 0 ? "&c+" : "&a") + eco.format(profit));
        }
        List<Double> history = plugin.stocks().history(stock.symbol(), 40);
        if (!history.isEmpty()) {
            lore.add(SEPARATOR);
            lore.add("  &f&l▶ &6走势图: &b" + plugin.stocks().sparkline(history));
        }
        lore.add(SEPARATOR);
        inventory.setItem(13, icon(Material.PAPER, "&e&l" + stock.symbol() + " &7" + stock.name(), lore));

        inventory.setItem(10, icon(Material.EMERALD_BLOCK, "&a&l买入", List.of(
                SEPARATOR,
                "  &f&l▶ &6单价: &e" + eco.format(stock.price()),
                "  &f&l▶ &6手续费: &e" + Math.round(plugin.configs().stockFeeRate() * 100) + "%",
                SEPARATOR,
                "",
                "&a点击输入买入股数")));
        inventory.setItem(11, icon(Material.GOLD_BLOCK, "&6&l卖出", List.of(
                SEPARATOR,
                "  &f&l▶ &6持有: &e" + (holding == null ? 0 : holding.shares()) + " &7股",
                "  &f&l▶ &6单价: &e" + eco.format(stock.price()),
                SEPARATOR,
                "",
                holding == null || holding.shares() <= 0 ? "&c你还没有这只股票" : "&a点击输入卖出股数")));
        inventory.setItem(15, icon(Material.ARROW, "&c&l返回股市", List.of()));
        show(player, inventory, holder);
    }

    public void openPortfolio(Player player, int page) {
        List<StockHolding> holdings = plugin.stocks().holdings(player.getUniqueId());
        int maxPage = Math.max(0, (holdings.size() - 1) / GRID_SLOTS.length);
        int current = Math.max(0, Math.min(page, maxPage));
        EconomyProvider eco = plugin.economies().get(plugin.economies().defaultCurrency());

        MarketHolder holder = new MarketHolder(MarketHolder.View.STOCK_PORTFOLIO).page(current);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l我的持仓 &5&l| &9&l" + (current + 1) + "&7&l/" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);

        double value = plugin.stocks().marketValue(player.getUniqueId());
        double cost = plugin.stocks().costValue(player.getUniqueId());
        double profit = value - cost;
        inventory.setItem(4, icon(Material.CHEST, "&b&l持仓总览", List.of(
                SEPARATOR,
                "  &f&l▶ &6持仓市值: &e" + eco.format(value),
                "  &f&l▶ &6持仓成本: &e" + eco.format(cost),
                "  &f&l▶ &6浮动盈亏: " + (profit >= 0 ? "&c+" : "&a") + eco.format(profit),
                SEPARATOR)));

        int start = current * GRID_SLOTS.length;
        int index = 0;
        for (int i = start; i < holdings.size() && index < GRID_SLOTS.length; i++, index++) {
            inventory.setItem(GRID_SLOTS[index], renderHolding(holdings.get(i), eco));
        }
        if (holdings.isEmpty()) {
            inventory.setItem(GRID_SLOTS[0], icon(Material.BARRIER, "&7暂无持仓", List.of(
                    SEPARATOR, "  &f&l▶ &6去股市买几支吧", SEPARATOR)));
        }

        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (current + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(48, icon(Material.OAK_DOOR, "&c&l返回股市", List.of()));
        inventory.setItem(49, icon(Material.PAPER, "&f&l第 &e" + (current + 1) + " &f&l/ &e" + (maxPage + 1) + " &f&l页", List.of(
                SEPARATOR, "  &f&l▶ &6共 &e" + holdings.size() + " &6支持仓", SEPARATOR)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (current + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        show(player, inventory, holder);
    }

    private ItemStack renderHolding(StockHolding holding, EconomyProvider eco) {
        Stock stock = plugin.stocks().get(holding.symbol());
        double price = stock == null ? 0.0D : stock.price();
        double value = price * holding.shares();
        double cost = holding.avgCost() * holding.shares();
        double profit = value - cost;
        List<String> lore = new ArrayList<>();
        lore.add(SEPARATOR);
        lore.add("  &f&l▶ &6股票: &e" + holding.symbol() + (stock == null ? "" : " &7" + stock.name()));
        lore.add("  &f&l▶ &6持股: &e" + holding.shares() + " &7股");
        lore.add("  &f&l▶ &6持仓均价: &e" + eco.format(holding.avgCost()));
        lore.add("  &f&l▶ &6当前股价: &e" + eco.format(price));
        lore.add("  &f&l▶ &6持仓市值: &e" + eco.format(value));
        lore.add("  &f&l▶ &6浮动盈亏: " + (profit >= 0 ? "&c+" : "&a") + eco.format(profit));
        lore.add(SEPARATOR);
        lore.add("");
        lore.add("&a点击查看详情 / 卖出");
        return icon(stock == null ? Material.BARRIER : Material.PAPER,
                (profit >= 0 ? "&c&l" : "&a&l") + holding.symbol(), lore);
    }

    private String trend(double change) {
        if (change > 0.0001D) {
            return "&c▲ +" + String.format(Locale.ROOT, "%.2f", change) + "%";
        }
        if (change < -0.0001D) {
            return "&a▼ " + String.format(Locale.ROOT, "%.2f", change) + "%";
        }
        return "&7— 0.00%";
    }

    public void promptStock(Player player, String symbol, String side) {
        pendingStocks.put(player.getUniqueId(), new PendingStock(symbol, side, System.currentTimeMillis()));
        player.closeInventory();
        player.sendMessage(messages.prefixed(
                "buy".equals(side) ? "stock.buy-prompt" : "stock.sell-prompt", "code", symbol));
    }

    private void handleStocks(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<Stock> stocks = new ArrayList<>();
            for (Stock stock : plugin.stocks().all()) {
                if (stock.enabled()) {
                    stocks.add(stock);
                }
            }
            int absolute = holder.page() * GRID_SLOTS.length + index;
            if (absolute < stocks.size()) {
                openStockDetail(player, stocks.get(absolute).symbol(), holder.page());
            }
            return;
        }
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openStocks(player, holder.page() - 1);
                }
            }
            case 47 -> openPortfolio(player, 0);
            case 48 -> openMain(player);
            case 50 -> openStocks(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleStockDetail(Player player, MarketHolder holder, int slot) {
        switch (slot) {
            case 10 -> promptStock(player, holder.stockSymbol(), "buy");
            case 11 -> promptStock(player, holder.stockSymbol(), "sell");
            case 13 -> openStockDetail(player, holder.stockSymbol(), holder.page());
            case 15 -> openStocks(player, holder.page());
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handlePortfolio(Player player, MarketHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<StockHolding> holdings = plugin.stocks().holdings(player.getUniqueId());
            int absolute = holder.page() * GRID_SLOTS.length + index;
            if (absolute < holdings.size()) {
                openStockDetail(player, holdings.get(absolute).symbol(), holder.page());
            }
            return;
        }
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openPortfolio(player, holder.page() - 1);
                }
            }
            case 48 -> openStocks(player, 0);
            case 50 -> openPortfolio(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    // ==================================================================
    // 商家档案
    // ==================================================================

    public void openProfile(Player viewer, OfflinePlayer target) {
        MarketHolder holder = new MarketHolder(MarketHolder.View.PROFILE);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l商家档案 &5&l| &9&l" + target.getName()));
        holder.inventory(inventory);
        holder.profileUuid(target.getUniqueId());
        holder.profileName(target.getName() == null ? "未知" : target.getName());
        frame(inventory);

        int sold = database.soldCount(target.getUniqueId());
        int bought = database.boughtCount(target.getUniqueId());
        int active = database.activeBySeller(target.getUniqueId());
        long first = database.firstListing(target.getUniqueId());

        List<String> headLore = new ArrayList<>();
        headLore.add(SEPARATOR);
        headLore.add("  &f&l▶ &6在售商品: &e" + active + " &7件");
        headLore.add("  &f&l▶ &6售出笔数: &e" + sold + " &7笔");
        headLore.add("  &f&l▶ &6购买笔数: &e" + bought + " &7笔");
        headLore.add("  &f&l▶ &6售出总额:");
        Map<String, Double> revenueMap = database.revenueByCurrency(target.getUniqueId());
        if (revenueMap.isEmpty()) {
            headLore.add("    &7- 暂无");
        }
        for (Map.Entry<String, Double> entry : revenueMap.entrySet()) {
            headLore.add("    &7- &e" + plugin.economies().get(MoneyCurrency.byId(entry.getKey()))
                    .format(entry.getValue()));
        }
        headLore.add("  &f&l▶ &6购买总额:");
        Map<String, Double> spentMap = database.spentByCurrency(target.getUniqueId());
        if (spentMap.isEmpty()) {
            headLore.add("    &7- 暂无");
        }
        for (Map.Entry<String, Double> entry : spentMap.entrySet()) {
            headLore.add("    &7- &e" + plugin.economies().get(MoneyCurrency.byId(entry.getKey()))
                    .format(entry.getValue()));
        }
        headLore.add("  &f&l▶ &6入驻时间: &3" + (first <= 0 ? "尚未上架" : TimeUtil.dateTime(first)));
        headLore.add(SEPARATOR);

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta headMeta = head.getItemMeta();
        if (headMeta instanceof SkullMeta skull) {
            skull.setOwningPlayer(target);
            skull.setDisplayName(Text.color("&b&l" + holder.profileName()));
            skull.setLore(Text.color(headLore));
            head.setItemMeta(skull);
        }
        inventory.setItem(4, head);

        inventory.setItem(20, icon(Material.CHEST, "&b&l在售商品 &7(" + active + ")", List.of(
                SEPARATOR,
                "  &f&l▶ &6点击在聊天栏列出",
                SEPARATOR)));
        inventory.setItem(22, icon(Material.WRITABLE_BOOK, "&d&l交易记录", List.of(
                SEPARATOR,
                "  &f&l▶ &6查看最近的操作记录",
                SEPARATOR)));
        inventory.setItem(24, icon(Material.EMERALD, "&a&l我的档案", List.of(
                SEPARATOR,
                "  &f&l▶ &6点击查看自己",
                SEPARATOR)));
        inventory.setItem(45, icon(Material.OAK_DOOR, "&c&l返回主菜单", List.of()));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        viewer.openInventory(inventory);
    }

    private void handleProfile(Player player, MarketHolder holder, int slot) {
        switch (slot) {
            case 45 -> openMain(player);
            case 53 -> player.closeInventory();
            case 24 -> openProfile(player, player);
            case 22 -> openRecords(player, holder.profileUuid(), holder.profileName(), 0);
            case 20 -> {
                List<Listing> listings = database.listingsBySeller(holder.profileUuid(), 10);
                player.closeInventory();
                player.sendMessage(Text.color("&8&l▬▬▬ &b&l" + holder.profileName() + " 的在售商品 &8&l▬▬▬"));
                if (listings.isEmpty()) {
                    player.sendMessage(Text.color("  &7暂无在售商品。"));
                }
                for (Listing listing : listings) {
                    player.sendMessage(Text.color("  &f&l▶ &6" + listing.itemName() + " &7x" + listing.amount()
                            + " &8| &e" + plugin.economies().format(listing.currencyType(), listing.price())));
                }
            }
            default -> {
            }
        }
    }

    // ==================================================================
    // 交易记录
    // ==================================================================

    public void openRecords(Player viewer, UUID target, String targetName, int page) {
        int size = 28;
        List<MarketRecord> records = database.records(target, page * size, size);
        int total = database.countRecords(target);
        int maxPage = Math.max(0, (total - 1) / size);

        MarketHolder holder = new MarketHolder(MarketHolder.View.RECORDS);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l交易记录 &5&l| &9&l" + targetName + " &7" + (page + 1) + "/" + (maxPage + 1)));
        holder.inventory(inventory);
        holder.page(page);
        holder.profileUuid(target);
        holder.profileName(targetName);
        frame(inventory);

        int index = 0;
        for (MarketRecord record : records) {
            if (index >= GRID_SLOTS.length) {
                break;
            }
            inventory.setItem(GRID_SLOTS[index++], recordIcon(record));
        }

        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (page + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(49, icon(Material.PAPER, "&f&l第 &e" + (page + 1) + " &f&l/ &e" + (maxPage + 1) + " &f&l页", List.of(
                SEPARATOR, "  &f&l▶ &6共 &e" + total + " &6条记录", SEPARATOR)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of(
                SEPARATOR, "  &f&l▶ &6当前页码: &e" + (page + 1) + "&7/&e" + (maxPage + 1), SEPARATOR)));
        inventory.setItem(48, icon(Material.OAK_DOOR, "&c&l返回", List.of()));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        viewer.openInventory(inventory);
    }

    private ItemStack recordIcon(MarketRecord record) {
        List<String> lore = new ArrayList<>();
        lore.add(SEPARATOR);
        lore.add(Text.color("  &f&l▶ &6类型: &d" + record.type().displayName()));
        if (!record.itemName().isEmpty()) {
            lore.add(Text.color("  &f&l▶ &6物品: &f" + record.itemName()
                    + (record.amount() > 0 ? " &7x" + record.amount() : "")));
        }
        if (record.money() > 0) {
            lore.add(Text.color("  &f&l▶ &6金额: &e" + plugin.economies().get(
                    MoneyCurrency.byId(record.currency())).format(record.money())));
        }
        if (record.targetName() != null && !record.targetName().isEmpty()) {
            lore.add(Text.color("  &f&l▶ &6对象: &a" + record.targetName()));
        }
        lore.add(Text.color("  &f&l▶ &6时间: &3" + TimeUtil.dateTime(record.createdAt())));
        if (record.note() != null && !record.note().isEmpty()) {
            lore.add(Text.color("  &f&l▶ &6备注: &7" + record.note()));
        }
        lore.add(SEPARATOR);
        Material material = switch (record.type()) {
            case SOLD, BUYOUT -> Material.EMERALD;
            case BOUGHT -> Material.GOLD_INGOT;
            case BID -> Material.GOLDEN_PICKAXE;
            case CANCEL, EXPIRE -> Material.BARRIER;
            case CLAIM, REFUND -> Material.HOPPER;
            case PAY -> Material.SUNFLOWER;
            default -> Material.PAPER;
        };
        return icon(material, "&f" + record.type().displayName() + " &7#" + record.id(), lore);
    }

    private void handleRecords(Player player, MarketHolder holder, int slot) {
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openRecords(player, holder.profileUuid(), holder.profileName(), holder.page() - 1);
                }
            }
            case 50 -> {
                int total = database.countRecords(holder.profileUuid());
                int maxPage = Math.max(0, (total - 1) / 28);
                if (holder.page() < maxPage) {
                    openRecords(player, holder.profileUuid(), holder.profileName(), holder.page() + 1);
                }
            }
            case 48 -> openProfile(player, Bukkit.getOfflinePlayer(holder.profileUuid()));
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    /** 画黑框：四周填充黑色玻璃板，中间 7x4 网格留空。 */
    private void frame(Inventory inventory) {
        ItemStack pane = icon(Material.BLACK_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, pane);
        }
        if (inventory.getSize() == 54) {
            for (int slot : GRID_SLOTS) {
                inventory.setItem(slot, null);
            }
        }
    }

    /** 通用底部功能条：45 上一页、46 搜索、47 货架、48 返回、49 页码、50 下一页、53 关闭。 */
    private void bottomBar(Inventory inventory, int page, int maxPage) {
        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of(
                SEPARATOR,
                "  &f&l▶ &6当前页码: &e" + (page + 1) + "&7/&e" + (maxPage + 1),
                SEPARATOR)));
        inventory.setItem(46, icon(Material.COMPASS, "&b&l搜索", List.of(
                SEPARATOR,
                "  &f&l▶ &6点击输入关键词",
                SEPARATOR)));
        inventory.setItem(47, icon(Material.CHEST, "&b&l我的货架", List.of(
                SEPARATOR,
                "  &f&l▶ &6管理我上架的商品",
                SEPARATOR)));
        inventory.setItem(48, icon(Material.OAK_DOOR, "&c&l返回主菜单", List.of()));
        inventory.setItem(49, icon(Material.PAPER, "&f&l第 &e" + (page + 1) + " &f&l/ &e" + (maxPage + 1) + " &f&l页", List.of(
                SEPARATOR,
                "  &f&l▶ &6总页数: &e" + (maxPage + 1) + " &7页",
                SEPARATOR)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of(
                SEPARATOR,
                "  &f&l▶ &6当前页码: &e" + (page + 1) + "&7/&e" + (maxPage + 1),
                SEPARATOR)));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
    }

    private ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Text.color(name));
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(Text.color(lore));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof MarketHolder) {
                player.closeInventory();
            }
        }
        pendingSearch.clear();
        pendingStocks.clear();
    }
}
