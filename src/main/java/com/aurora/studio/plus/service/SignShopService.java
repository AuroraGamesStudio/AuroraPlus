package com.aurora.studio.plus.service;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.SignShop;
import com.aurora.studio.plus.util.ItemSerializer;
import com.aurora.studio.plus.util.Items;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 牌子商店：第一行 [市场]，第二行单价，第三行数量（留空取手上数量）。
 */
public final class SignShopService {

    private final AuroraPlusPlugin plugin;

    public SignShopService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public enum CreateResult {
        SUCCESS, DISABLED, NO_ITEM, BLOCKED, BAD_PRICE, BAD_AMOUNT, EXISTING
    }

    public CreateResult create(Player owner, Sign sign, String[] lines) {
        if (!plugin.configs().signShopEnabled()) {
            return CreateResult.DISABLED;
        }
        if (plugin.db().findSignShop(sign.getWorld().getName(), sign.getX(), sign.getY(), sign.getZ()) != null) {
            return CreateResult.EXISTING;
        }
        ItemStack hand = owner.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return CreateResult.NO_ITEM;
        }
        if (plugin.configs().isBlocked(hand.getType())) {
            return CreateResult.BLOCKED;
        }

        double price;
        try {
            price = parsePrice(lines.length > 1 ? lines[1] : "");
        } catch (NumberFormatException ex) {
            return CreateResult.BAD_PRICE;
        }
        if (price <= 0) {
            return CreateResult.BAD_PRICE;
        }
        if (price < plugin.configs().minPrice() || price > plugin.configs().maxPrice()) {
            return CreateResult.BAD_PRICE;
        }

        int amount = hand.getAmount();
        if (lines.length > 2 && !lines[2].isBlank()) {
            try {
                amount = Integer.parseInt(lines[2].replaceAll("[^0-9]", ""));
            } catch (NumberFormatException ex) {
                return CreateResult.BAD_AMOUNT;
            }
        }
        amount = Math.min(Math.max(1, amount), hand.getAmount());

        ItemStack unit = hand.clone();
        unit.setAmount(1);

        SignShop shop = new SignShop();
        shop.world(sign.getWorld().getName());
        shop.x(sign.getX());
        shop.y(sign.getY());
        shop.z(sign.getZ());
        shop.ownerUuid(owner.getUniqueId());
        shop.ownerName(owner.getName());
        shop.itemData(ItemSerializer.encode(unit));
        shop.itemName(Items.searchKey(unit));
        shop.amount(amount);
        shop.price(Math.round(price * 100.0D) / 100.0D);
        shop.currency(plugin.economies().parseToken(priceToken(lines.length > 1 ? lines[1] : "")).id());
        shop.active(true);
        shop.createdAt(System.currentTimeMillis());
        if (plugin.db().insertSignShop(shop) <= 0) {
            return CreateResult.NO_ITEM;
        }

