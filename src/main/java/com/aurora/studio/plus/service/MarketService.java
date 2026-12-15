package com.aurora.studio.plus.service;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.config.ConfigManager;
import com.aurora.studio.plus.config.MessageManager;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MoneyCurrency;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.MarketCategory;
import com.aurora.studio.plus.util.InvUtil;
import com.aurora.studio.plus.util.ItemSerializer;
import com.aurora.studio.plus.util.Items;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 市场核心业务：上架、购买、下架、过期回收、邮箱领取与统计。
 * 所有涉及金钱与物品的操作都在主线程完成，避免并发导致的重复扣款或刷物品。
 */
public final class MarketService {

    public enum ListResult {
        SUCCESS, NO_ITEM, BLOCKED, DAMAGED, PRICE_RANGE, LIMIT_REACHED, INVALID_AMOUNT, DB_ERROR
    }

    public enum PurchaseResult {
        SUCCESS, NOT_FOUND, OWN_LISTING, NOT_ENOUGH_MONEY, INVENTORY_FULL, DB_ERROR
    }

    public enum CancelResult {
        SUCCESS, NOT_FOUND, NOT_YOURS, DB_ERROR
    }

    public enum ClaimResult {
        SUCCESS, NOT_FOUND, INVENTORY_FULL, DB_ERROR
    }

    public enum BidResult {
        SUCCESS, NOT_FOUND, NOT_AUCTION, OWN_LISTING, TOO_LOW, NOT_ENOUGH_MONEY
    }

    /** 成交金额拆分结果。 */
    public record Payment(double buyerPays, double sellerGets) {
    }

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase database;
    private final EconomyProvider economy;

