package com.aurora.studio.plus.menu;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.TimeUtil;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家管理面板：/players 列出在线玩家，点头像进入操作页（踢人、封禁、禁言、警告、
 * 传送、看背包、看末影箱、清空背包、给钱、关监狱）。
 */
public final class PlayerPanel implements Listener {

    private final AuroraPlusPlugin plugin;
    /** 点击按钮主动离开编辑界面（关闭 / 返回操作页）时不自动回到操作页 */
    private final java.util.Set<UUID> skipReopen = ConcurrentHashMap.newKeySet();

    public PlayerPanel(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------
    //  列表
    // ------------------------------------------------------------------
    public void open(Player admin, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int perPage = 28;
        int maxPage = Math.max(0, (online.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("panel", "LIST");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8玩家管理 &7- &b在线 " + online.size());
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= online.size()) {
                break;
            }
            Player target = online.get(index);
            int slot = 10 + (i / 7) * 9 + (i % 7);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6血量: &f" + Math.round(target.getHealth()) + "/20");
            lore.add("  &f&l▶ &6模式: &f" + target.getGameMode().name());
            lore.add("  &f&l▶ &6世界: &f" + target.getWorld().getName());
            lore.add("  &f&l▶ &6余额: &f" + plugin.economy().format(plugin.economy().balance(target.getUniqueId())));
            lore.add("  &f&l▶ &7点击进行管理");
            lore.add(Ui.SEP);
            inventory.setItem(slot, Ui.head(target, "&e&l" + target.getName(), lore));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        admin.openInventory(inventory);
    }

    private void openActions(Player admin, Player target, int page) {
        MenuHolder holder = new MenuHolder("panel", "ACTIONS");
        holder.page(page);
        holder.target(target.getUniqueId());
        holder.targetName(target.getName());
        Inventory inventory = Ui.chest(holder, 54, "&8管理 &7- &e" + target.getName());
        Ui.frame(inventory);
        inventory.setItem(4, Ui.head(target, "&e&l" + target.getName(), List.of(
                Ui.SEP,
                "  &f&l▶ &6余额: &f" + plugin.economy().format(plugin.economy().balance(target.getUniqueId())),
                "  &f&l▶ &6模式: &f" + target.getGameMode().name(),
                "  &f&l▶ &6世界: &f" + target.getWorld().getName(),
                Ui.SEP)));
        inventory.setItem(10, Ui.button(Material.IRON_BOOTS, "&c&l踢出服务器", "把他踢下线"));
        inventory.setItem(11, Ui.button(Material.IRON_DOOR, "&4&l封禁 1 天", "点错可以 /unban"));
        inventory.setItem(12, Ui.button(Material.BELL, "&6&l禁言 10 分钟", "不能说话但仍可游戏"));
        inventory.setItem(13, Ui.button(Material.PAPER, "&e&l警告一次", "记录一条警告"));
        inventory.setItem(14, Ui.button(Material.ENDER_PEARL, "&b&l传送到他那", "自己过去"));
        inventory.setItem(15, Ui.button(Material.LEAD, "&b&l把他拉过来", "拉到自己身边"));
        inventory.setItem(19, Ui.button(Material.CHEST, "&a&l打开背包", "打开对方真实背包，可以直接拿取/放入"));
        inventory.setItem(20, Ui.button(Material.ENDER_CHEST, "&5&l打开末影箱", "打开对方真实末影箱，可以直接拿取/放入"));
        inventory.setItem(21, Ui.button(Material.LAVA_BUCKET, "&c&l清空背包", "东西会直接消失"));
        inventory.setItem(22, Ui.button(Material.GOLD_INGOT, "&6&l给 1000 金币", "从服务器国库出"));
        inventory.setItem(23, Ui.button(Material.IRON_BARS, "&7&l关监狱 30 分钟", "需要先 /setjail"));
        inventory.setItem(24, Ui.button(Material.NAME_TAG, "&f&l改游戏模式", "依次切换 生存/创造/冒险/旁观"));
        inventory.setItem(28, Ui.button(Material.COOKIE, "&a&l回满血+喂饱", "顺手治疗"));
        inventory.setItem(31, Ui.button(Material.ARROW, "&7&l返回列表", "回到在线玩家"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        admin.openInventory(inventory);
    }

    /**
     * 打开可编辑的背包 / 末影箱镜像界面：上方 54 格与对方真实背包实时对应，
     * 管理员可以直接拿取、放入、拖动；每次操作后 1 tick 回写对方真实背包。
     */
    private void openItems(Player admin, Player target, boolean ender) {
        MenuHolder holder = new MenuHolder("panel", ender ? "ENDER" : "INV");
        holder.target(target.getUniqueId());
        holder.targetName(target.getName());
        Inventory inventory = Ui.chest(holder, 54, "&8" + (ender ? "末影箱" : "背包")
                + " &7- &e" + target.getName() + " &7(可编辑)");
        ItemStack pane = Ui.filler();
        for (int i = 0; i < 54; i++) {
            if (!isItemSlot(ender, i) && i != 49 && i != 53) {
                inventory.setItem(i, pane);
            }
        }
        if (ender) {
            for (int i = 0; i < 27; i++) {
                inventory.setItem(9 + i, target.getEnderChest().getItem(i));
            }
        } else {
            ItemStack[] armor = target.getInventory().getArmorContents();
            for (int i = 0; i < 4; i++) {
                inventory.setItem(i, armor[i]);
            }
            inventory.setItem(4, target.getInventory().getItemInOffHand());
            ItemStack[] storage = target.getInventory().getStorageContents();
            for (int i = 0; i < 27 && i + 9 < storage.length; i++) {
                inventory.setItem(9 + i, storage[9 + i]);
            }
            for (int i = 0; i < 9 && i < storage.length; i++) {
                inventory.setItem(36 + i, storage[i]);
            }
        }
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回操作页", "回到 " + target.getName() + " 的操作页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        admin.openInventory(inventory);
        plugin.msg().send(admin, "&a正在编辑 &f" + target.getName() + " &a的" + (ender ? "末影箱" : "背包")
                + "&7（可以直接拿取/放入，关闭界面后回到操作页）");
    }

    /** 供 /invsee 命令调用：打开可编辑的背包 / 末影箱镜像界面。 */
    public void openInventory(Player admin, Player target, boolean ender) {
        openItems(admin, target, ender);
    }

    /** 镜像界面里允许操作的槽位。 */
    private static boolean isItemSlot(boolean ender, int slot) {
        if (ender) {
            return slot >= 9 && slot <= 35;
        }
        return (slot >= 0 && slot <= 4) || (slot >= 9 && slot <= 44);
    }

    /** 把镜像界面内容回写到对方真实背包 / 末影箱。 */
    private void syncItems(MenuHolder holder) {
        Player target = holder.target() == null ? null : Bukkit.getPlayer(holder.target());
        Inventory top = holder.getInventory();
        if (target == null || top == null) {
            return;
        }
        if ("ENDER".equals(holder.view())) {
            for (int i = 0; i < 27; i++) {
                target.getEnderChest().setItem(i, top.getItem(9 + i));
            }
            return;
        }
        ItemStack[] armor = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            armor[i] = top.getItem(i);
        }
        target.getInventory().setArmorContents(armor);
        target.getInventory().setItemInOffHand(top.getItem(4));
        ItemStack[] storage = new ItemStack[36];
        for (int i = 0; i < 27; i++) {
            storage[9 + i] = top.getItem(9 + i);
        }
        for (int i = 0; i < 9; i++) {
            storage[i] = top.getItem(36 + i);
        }
        target.getInventory().setStorageContents(storage);
    }

    /** 关闭对方的背包/末影箱后，回写并延迟 1 tick 回到该玩家的操作页（点"关闭"或"返回"时不回）。 */
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)
                || !"panel".equals(holder.owner())) {
            return;
        }
        if (!"INV".equals(holder.view()) && !"ENDER".equals(holder.view())) {
            return;
        }
        syncItems(holder);
        if (!(event.getPlayer() instanceof Player admin)) {
            return;
        }
        if (skipReopen.remove(admin.getUniqueId())) {
            return;
        }
        Player target = holder.target() == null ? null : Bukkit.getPlayer(holder.target());
        if (target == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (admin.isOnline()) {
                openActions(admin, target, 0);
            }
        });
    }

    @EventHandler
    public void onDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"panel".equals(holder.owner())) {
            return;
        }
        boolean editable = "INV".equals(holder.view()) || "ENDER".equals(holder.view());
        if (!editable) {
            event.setCancelled(true);
            return;
        }
        boolean ender = "ENDER".equals(holder.view());
        for (int slot : event.getRawSlots()) {
            if (slot < 54 && !isItemSlot(ender, slot)) {
                event.setCancelled(true);
                return;
            }
        }
        Bukkit.getScheduler().runTask(plugin, () -> syncItems(holder));
    }

    // ------------------------------------------------------------------
    //  点击
    // ------------------------------------------------------------------
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"panel".equals(holder.owner())) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player admin)) {
            return;
        }
        // 可编辑的背包 / 末影箱：不取消点击，只拦截按钮与装饰格，操作后回写真实背包
        if ("INV".equals(holder.view()) || "ENDER".equals(holder.view())) {
            boolean ender = "ENDER".equals(holder.view());
            int raw = event.getRawSlot();
            if (raw >= 0 && raw < 54) {
                if (!isItemSlot(ender, raw)) {
                    event.setCancelled(true);
                    if (raw == 53) {
                        skipReopen.add(admin.getUniqueId());
                        admin.closeInventory();
                    } else if (raw == 49) {
                        syncItems(holder);
                        skipReopen.add(admin.getUniqueId());
                        Player target = holder.target() == null ? null : Bukkit.getPlayer(holder.target());
                        if (target != null) {
                            openActions(admin, target, 0);
                        } else {
                            admin.closeInventory();
                        }
                    }
                    return;
                }
            }
            Bukkit.getScheduler().runTask(plugin, () -> syncItems(holder));
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 53) {
            admin.closeInventory();
            return;
        }
        Player target = holder.target() == null ? null : Bukkit.getPlayer(holder.target());
        switch (holder.view()) {
            case "LIST" -> {
                if (slot == 45 || slot == 50) {
                    open(admin, holder.page() + (slot == 45 ? -1 : 1));
                    return;
                }
                int index = gridIndex(slot);
                if (index < 0) {
                    return;
                }
                List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
                int targetIndex = holder.page() * 28 + index;
                if (targetIndex >= online.size()) {
                    return;
                }
                openActions(admin, online.get(targetIndex), 0);
            }
            case "ACTIONS" -> {
                if (target == null) {
                    plugin.msg().send(admin, "&c玩家已经下线了。");
                    open(admin, 0);
                    return;
                }
                if (slot == 31) {
                    open(admin, 0);
                    return;
                }
                actions(admin, target, slot);
            }
            default -> {
            }
        }
    }

    private void actions(Player admin, Player target, int slot) {
        switch (slot) {
            case 10 -> {
                target.kick(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                        .legacyAmpersand().deserialize("&c你被管理员踢出服务器。"));
                plugin.msg().send(admin, "&a已踢出 &f" + target.getName());
            }
            case 11 -> {
                if (plugin.banSystem() == null) {
                    plugin.msg().send(admin, "&c封禁功能没开启。");
                    return;
                }
                plugin.banSystem().ban(target, 24 * 60 * 60 * 1000L, "管理员封禁", admin.getName());
                plugin.msg().send(admin, "&a已封禁 &f" + target.getName() + " &a1 天。");
            }
            case 12 -> {
                if (plugin.adminTools() == null) {
                    plugin.msg().send(admin, "&c禁言功能没开启。");
                    return;
                }
                plugin.adminTools().mute(target, 10L, "管理员禁言", admin.getName());
                plugin.msg().send(admin, "&a已禁言 &f" + target.getName() + " &a10 分钟。");
            }
            case 13 -> {
                if (plugin.adminTools() == null) {
                    return;
                }
                int total = plugin.adminTools().warn(target, "管理员警告", admin.getName());
                plugin.msg().send(admin, "&a已警告 &f" + target.getName() + "&a，累计 &e" + total + " &a次。");
            }
            case 14 -> {
                admin.teleport(target.getLocation());
                plugin.msg().send(admin, "&a已传送到 &f" + target.getName());
                admin.closeInventory();
            }
            case 15 -> {
                target.teleport(admin.getLocation());
                plugin.msg().send(admin, "&a已把 &f" + target.getName() + " &a拉过来。");
                admin.closeInventory();
            }
            case 19 -> openItems(admin, target, false);
            case 20 -> openItems(admin, target, true);
            case 21 -> {
                target.getInventory().clear();
                plugin.msg().send(admin, "&c已清空 &f" + target.getName() + " &c的背包。");
                plugin.msg().send(target, "&c你的背包被管理员清空了。");
            }
            case 22 -> {
                if (plugin.economy().balance(com.aurora.studio.plus.economy.Treasury.account()) < 1000.0) {
                    plugin.msg().send(admin, "&c国库余额不足。");
                    return;
                }
                plugin.economy().withdraw(com.aurora.studio.plus.economy.Treasury.account(), 1000.0);
                plugin.economy().deposit(target.getUniqueId(), 1000.0);
                plugin.msg().send(admin, "&a已给 &f" + target.getName() + " &a1000 金币（从国库支出）。");
                plugin.msg().send(target, "&a管理员给了你 &e1000 &a金币。");
            }
            case 23 -> {
                if (plugin.jail() == null) {
                    plugin.msg().send(admin, "&c监狱功能没开启。");
                    return;
                }
                if (plugin.jail().jail(target, 30L, "管理员处罚", admin.getName())) {
                    plugin.msg().send(admin, "&a已把 &f" + target.getName() + " &a关进监狱 30 分钟。");
                } else {
                    plugin.msg().send(admin, "&c关押失败，先用 /setjail 设置监狱点。");
                }
            }
            case 24 -> {
                org.bukkit.GameMode next = switch (target.getGameMode()) {
                    case SURVIVAL -> org.bukkit.GameMode.CREATIVE;
                    case CREATIVE -> org.bukkit.GameMode.ADVENTURE;
                    case ADVENTURE -> org.bukkit.GameMode.SPECTATOR;
                    default -> org.bukkit.GameMode.SURVIVAL;
                };
                target.setGameMode(next);
                plugin.msg().send(admin, "&a已把 &f" + target.getName() + " &a的模式改成 &e" + next.name());
                openActions(admin, target, 0);
            }
            case 28 -> {
                target.setHealth(target.getMaxHealth());
                target.setFoodLevel(20);
                target.setSaturation(20f);
                plugin.msg().send(admin, "&a已治疗 &f" + target.getName());
            }
            default -> {
            }
        }
    }

    private static int gridIndex(int slot) {
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                if (10 + row * 9 + col == slot) {
                    return row * 7 + col;
                }
            }
        }
        return -1;
    }
}