        if (amount >= hand.getAmount()) {
            owner.getInventory().setItemInMainHand(null);
        } else {
            hand.setAmount(hand.getAmount() - amount);
        }
        // 服务器会在事件返回后套用玩家输入的原始文字，延后一 tick 再重绘
        org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> render(shop));
        return CreateResult.SUCCESS;
    }

    public void render(SignShop shop) {
        Block block = shopBlock(shop);
        if (block == null || !(block.getState() instanceof Sign sign)) {
            return;
        }
        String symbol = plugin.economies().symbol(shop.currencyType());
        sign.setLine(0, "§1[§6市场§1]");
        sign.setLine(1, shop.itemName().length() > 15
                ? shop.itemName().substring(0, 15) : shop.itemName());
        sign.setLine(2, symbol + trimNumber(shop.price()));
        sign.setLine(3, shop.active() ? "§a库存 " + shop.amount() : "§c已售罄");
        sign.update();
    }

    public Block shopBlock(SignShop shop) {
        org.bukkit.World world = org.bukkit.Bukkit.getWorld(shop.world());
        return world == null ? null : world.getBlockAt(shop.x(), shop.y(), shop.z());
    }

    public boolean purchase(Player buyer, SignShop shop) {
        if (shop == null || !shop.active() || shop.amount() <= 0) {
            buyer.sendMessage(plugin.messages().prefixed("signshop.sold-out"));
            return false;
        }
        if (shop.ownerUuid().equals(buyer.getUniqueId())) {
            buyer.sendMessage(plugin.messages().prefixed("buy.own"));
            return false;
        }
        ItemStack item = ItemSerializer.decode(shop.itemData());
        if (item == null) {
            return false;
        }
        item.setAmount(shop.amount());
        double total = Math.round(shop.price() * shop.amount() * 100.0D) / 100.0D;
        EconomyProvider eco = plugin.economies().get(shop.currencyType());
        if (!eco.has(buyer.getUniqueId(), total)) {
            buyer.sendMessage(plugin.messages().prefixed("buy.not-enough-money",
                    "cost", eco.format(total),
                    "balance", eco.format(eco.balance(buyer.getUniqueId()))));
            return false;
        }
        if (!com.aurora.studio.plus.util.InvUtil.fits(buyer.getInventory(), item, item.getAmount())) {
            buyer.sendMessage(plugin.messages().prefixed("buy.inventory-full"));
            return false;
        }
        if (!eco.withdraw(buyer.getUniqueId(), total)) {
            return false;
        }

        MarketService.Payment payment = plugin.market().payment(total);
        com.aurora.studio.plus.model.MailboxEntry payout = new com.aurora.studio.plus.model.MailboxEntry();
        payout.owner(shop.ownerUuid());
        payout.type(com.aurora.studio.plus.model.MailboxEntry.Type.MONEY);
        payout.amount(payment.sellerGets());
        payout.currency(shop.currency());
        payout.createdAt(System.currentTimeMillis());
        payout.note("牌子商店售出 " + shop.itemName() + " x" + shop.amount());
        plugin.db().insertMailbox(payout);

        com.aurora.studio.plus.util.InvUtil.giveOrDrop(buyer, item);
        shop.amount(0);
        shop.active(false);
        plugin.db().updateSignShop(shop);
        render(shop);

        plugin.records().log(com.aurora.studio.plus.model.RecordType.BOUGHT, buyer.getUniqueId(), buyer.getName(),
                shop.ownerUuid(), shop.ownerName(), shop.itemName(), item.getAmount(), payment.buyerPays(),
                shop.currency(), "牌子商店");
        buyer.sendMessage(plugin.messages().prefixed("signshop.bought",
                "item", shop.itemName(), "amount", item.getAmount(), "cost", eco.format(payment.buyerPays())));
        return true;
    }

    /** 破坏或删除牌子：把剩余库存退回主人邮箱。 */
    public void remove(SignShop shop, boolean returnStock) {
        if (returnStock && shop.amount() > 0) {
            ItemStack item = ItemSerializer.decode(shop.itemData());
            if (item != null) {
                item.setAmount(shop.amount());
                com.aurora.studio.plus.model.MailboxEntry entry = new com.aurora.studio.plus.model.MailboxEntry();
                entry.owner(shop.ownerUuid());
                entry.type(com.aurora.studio.plus.model.MailboxEntry.Type.ITEM);
                entry.payload(shop.itemData());
                entry.amount(shop.amount());
                entry.currency(shop.currency());
                entry.createdAt(System.currentTimeMillis());
                entry.note("牌子商店下架返还");
                plugin.db().insertMailbox(entry);
            }
        }
        plugin.db().deleteSignShop(shop.id());
    }

    public List<SignShop> of(Player player) {
        return plugin.db().signShops(player.getUniqueId());
    }

    private double parsePrice(String line) {
        String cleaned = line.replaceAll("[^0-9.]", "");
        if (cleaned.isEmpty()) {
            return -1;
        }
        return Double.parseDouble(cleaned);
    }

    private String priceToken(String line) {
        return line.replaceAll("[0-9.]", "").trim();
    }

    private String trimNumber(double value) {
        if (value == Math.floor(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }
}