    public MarketService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.db();
        this.economy = plugin.economy();
    }

    private EconomyProvider provider(String currency) {
        return plugin.economies().get(currency);
    }

    public String defaultCurrencyId() {
        return plugin.economies().defaultCurrency().id();
    }

    // ------------------------------------------------------------------
    // 上架
    // ------------------------------------------------------------------

    public ListResult list(Player seller, double price, Integer requestedAmount) {
        return list(seller, price, requestedAmount, defaultCurrencyId());
    }

    public ListResult list(Player seller, double price, Integer requestedAmount, String currency) {
        ConfigManager configs = plugin.configs();
        MessageManager messages = plugin.messages();
        EconomyProvider eco = provider(currency);

        ItemStack hand = seller.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return ListResult.NO_ITEM;
        }
        if (configs.isBlocked(hand.getType()) || hand.getType() == Material.AIR) {
            return ListResult.BLOCKED;
        }
        if (!configs.allowDamagedItems() && Items.isDamaged(hand)) {
            return ListResult.DAMAGED;
        }

        int amount = requestedAmount == null ? hand.getAmount() : requestedAmount;
        if (amount <= 0 || amount > hand.getAmount()) {
            return ListResult.INVALID_AMOUNT;
        }
        if (price < configs.minPrice() - 1.0E-6D || price > configs.maxPrice() + 1.0E-6D) {
            return ListResult.PRICE_RANGE;
        }
        int limit = listingLimit(seller);
        if (database.countBySeller(seller.getUniqueId()) >= limit) {
            return ListResult.LIMIT_REACHED;
        }

        ItemStack listed = hand.clone();
        listed.setAmount(amount);

        long now = System.currentTimeMillis();
        Listing listing = new Listing();
        listing.sellerUuid(seller.getUniqueId());
        listing.sellerName(seller.getName());
        listing.itemData(ItemSerializer.encode(listed));
        listing.itemName(Items.searchKey(listed));
        listing.amount(amount);
        listing.price(round(price));
        listing.category(MarketCategory.of(listed));
        listing.listedAt(now);
        listing.expiresAt(now + configs.listingHours() * 3600_000L);
        listing.status(Listing.Status.ACTIVE);
        listing.currency(currency);

        if (listing.itemData().isEmpty()) {
            return ListResult.DB_ERROR;
        }
        long id = database.insertListing(listing);
        if (id <= 0) {
            return ListResult.DB_ERROR;
        }

        if (amount >= hand.getAmount()) {
            seller.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(hand.getAmount() - amount);
            seller.getInventory().setItemInMainHand(hand);
        }

        seller.sendMessage(messages.prefixed("sell.success",
                "item", Items.displayName(listed),
                "amount", amount,
                "price", eco.format(listing.price()),
                "duration", TimeUtil.duration(listing.expiresAt() - now)));
        plugin.records().logListing(seller, listing, RecordType.LIST, "上架市场");
        return ListResult.SUCCESS;
    }

    /** 计算玩家的上架上限，支持 auroraplus.limit.N 权限提升。 */
    /** 一键把背包里的物品按单价全部上架，返回成功上架数量。 */
    public int sellInventory(Player seller, double unitPrice, String currency) {
        ConfigManager configs = plugin.configs();
        int limit = listingLimit(seller);
        int current = database.countBySeller(seller.getUniqueId());
        ItemStack[] contents = seller.getInventory().getStorageContents();
        int listed = 0;
        long now = System.currentTimeMillis();
        for (int slot = 0; slot < contents.length; slot++) {
            if (current >= limit) {
                break;
            }
            ItemStack stack = contents[slot];
            if (stack == null || stack.getType().isAir() || configs.isBlocked(stack.getType())) {
                continue;
            }
            if (!configs.allowDamagedItems() && Items.isDamaged(stack)) {
                continue;
            }
            Listing listing = new Listing();
            listing.sellerUuid(seller.getUniqueId());
            listing.sellerName(seller.getName());
            listing.itemData(ItemSerializer.encode(stack));
            listing.itemName(Items.searchKey(stack));
            listing.amount(stack.getAmount());
            listing.price(round(unitPrice * stack.getAmount()));
            listing.category(MarketCategory.of(stack));
            listing.listedAt(now);
            listing.expiresAt(now + configs.listingHours() * 3600_000L);
            listing.status(Listing.Status.ACTIVE);
            listing.currency(currency);
            if (listing.itemData().isEmpty() || database.insertListing(listing) <= 0) {
                continue;
            }
            contents[slot] = null;
            current++;
            listed++;
            plugin.records().logListing(seller, listing, RecordType.LIST, "一键上架背包");
        }
        seller.getInventory().setStorageContents(contents);
        return listed;
    }

    /** 一键收购某位玩家全部在售商品，返回成交数量。 */
    public int buyInventory(Player buyer, UUID sellerUuid) {
        int bought = 0;
        for (Listing listing : database.listingsBySeller(sellerUuid, 100)) {
            if (listing.sellerUuid().equals(buyer.getUniqueId())) {
                break;
            }
            PurchaseResult result = purchase(buyer, listing.id());
            if (result == PurchaseResult.SUCCESS) {
                bought++;
            } else if (result == PurchaseResult.NOT_ENOUGH_MONEY || result == PurchaseResult.INVENTORY_FULL) {
                break;
            }
        }
        return bought;
    }

    public int listingLimit(Player player) {
        int limit = plugin.configs().maxListings();
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) {
                continue;
            }
            String permission = info.getPermission().toLowerCase(Locale.ROOT);
            if (!permission.startsWith("auroraplus.limit.")) {
                continue;
            }
            try {
                int value = Integer.parseInt(permission.substring("auroraplus.limit.".length()));
                limit = Math.max(limit, value);
            } catch (NumberFormatException ignored) {
            }
        }
        return limit;
    }

    // ------------------------------------------------------------------
    // 购买
    // ------------------------------------------------------------------

    public PurchaseResult purchase(Player buyer, long listingId) {
        MessageManager messages = plugin.messages();
        Listing listing = database.findListing(listingId);
        if (listing == null || !listing.isActive() || listing.expiresAt() <= System.currentTimeMillis()) {
            return PurchaseResult.NOT_FOUND;
        }
        if (listing.sellerUuid().equals(buyer.getUniqueId())) {
            return PurchaseResult.OWN_LISTING;
        }
        if (listing.isAuction()) {
            // 拍卖品只能通过出价或一口价成交
            return PurchaseResult.NOT_FOUND;
        }

        ItemStack item = ItemSerializer.decode(listing.itemData());
        if (item == null || item.getType().isAir()) {
            plugin.getLogger().warning("挂单 #" + listingId + " 的物品数据损坏，已跳过。");
            return PurchaseResult.NOT_FOUND;
        }
        item.setAmount(listing.amount());

        EconomyProvider eco = provider(listing.currency());
        Payment payment = payment(listing.price());
        if (!eco.has(buyer.getUniqueId(), payment.buyerPays())) {
            buyer.sendMessage(messages.prefixed("buy.not-enough-money",
                    "cost", eco.format(payment.buyerPays()),
                    "balance", eco.format(eco.balance(buyer.getUniqueId()))));
            return PurchaseResult.NOT_ENOUGH_MONEY;
        }
        if (!InvUtil.fits(buyer.getInventory(), item, item.getAmount())) {
            return PurchaseResult.INVENTORY_FULL;
        }
        if (!eco.withdraw(buyer.getUniqueId(), payment.buyerPays())) {
            return PurchaseResult.NOT_ENOUGH_MONEY;
        }
        if (!database.markSold(listingId, buyer.getUniqueId(), buyer.getName(), System.currentTimeMillis())) {
            // 被别人抢先买走，原路退款
            eco.deposit(buyer.getUniqueId(), payment.buyerPays());
            return PurchaseResult.NOT_FOUND;
        }

        double taxCut = Math.max(0.0D, payment.buyerPays() - payment.sellerGets());
        if (taxCut > 0.0D && listing.currency().equals(plugin.economies().defaultCurrency().id())) {
            plugin.treasury().collect(taxCut, "市场交易税");
        }

        // 卖家货款进邮箱，避免离线收款时的经济插件兼容问题
        MailboxEntry payout = new MailboxEntry();
        payout.owner(listing.sellerUuid());
        payout.type(MailboxEntry.Type.MONEY);
        payout.amount(payment.sellerGets());
        payout.currency(listing.currency());
        payout.createdAt(System.currentTimeMillis());
        payout.note("售出 " + Items.displayName(item) + " x" + listing.amount());
        database.insertMailbox(payout);

        InvUtil.giveOrDrop(buyer, item);

        buyer.sendMessage(messages.prefixed("buy.success",
                "item", Items.displayName(item),
                "amount", listing.amount(),
                "cost", eco.format(payment.buyerPays())));

        Player seller = Bukkit.getPlayer(listing.sellerUuid());
        if (seller != null && seller.isOnline()) {
            seller.sendMessage(messages.prefixed("mailbox.sold",
                    "item", Items.displayName(item),
                    "amount", eco.format(payment.sellerGets())));
        }
        if (plugin.configs().announceSales()) {
            Bukkit.broadcastMessage(messages.prefixed("broadcast.sold",
                    "buyer", buyer.getName(),
                    "seller", listing.sellerName(),
                    "item", Items.displayName(item),
                    "amount", listing.amount(),
                    "price", eco.format(payment.buyerPays())));
        }
        plugin.records().log(RecordType.SOLD, listing.sellerUuid(), listing.sellerName(), buyer.getUniqueId(),
                buyer.getName(), listing.itemName(), listing.amount(), payment.sellerGets(),
                listing.currency(), "市场售出");
        plugin.records().log(RecordType.BOUGHT, buyer.getUniqueId(), buyer.getName(), listing.sellerUuid(),
                listing.sellerName(), listing.itemName(), listing.amount(), payment.buyerPays(),
                listing.currency(), "市场买入");
        return PurchaseResult.SUCCESS;
    }

    /** 按税模式拆分买家支付与卖家所得。 */
    public Payment payment(double price) {
        double rate = plugin.configs().taxRate();
        String mode = plugin.configs().taxMode();
        double buyerPays = price;
        double sellerGets = price;
        switch (mode) {
            case "BUYER" -> buyerPays = price * (1.0D + rate);
            case "SPLIT" -> {
                buyerPays = price * (1.0D + rate / 2.0D);
                sellerGets = price * (1.0D - rate / 2.0D);
            }
            default -> sellerGets = price * (1.0D - rate);
        }
        return new Payment(round(buyerPays), round(sellerGets));
    }

    // ------------------------------------------------------------------
    // 下架
    // ------------------------------------------------------------------

    public CancelResult cancel(Player seller, long listingId) {
        Listing listing = database.findListing(listingId);
        if (listing == null || !listing.isActive()) {
            return CancelResult.NOT_FOUND;
        }
        if (!listing.sellerUuid().equals(seller.getUniqueId())) {
            return CancelResult.NOT_YOURS;
        }
        if (!database.setStatus(listingId, Listing.Status.CANCELLED)) {
            return CancelResult.NOT_FOUND;
        }
        if (listing.hasBidder()) {
            refundBidder(listing.bidderUuid(), listing.bid(), "拍卖被卖家取消", listing.currency());
        }
        ItemStack item = ItemSerializer.decode(listing.itemData());
        if (item != null) {
            item.setAmount(listing.amount());
            MailboxEntry entry = new MailboxEntry();
            entry.owner(seller.getUniqueId());
            entry.type(MailboxEntry.Type.ITEM);
            entry.payload(listing.itemData());
            entry.currency(listing.currency());
            entry.createdAt(System.currentTimeMillis());
            entry.note("下架返还");
            entry.amount(listing.amount());
            database.insertMailbox(entry);
        }
        seller.sendMessage(plugin.messages().prefixed("cancel.success",
                "item", listing.itemName()));
        plugin.records().logListing(seller, listing, RecordType.CANCEL, "手动下架");
        return CancelResult.SUCCESS;
    }

    // ------------------------------------------------------------------
    // 过期
    // ------------------------------------------------------------------

    public int expireListings() {
        List<Listing> expired = database.expired(System.currentTimeMillis());
        if (expired.isEmpty()) {
            return 0;
        }
        MessageManager messages = plugin.messages();
        int count = 0;
        for (Listing listing : expired) {
            long now = System.currentTimeMillis();
            ItemStack item = ItemSerializer.decode(listing.itemData());
            if (item == null) {
                plugin.getLogger().warning("过期挂单 #" + listing.id() + " 物品数据损坏，已跳过返还。");
                continue;
            }
            item.setAmount(listing.amount());

            if (listing.isAuction() && listing.hasBidder()) {
                // 拍卖到期且有出价：成交
                if (!database.markSold(listing.id(), listing.bidderUuid(), listing.bidderName(), now)) {
                    continue;
                }
                paymentToSeller(listing.sellerUuid(),
                        payment(listing.bid()).sellerGets(),
                        "拍卖成交 " + Items.displayName(item), listing.currency());
                mailboxItem(listing.bidderUuid(), listing.itemData(), "拍卖中标", listing.currency());
                plugin.records().log(RecordType.SOLD, listing.sellerUuid(), listing.sellerName(),
                        listing.bidderUuid(), listing.bidderName(), listing.itemName(), listing.amount(),
                        payment(listing.bid()).sellerGets(), listing.currency(), "拍卖到期成交");
                plugin.records().log(RecordType.BOUGHT, listing.bidderUuid(), listing.bidderName(),
                        listing.sellerUuid(), listing.sellerName(), listing.itemName(), listing.amount(),
                        listing.bid(), listing.currency(), "拍卖中标");

                Player winner = Bukkit.getPlayer(listing.bidderUuid());
                if (winner != null && winner.isOnline()) {
                    winner.sendMessage(messages.prefixed("auction.won",
                            "item", Items.displayName(item), "amount", listing.amount()));
                }
                Player seller = Bukkit.getPlayer(listing.sellerUuid());
                if (seller != null && seller.isOnline()) {
                    seller.sendMessage(messages.prefixed("auction.sold",
                            "item", Items.displayName(item), "amount",
                            plugin.economies().format(listing.currencyType(), listing.bid())));
                }
                count++;
                continue;
            }

            if (!database.setStatus(listing.id(), Listing.Status.EXPIRED)) {
                continue;
            }
            mailboxItem(listing.sellerUuid(), listing.itemData(), "过期退回", listing.currency());
            Player seller = Bukkit.getPlayer(listing.sellerUuid());
            if (seller != null && seller.isOnline()) {
                seller.sendMessage(messages.prefixed("mailbox.expired", "item", Items.displayName(item)));
            }
            count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // 拍卖
    // ------------------------------------------------------------------

    public ListResult listAuction(Player seller, double startPrice, Double buyout) {
        return listAuction(seller, startPrice, buyout, defaultCurrencyId());
    }

    public ListResult listAuction(Player seller, double startPrice, Double buyout, String currency) {
        ConfigManager configs = plugin.configs();
        MessageManager messages = plugin.messages();
        EconomyProvider eco = provider(currency);

        ItemStack hand = seller.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return ListResult.NO_ITEM;
        }
        if (configs.isBlocked(hand.getType())) {
            return ListResult.BLOCKED;
        }
        if (!configs.allowDamagedItems() && Items.isDamaged(hand)) {
            return ListResult.DAMAGED;
        }
        if (startPrice < configs.minPrice() - 1.0E-6D || startPrice > configs.maxPrice() + 1.0E-6D) {
            return ListResult.PRICE_RANGE;
        }
        if (buyout != null && buyout > 0.0D) {
            if (buyout <= startPrice) {
                return ListResult.PRICE_RANGE;
            }
            if (buyout > configs.maxPrice()) {
                return ListResult.PRICE_RANGE;
            }
        }
        int limit = listingLimit(seller);
        if (database.countBySeller(seller.getUniqueId()) >= limit) {
            return ListResult.LIMIT_REACHED;
        }

        int amount = hand.getAmount();
        ItemStack listed = hand.clone();
        listed.setAmount(amount);

        long now = System.currentTimeMillis();
        Listing listing = new Listing();
        listing.sellerUuid(seller.getUniqueId());
        listing.sellerName(seller.getName());
        listing.itemData(ItemSerializer.encode(listed));
        listing.itemName(Items.searchKey(listed));
        listing.amount(amount);
        listing.price(round(startPrice));
        listing.category(MarketCategory.of(listed));
        listing.listedAt(now);
        listing.expiresAt(now + configs.auctionHours() * 3600_000L);
        listing.status(Listing.Status.ACTIVE);
        listing.currency(currency);
        listing.mode(Listing.Mode.AUCTION);
        listing.buyout(buyout == null ? 0.0D : round(buyout));

        if (listing.itemData().isEmpty() || database.insertListing(listing) <= 0) {
            return ListResult.DB_ERROR;
        }
        seller.getInventory().setItemInMainHand(null);

        seller.sendMessage(messages.prefixed("auction.listed",
                "item", Items.displayName(listed),
                "amount", amount,
                "price", eco.format(listing.price()),
                "buyout", listing.buyout() > 0 ? eco.format(listing.buyout()) : "无",
                "duration", TimeUtil.duration(listing.expiresAt() - now)));
        plugin.records().logListing(seller, listing, RecordType.LIST, "上架拍卖");
        return ListResult.SUCCESS;
    }

    /** 下一次出价的最低金额。 */
    public double minNextBid(Listing listing) {
        if (!listing.hasBidder()) {
            // 首次出价允许直接按起拍价
            return round(listing.price());
        }
        double base = listing.bid();
        double step = base * plugin.configs().bidIncrementPercent() / 100.0D;
        return round(base + Math.max(0.01D, step));
    }

    public BidResult bid(Player bidder, long listingId, double amount) {
        MessageManager messages = plugin.messages();
        Listing listing = database.findListing(listingId);
        if (listing == null || !listing.isActive() || listing.expiresAt() <= System.currentTimeMillis()) {
            return BidResult.NOT_FOUND;
        }
        if (!listing.isAuction()) {
            return BidResult.NOT_AUCTION;
        }
        if (listing.sellerUuid().equals(bidder.getUniqueId())) {
            return BidResult.OWN_LISTING;
        }
        EconomyProvider eco = provider(listing.currency());
        double min = minNextBid(listing);
        if (amount + 1.0E-6D < min) {
            bidder.sendMessage(messages.prefixed("auction.bid-too-low",
                    "min", eco.format(min)));
            return BidResult.TOO_LOW;
        }
        // 自己加价时只补差价，避免冻结金额反复进出邮箱
        double charge = amount;
        if (listing.hasBidder() && listing.bidderUuid().equals(bidder.getUniqueId())) {
            charge = amount - listing.bid();
        }
        if (charge <= 0.0D) {
            return BidResult.TOO_LOW;
        }
        if (!eco.has(bidder.getUniqueId(), charge)) {
            bidder.sendMessage(messages.prefixed("buy.not-enough-money",
                    "cost", eco.format(charge),
                    "balance", eco.format(eco.balance(bidder.getUniqueId()))));
            return BidResult.NOT_ENOUGH_MONEY;
        }
        if (!eco.withdraw(bidder.getUniqueId(), charge)) {
            return BidResult.NOT_ENOUGH_MONEY;
        }

        long now = System.currentTimeMillis();
        long newExpires = listing.expiresAt();
        int extend = plugin.configs().auctionExtendSeconds();
        if (extend > 0 && listing.expiresAt() - now <= extend * 1000L) {
            newExpires = now + extend * 1000L;
        }

        if (!database.updateBid(listingId, round(amount), bidder.getUniqueId(), bidder.getName(),
                newExpires, amount)) {
            eco.deposit(bidder.getUniqueId(), charge);
            return BidResult.NOT_FOUND;
        }

        if (listing.hasBidder() && !listing.bidderUuid().equals(bidder.getUniqueId())) {
            refundBidder(listing.bidderUuid(), listing.bid(), "出价被超越", listing.currency());
            Player previous = Bukkit.getPlayer(listing.bidderUuid());
            if (previous != null && previous.isOnline()) {
                previous.sendMessage(messages.prefixed("auction.outbid",
                        "item", listing.itemName()));
            }
        }

        bidder.sendMessage(messages.prefixed("auction.bid-success",
                "item", listing.itemName(),
                "amount", eco.format(amount)));
        plugin.records().log(RecordType.BID, bidder.getUniqueId(), bidder.getName(), listing.sellerUuid(),
                listing.sellerName(), listing.itemName(), listing.amount(), amount,
                listing.currency(), "出价");
        return BidResult.SUCCESS;
    }

    public PurchaseResult buyout(Player buyer, long listingId) {
        MessageManager messages = plugin.messages();
        Listing listing = database.findListing(listingId);
        if (listing == null || !listing.isActive() || listing.expiresAt() <= System.currentTimeMillis()) {
            return PurchaseResult.NOT_FOUND;
        }
        if (!listing.isAuction() || listing.buyout() <= 0.0D) {
            return PurchaseResult.NOT_FOUND;
        }
        if (listing.sellerUuid().equals(buyer.getUniqueId())) {
            return PurchaseResult.OWN_LISTING;
        }

        ItemStack item = ItemSerializer.decode(listing.itemData());
        if (item == null) {
            return PurchaseResult.NOT_FOUND;
        }
        item.setAmount(listing.amount());

        EconomyProvider eco = provider(listing.currency());
        Payment payment = payment(listing.buyout());
        if (!eco.has(buyer.getUniqueId(), payment.buyerPays())) {
            buyer.sendMessage(messages.prefixed("buy.not-enough-money",
                    "cost", eco.format(payment.buyerPays()),
                    "balance", eco.format(eco.balance(buyer.getUniqueId()))));
            return PurchaseResult.NOT_ENOUGH_MONEY;
        }
        if (!InvUtil.fits(buyer.getInventory(), item, item.getAmount())) {
            return PurchaseResult.INVENTORY_FULL;
        }
        if (!eco.withdraw(buyer.getUniqueId(), payment.buyerPays())) {
            return PurchaseResult.NOT_ENOUGH_MONEY;
        }
        if (!database.markSold(listingId, buyer.getUniqueId(), buyer.getName(), System.currentTimeMillis())) {
            eco.deposit(buyer.getUniqueId(), payment.buyerPays());
            return PurchaseResult.NOT_FOUND;
        }

        if (listing.hasBidder() && !listing.bidderUuid().equals(buyer.getUniqueId())) {
            refundBidder(listing.bidderUuid(), listing.bid(), "商品被一口价买走", listing.currency());
        } else if (listing.hasBidder()) {
            // 出价者本人一口价买下：把自己冻结的出价直接退回
            eco.deposit(buyer.getUniqueId(), listing.bid());
        }

        paymentToSeller(listing.sellerUuid(), payment.sellerGets(),
                "一口价售出 " + Items.displayName(item), listing.currency());
        InvUtil.giveOrDrop(buyer, item);

        buyer.sendMessage(messages.prefixed("auction.buyout-success",
                "item", Items.displayName(item),
                "amount", listing.amount(),
                "cost", eco.format(payment.buyerPays())));
        Player seller = Bukkit.getPlayer(listing.sellerUuid());
        if (seller != null && seller.isOnline()) {
            seller.sendMessage(messages.prefixed("mailbox.sold",
                    "item", Items.displayName(item),
                    "amount", eco.format(payment.sellerGets())));
        }
        plugin.records().log(RecordType.BUYOUT, buyer.getUniqueId(), buyer.getName(), listing.sellerUuid(),
                listing.sellerName(), listing.itemName(), listing.amount(), payment.buyerPays(),
                listing.currency(), "一口价");
        return PurchaseResult.SUCCESS;
    }

    private void refundBidder(UUID bidder, double amount, String note, String currency) {
        if (bidder == null || amount <= 0.0D) {
            return;
        }
        paymentToSeller(bidder, amount, note, currency);
        Player online = Bukkit.getPlayer(bidder);
        if (online != null && online.isOnline()) {
            online.sendMessage(plugin.messages().prefixed("auction.refunded",
                    "amount", plugin.economies().format(MoneyCurrency.byId(currency), amount)));
        }
    }

    private void paymentToSeller(UUID owner, double amount, String note, String currency) {
        if (owner == null || amount <= 0.0D) {
            return;
        }
        MailboxEntry entry = new MailboxEntry();
        entry.owner(owner);
        entry.type(MailboxEntry.Type.MONEY);
        entry.amount(round(amount));
        entry.currency(currency);
        entry.createdAt(System.currentTimeMillis());
        entry.note(note);
        database.insertMailbox(entry);
    }

    private void mailboxItem(UUID owner, String itemData, String note, String currency) {
        ItemStack item = ItemSerializer.decode(itemData);
        MailboxEntry entry = new MailboxEntry();
        entry.owner(owner);
        entry.type(MailboxEntry.Type.ITEM);
        entry.payload(itemData);
        entry.amount(item == null ? 1 : item.getAmount());
        entry.currency(currency);
        entry.createdAt(System.currentTimeMillis());
        entry.note(note);
        database.insertMailbox(entry);
    }

    // ------------------------------------------------------------------
    // 邮箱
    // ------------------------------------------------------------------

    public ClaimResult claim(Player player, long entryId) {
        return claim(player, entryId, true);
    }

    public ClaimResult claim(Player player, long entryId, boolean notify) {
        MessageManager messages = plugin.messages();
        MailboxEntry entry = database.findMailbox(entryId, player.getUniqueId());
        if (entry == null) {
            return ClaimResult.NOT_FOUND;
        }
        if (entry.type() == MailboxEntry.Type.MONEY) {
            if (!database.deleteMailbox(entryId, player.getUniqueId())) {
                return ClaimResult.NOT_FOUND;
            }
            EconomyProvider eco = provider(entry.currency());
            if (!eco.deposit(player.getUniqueId(), entry.amount())) {
                // 入账失败（经济插件拒绝）时把邮件放回去，避免钱凭空消失
                database.insertMailbox(entry);
                return ClaimResult.DB_ERROR;
            }
            if (notify) {
                player.sendMessage(messages.prefixed("mailbox.claimed-money",
                        "amount", eco.format(entry.amount())));
            }
            plugin.records().log(RecordType.CLAIM, player.getUniqueId(), player.getName(), null, null,
                    "钱款", 0, entry.amount(), entry.currency(), entry.note());
            return ClaimResult.SUCCESS;
        }

        ItemStack item = ItemSerializer.decode(entry.payload());
        if (item == null) {
            database.deleteMailbox(entryId, player.getUniqueId());
            return ClaimResult.DB_ERROR;
        }
        if (!InvUtil.fits(player.getInventory(), item, item.getAmount())) {
            return ClaimResult.INVENTORY_FULL;
        }
        if (!database.deleteMailbox(entryId, player.getUniqueId())) {
            return ClaimResult.NOT_FOUND;
        }
        InvUtil.giveOrDrop(player, item);
        if (notify) {
            player.sendMessage(messages.prefixed("mailbox.claimed-item",
                    "item", Items.displayName(item),
                    "amount", item.getAmount()));
        }
        return ClaimResult.SUCCESS;
    }

    /** 一键领取，返回成功领取的邮件数量。 */
    public int claimAll(Player player) {
        return claimAll(player, true);
    }

    public int claimAll(Player player, boolean notify) {
        int claimed = 0;
        List<MailboxEntry> entries = new ArrayList<>(database.allMailbox(player.getUniqueId()));
        for (MailboxEntry entry : entries) {
            ClaimResult result = claim(player, entry.id(), notify);
            if (result == ClaimResult.SUCCESS) {
                claimed++;
            }
        }
        return claimed;
    }

    public int mailboxCount(Player player) {
        return database.countMailbox(player.getUniqueId());
    }

    // ------------------------------------------------------------------
    // 统计
    // ------------------------------------------------------------------

    public record Stats(int active, int sold, int mailbox, int myListings, int myLimit,
                        double revenue, double spent,
                        java.util.Map<String, Double> revenueByCurrency,
                        java.util.Map<String, Double> spentByCurrency) {
    }

    public Stats stats(Player player) {
        UUID uuid = player.getUniqueId();
        return new Stats(
                database.totalActive(),
                database.totalSold(),
                database.countMailbox(uuid),
                database.countBySeller(uuid),
                listingLimit(player),
                database.revenue(uuid),
                database.spent(uuid),
                database.revenueByCurrency(uuid),
                database.spentByCurrency(uuid));
    }

    private double round(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }
}
