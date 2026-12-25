package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.model.Home;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 回收价一览（/worth）与家园列表（/homes）的箱子界面。 */
public final class ExtraGui implements Listener {

    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                GRID[index++] = 10 + row * 9 + col;
            }
        }
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public ExtraGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    // ==================================================================
    // 回收价一览
    // ==================================================================

    public void openWorth(Player player, int page) {
        Map<Material, Double> table = plugin.quickSell().priceTable();
        List<Material> items = new ArrayList<>(table.keySet());
        items.sort((a, b) -> Double.compare(table.getOrDefault(b, 0.0D), table.getOrDefault(a, 0.0D)));
        int maxPage = Math.max(0, (items.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));

        MenuHolder holder = new MenuHolder("worth", "WORTH");
        Inventory inventory = Ui.chest(holder, 54, "&8回收站 &7- &a物品单价");
        holder.page(current);
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= items.size()) {
                break;
            }
            Material material = items.get(index);
            double unit = table.getOrDefault(material, 0.0D);
            int owned = count(player, material);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6单价: &e" + plugin.economy().format(unit));
            lore.add("  &f&l▶ &6税后: &a" + plugin.economy().format(unit * (1.0D - taxOf())));
            lore.add("  &f&l▶ &6你背包里有: &e" + owned + " &7个");
            lore.add("  &f&l▶ &6全部卖出可得: &a"
                    + plugin.economy().format(unit * (1.0D - taxOf()) * owned));
            lore.add(Ui.SEP);
            lore.add(owned > 0 ? "  &f&l▶ &b点击卖出背包里的全部" : "  &7背包里没有这个物品");
            lore.add(Ui.SEP);
            ItemStack icon = Ui.icon(material, "&a&l" + prettyName(material), lore);
            inventory.setItem(GRID[i], icon);
        }

        inventory.setItem(4, Ui.icon(Material.EMERALD, "&a&l回收站", List.of(
                Ui.SEP,
                "  &f&l▶ &6收录物品: &e" + items.size() + " &7种",
                "  &f&l▶ &6税率: &e" + Math.round(taxOf() * 100) + "%",
                "  &f&l▶ &6点击物品即可整堆卖出",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "第 " + (current + 1) + " / " + (maxPage + 1) + " 页"));
        inventory.setItem(48, Ui.button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
        inventory.setItem(49, Ui.button(Material.HOPPER, "&6&l卖出手上物品", "把主手这一堆直接卖掉"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 家园列表
    // ==================================================================

    public void openHomes(Player player, int page) {
        List<Home> homes = plugin.homes().homes(player);
        int maxPage = Math.max(0, (homes.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));

        MenuHolder holder = new MenuHolder("homes", "HOMES");
        Inventory inventory = Ui.chest(holder, 54, "&8家园 &7- &d我的家");
        holder.page(current);
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= homes.size()) {
                break;
            }
            Home home = homes.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6世界: &e" + home.world);
            lore.add("  &f&l▶ &6坐标: &f" + Math.round(home.x) + ", " + Math.round(home.y) + ", " + Math.round(home.z));
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a左键传送");
            lore.add("  &f&l▶ &c右键删除");
            lore.add(Ui.SEP);
            ItemStack icon = Ui.icon(Material.RED_BED, "&d&l" + home.name, lore);
            inventory.setItem(GRID[i], icon);
        }

        inventory.setItem(4, Ui.icon(Material.RED_BED, "&d&l我的家", List.of(
                Ui.SEP,
                "  &f&l▶ &6已有: &e" + homes.size() + "&7/&e" + plugin.homes().maxHomes(player),
                "  &f&l▶ &6设置新家: &f/sethome <名字>",
                "  &f&l▶ &6左键传送 · 右键删除",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "第 " + (current + 1) + " / " + (maxPage + 1) + " 页"));
        inventory.setItem(48, Ui.button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
        inventory.setItem(49, Ui.button(Material.NAME_TAG, "&a&l设置新家", "把当前位置存成新家（聊天输入名字）"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 点击
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!"worth".equals(holder.owner()) && !"homes".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        int gridIndex = gridIndex(slot);
        if ("worth".equals(holder.owner())) {
            handleWorth(player, holder, gridIndex, slot);
        } else {
            handleHomes(player, holder, gridIndex, slot, event.isRightClick());
        }
    }

    private void handleWorth(Player player, MenuHolder holder, int gridIndex, int slot) {
        if (slot == 45) {
            openWorth(player, holder.page() - 1);
            return;
        }
        if (slot == 50) {
            openWorth(player, holder.page() + 1);
            return;
        }
        if (slot == 48) {
            plugin.menuGui().openHub(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) {
                msg.send(player, "&7你手上没有拿东西。");
                return;
            }
            player.performCommand("sell hand");
            openWorth(player, holder.page());
            return;
        }
        if (gridIndex < 0) {
            return;
        }
        Map<Material, Double> table = plugin.quickSell().priceTable();
        List<Material> items = new ArrayList<>(table.keySet());
        items.sort((a, b) -> Double.compare(table.getOrDefault(b, 0.0D), table.getOrDefault(a, 0.0D)));
        int index = holder.page() * GRID.length + gridIndex;
        if (index >= items.size()) {
            return;
        }
        Material material = items.get(index);
        int amount = count(player, material);
        if (amount <= 0) {
            msg.send(player, "&7背包里没有 " + material.name() + "。");
            return;
        }
        double unit = plugin.quickSell().netPrice(material);
        player.getInventory().removeItem(new ItemStack(material, amount));
        plugin.economy().deposit(player.getUniqueId(), unit * amount);
        msg.send(player, "&a卖出 &e" + amount + " &a个 " + material.name()
                + "，入账 &e" + plugin.economy().format(unit * amount));
        openWorth(player, holder.page());
    }

    private void handleHomes(Player player, MenuHolder holder, int gridIndex, int slot, boolean right) {
        if (slot == 45) {
            openHomes(player, holder.page() - 1);
            return;
        }
        if (slot == 50) {
            openHomes(player, holder.page() + 1);
            return;
        }
        if (slot == 48) {
            plugin.menuGui().openHub(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            plugin.prompts().ask(player, "&7输入新家的名字：", input -> {
                String name = input == null ? "" : input.trim();
                if (name.isEmpty()) {
                    plugin.msg().send(player, "&7已取消。");
                    return;
                }
                player.performCommand("sethome " + name);
            });
            return;
        }
        if (gridIndex < 0) {
            return;
        }
        List<Home> homes = plugin.homes().homes(player);
        int index = holder.page() * GRID.length + gridIndex;
        if (index >= homes.size()) {
            return;
        }
        Home home = homes.get(index);
        if (right) {
            plugin.homes().deleteHome(player, home.name);
            openHomes(player, holder.page());
            return;
        }
        Location location = plugin.homes().location(home);
        if (location == null) {
            msg.send(player, "&c家所在世界未加载。");
            return;
        }
        player.closeInventory();
        plugin.teleports().teleport(player, location, "家 " + home.name);
        msg.send(player, "&a正在传送到家 &f" + home.name + "&a。");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder
                && ("worth".equals(holder.owner()) || "homes".equals(holder.owner()))) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------

    private static int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    private static int count(Player player, Material material) {
        int total = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == material) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    private static String prettyName(Material material) {
        String name = material.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        return name.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + name.substring(1);
    }

    private double taxOf() {
        return Math.max(0.0D, Math.min(1.0D, plugin.getConfig().getDouble("worth.tax", 0.05D)));
    }
}