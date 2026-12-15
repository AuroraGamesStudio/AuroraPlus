package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** 起床战争商店：用铁锭/金锭买装备和方块。 */
public final class BedwarsShop implements Listener {

    private static final class Entry {
        final Material item;
        final int amount;
        final String name;
        final Material currency;
        final int cost;

        Entry(Material item, int amount, String name, Material currency, int cost) {
            this.item = item;
            this.amount = amount;
            this.name = name;
            this.currency = currency;
            this.cost = cost;
        }
    }

    private static final List<Entry> ITEMS = List.of(
            new Entry(Material.IRON_SWORD, 1, "铁剑", Material.IRON_INGOT, 24),
            new Entry(Material.DIAMOND_SWORD, 1, "钻石剑", Material.GOLD_INGOT, 7),
            new Entry(Material.IRON_PICKAXE, 1, "铁镐", Material.IRON_INGOT, 12),
            new Entry(Material.IRON_CHESTPLATE, 1, "铁胸甲", Material.IRON_INGOT, 20),
            new Entry(Material.WHITE_WOOL, 16, "羊毛 x16", Material.IRON_INGOT, 4),
            new Entry(Material.OAK_PLANKS, 12, "木板 x12", Material.IRON_INGOT, 8),
            new Entry(Material.GOLDEN_APPLE, 3, "金苹果 x3", Material.GOLD_INGOT, 8),
            new Entry(Material.TNT, 1, "TNT x1", Material.GOLD_INGOT, 6),
            new Entry(Material.ENDER_PEARL, 1, "末影珍珠", Material.GOLD_INGOT, 4));

    private final AuroraPlusPlugin plugin;

    public BedwarsShop(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean open(Player player) {
        MinigameManager.Session session = plugin.minigames().sessionOf(player);
        if (session == null || session.arena.type() != GameType.BEDWARS) {
            plugin.msg().send(player, "&c只有起床战争里才能打开这个商店。");
            return false;
        }
        Inventory inventory = Ui.chest(new MenuHolder("mgshop", "bedwars"), 27,
                "&8起床战争商店");
        int slot = 10;
        for (Entry entry : ITEMS) {
            String currency = entry.currency == Material.IRON_INGOT ? "铁锭" : "金锭";
            inventory.setItem(slot++, Ui.icon(entry.item, "&e&l" + entry.name, List.of(
                    Ui.SEP,
                    "  &f&l▶ &7价格: &f" + entry.cost + " 个" + currency,
                    "  &f&l▶ &7手里: &f" + count(player, entry.currency) + " 个",
                    Ui.SEP,
                    "  &a点击购买")));
            if (slot == 17) {
                slot = 19;
            }
        }
        inventory.setItem(26, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
        return true;
    }

    private int count(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == material) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private void take(Player player, Material material, int amount) {
        int left = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() != material) {
                continue;
            }
            int take = Math.min(left, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            left -= take;
            if (stack.getAmount() <= 0) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"mgshop".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) {
            return;
        }
        if (slot == 26) {
            player.closeInventory();
            return;
        }
        Entry entry = null;
        int index = 0;
        int mapped = slot;
        if (slot >= 19) {
            mapped = slot - 2;
        }
        index = mapped - 10;
        if (index >= 0 && index < ITEMS.size() && (slot < 17 || slot >= 19)) {
            entry = ITEMS.get(index);
        }
        if (entry == null) {
            return;
        }
        if (count(player, entry.currency) < entry.cost) {
            plugin.msg().send(player, "&c材料不够，需要 " + entry.cost + " 个"
                    + (entry.currency == Material.IRON_INGOT ? "铁锭" : "金锭") + "。");
            return;
        }
        take(player, entry.currency, entry.cost);
        player.getInventory().addItem(new ItemStack(entry.item, entry.amount));
        plugin.msg().send(player, "&a已购买 &f" + entry.name);
        open(player);
    }
}
