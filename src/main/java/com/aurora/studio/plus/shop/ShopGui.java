package com.aurora.studio.plus.shop;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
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
import java.util.Locale;

/** 系统商店：分类页 → 物品页，左键买 1 个、Shift 左键买一组、右键卖 1 个。 */
public final class ShopGui implements Listener {

    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                GRID[index++] = 10 + row * 9 + col;
            }
        }
    }

    public record Offer(Material material, double buy, double sell) {
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public ShopGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        ensureDefaults();
    }

    /** 老配置里没有 shop 段时，把 jar 里的默认商店并进 config.yml，开箱即用。 */
    private void ensureDefaults() {
        if (plugin.getConfig().getConfigurationSection("shop.categories") != null) {
            return;
        }
        try (java.io.InputStream stream = plugin.getResource("shop-default.yml")) {
            if (stream == null) {
                return;
            }
            org.bukkit.configuration.file.YamlConfiguration defaults =
                    org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                            new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            for (String key : defaults.getKeys(true)) {
                if (!defaults.isConfigurationSection(key)) {
                    plugin.getConfig().set(key, defaults.get(key));
                }
            }
            plugin.saveConfig();
            plugin.getLogger().info("已把默认系统商店配置写入 config.yml（shop 段）");
        } catch (Throwable throwable) {
            plugin.getLogger().warning("写入默认商店配置失败：" + throwable.getMessage());
        }
    }

    private ConfigurationSection categories() {
        return plugin.getConfig().getConfigurationSection("shop.categories");
    }

    private List<String> categoryIds() {
        ConfigurationSection section = categories();
        List<String> ids = section == null ? new ArrayList<>() : new ArrayList<>(section.getKeys(false));
        ids.sort(String::compareTo);
        return ids;
    }

    public List<Offer> offers(String category) {
        List<Offer> offers = new ArrayList<>();
        ConfigurationSection section = categories();
        if (section == null) {
            return offers;
        }
        ConfigurationSection node = section.getConfigurationSection(category);
        if (node == null) {
            return offers;
        }
        ConfigurationSection items = node.getConfigurationSection("items");
        if (items == null) {
            return offers;
        }
        for (String key : items.getKeys(false)) {
            Material material = Material.matchMaterial(key.toUpperCase(Locale.ROOT));
            if (material == null) {
                continue;
            }
            ConfigurationSection entry = items.getConfigurationSection(key);
            double buy;
            double sell;
            if (entry != null) {
                buy = entry.getDouble("buy", 0.0D);
                sell = entry.getDouble("sell", 0.0D);
            } else {
                buy = items.getDouble(key, 0.0D);
                sell = 0.0D;
            }
            offers.add(new Offer(material, buy, sell));
        }
        return offers;
    }

    /** 网页商城用：全部商店分类 ID。 */
    public List<String> categoryList() {
        return categoryIds();
    }

    /** 网页商城用：分类显示名（去掉颜色代码）。 */
    public String categoryName(String id) {
        ConfigurationSection section = categories();
        ConfigurationSection node = section == null ? null : section.getConfigurationSection(id);
        String name = node == null ? id : node.getString("name", id);
        return org.bukkit.ChatColor.stripColor(com.aurora.studio.plus.util.Text.color(name));
    }

    /** 网页商城用：分类图标材质名。 */
    public String categoryIcon(String id) {
        ConfigurationSection section = categories();
        ConfigurationSection node = section == null ? null : section.getConfigurationSection(id);
        return node == null ? "CHEST" : node.getString("icon", "CHEST").toUpperCase(Locale.ROOT);
    }

    // ==================================================================
    // 页面
    // ==================================================================

    public void openCategories(Player player) {
        List<String> ids = categoryIds();
        MenuHolder holder = new MenuHolder("shop", "CATEGORY");
        Inventory inventory = Ui.chest(holder, 54, "&8系统商店 &7- &b极光Plus");
        Ui.frame(inventory);

        ConfigurationSection section = categories();
        for (int i = 0; i < ids.size() && i < GRID.length; i++) {
            String id = ids.get(i);
            ConfigurationSection node = section.getConfigurationSection(id);
            String name = node == null ? id : node.getString("name", id);
            Material icon = node == null ? Material.CHEST
                    : Material.matchMaterial(node.getString("icon", "CHEST").toUpperCase(Locale.ROOT));
            List<Offer> offers = offers(id);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6商品数: &e" + offers.size());
            lore.add("  &f&l▶ &b点击进入");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(icon == null ? Material.CHEST : icon, "&e&l" + name, lore));
        }

        inventory.setItem(4, Ui.icon(Material.EMERALD, "&b&l系统商店", List.of(
                Ui.SEP,
                "  &f&l▶ &6分类: &e" + ids.size() + " &7个",
                "  &f&l▶ &6我的余额: &e" + plugin.economy().format(plugin.economy().balance(player.getUniqueId())),
                "  &f&l▶ &7左键买 / Shift 左键买一组 / 右键卖",
                Ui.SEP)));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openItems(Player player, String category, int page) {
        List<Offer> offers = offers(category);
        int maxPage = Math.max(0, (offers.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));
        ConfigurationSection section = categories();
        ConfigurationSection node = section == null ? null : section.getConfigurationSection(category);
        String name = node == null ? category : node.getString("name", category);

        MenuHolder holder = new MenuHolder("shop", "ITEMS");
        Inventory inventory = Ui.chest(holder, 54, "&8系统商店 &7- &b" + name);
        holder.page(current);
        holder.targetName(category);
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= offers.size()) {
                break;
            }
            Offer offer = offers.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            if (offer.buy() > 0.0D) {
                lore.add("  &f&l▶ &6买入价: &e" + plugin.economy().format(offer.buy()) + " &7/ 个");
            } else {
                lore.add("  &f&l▶ &6买入价: &c不出售");
            }
            if (offer.sell() > 0.0D) {
                lore.add("  &f&l▶ &6回收价: &a" + plugin.economy().format(offer.sell()) + " &7/ 个");
            } else {
                lore.add("  &f&l▶ &6回收价: &7不收");
            }
            lore.add("&7  ──────────");
            lore.add("  &f左键 &7买 1 个");
            lore.add("  &fShift+左键 &7买 1 组");
            lore.add("  &f右键 &7卖 1 个");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(offer.material(), "&f&l" + offer.material().name(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.EMERALD, "&b&l" + name, List.of(
                Ui.SEP,
                "  &f&l▶ &6商品: &e" + offers.size() + " &7种",
                "  &f&l▶ &6余额: &e" + plugin.economy().format(plugin.economy().balance(player.getUniqueId())),
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(48, Ui.button(Material.BARRIER, "&c&l返回分类", "回到商店首页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 交易
    // ==================================================================

    private void buy(Player player, Offer offer, int amount) {
        if (offer.buy() <= 0.0D) {
            msg.send(player, "&c这个商品不出售。");
            return;
        }
        double cost = offer.buy() * amount;
        if (!plugin.economy().has(player.getUniqueId(), cost)) {
            msg.send(player, "&c余额不足，需要 &e" + plugin.economy().format(cost));
            return;
        }
        ItemStack stack = new ItemStack(offer.material(), amount);
        var leftover = player.getInventory().addItem(stack);
        int delivered = amount - leftover.values().stream().mapToInt(ItemStack::getAmount).sum();
        if (delivered <= 0) {
            msg.send(player, "&c背包满了，先腾点位置。");
            return;
        }
        double real = offer.buy() * delivered;
        plugin.economy().withdraw(player.getUniqueId(), real);
        msg.send(player, "&a购买 &e" + delivered + " &a个 " + offer.material().name()
                + "，花费 &e" + plugin.economy().format(real));
        openItems(player, currentCategory(player), currentPage(player));
    }

    private void sell(Player player, Offer offer) {
        if (offer.sell() <= 0.0D) {
            msg.send(player, "&7这个商品系统不收。");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != offer.material() || hand.getAmount() <= 0) {
            msg.send(player, "&c把要卖的东西拿在手上再点。");
            return;
        }
        int amount = hand.getAmount();
        double income = offer.sell() * amount;
        hand.setAmount(0);
        player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
        plugin.economy().deposit(player.getUniqueId(), income);
        msg.send(player, "&a卖出 &e" + amount + " &a个 " + offer.material().name()
                + "，获得 &e" + plugin.economy().format(income));
        openItems(player, currentCategory(player), currentPage(player));
    }

    private final java.util.Map<java.util.UUID, String> currentCategory = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<java.util.UUID, Integer> currentPageMap = new java.util.concurrent.ConcurrentHashMap<>();

    private String currentCategory(Player player) {
        return currentCategory.getOrDefault(player.getUniqueId(), "");
    }

    private int currentPage(Player player) {
        return currentPageMap.getOrDefault(player.getUniqueId(), 0);
    }

    // ==================================================================
    // 事件
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof MenuHolder holder) || !"shop".equals(holder.owner())) {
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
        if ("CATEGORY".equals(holder.view())) {
            int index = gridIndex(slot);
            if (index >= 0) {
                List<String> ids = categoryIds();
                if (index < ids.size()) {
                    currentCategory.put(player.getUniqueId(), ids.get(index));
                    currentPageMap.put(player.getUniqueId(), 0);
                    openItems(player, ids.get(index), 0);
                }
                return;
            }
            if (slot == 53) {
                player.closeInventory();
            }
            return;
        }
        int index = gridIndex(slot);
        if (index >= 0) {
            List<Offer> offers = offers(holder.targetName());
            int target = holder.page() * GRID.length + index;
            if (target >= offers.size()) {
                return;
            }
            Offer offer = offers.get(target);
            currentCategory.put(player.getUniqueId(), holder.targetName());
            currentPageMap.put(player.getUniqueId(), holder.page());
            if (event.isRightClick()) {
                sell(player, offer);
            } else {
                int amount = event.isShiftClick() ? Math.max(1, offer.material().getMaxStackSize()) : 1;
                buy(player, offer, amount);
            }
            return;
        }
        switch (slot) {
            case 45 -> openItems(player, holder.targetName(), holder.page() - 1);
            case 50 -> openItems(player, holder.targetName(), holder.page() + 1);
            case 48 -> openCategories(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder
                && "shop".equals(holder.owner())) {
            event.setCancelled(true);
        }
    }

    private static int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }
}