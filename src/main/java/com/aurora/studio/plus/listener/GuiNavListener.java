package com.aurora.studio.plus.listener;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.Material;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;

import java.util.List;

/**
 * 界面导航兜底：不管哪个 GUI 画的「返回 / 返回主菜单 / 关闭」，
 * 只要点了之后界面没变（说明那个界面没接线），这里统一补上动作。
 */
public final class GuiNavListener implements Listener {

    private enum Nav { HUB, BACK, CLOSE }

    private final AuroraPlusPlugin plugin;

    public GuiNavListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    private static final int[] NAV_SLOTS = {49, 48, 50, 51, 45, 53, 47, 46, 52};

    /** 所有自绘界面统一注入「返回主菜单」，省得每个 GUI 各画一遍、画了又没接线。 */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if ("HUB".equals(holder.view())) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        // 界面可能在打开后 1 tick 内才补数据，延迟补按钮更稳
        plugin.getLogger().info("[nav] open " + holder.owner() + "/" + holder.view());
        Bukkit.getScheduler().runTaskLater(plugin, () -> inject(player, holder), 1L);
    }

    private void inject(Player player, MenuHolder holder) {
        if (!player.isOnline()) {
            return;
        }
        Inventory inventory = player.getOpenInventory().getTopInventory();
        if (inventory == null || inventory.getHolder() != holder) {
            return;
        }
        boolean hasHub = false;
        for (ItemStack stack : inventory.getContents()) {
            if (stack == null || !stack.hasItemMeta() || stack.getItemMeta() == null) {
                continue;
            }
            String name = stack.getItemMeta().getDisplayName();
            if (name != null && ChatColor.stripColor(name).contains("返回主菜单")) {
                hasHub = true;
                break;
            }
        }
        if (hasHub) {
            return;
        }
        // 只在底部操作栏补按钮，避免塞到左上角边框导致玩家看不到
        int size = inventory.getSize();
        int lastRow = size >= 9 ? size - 9 : 0;
        for (int offset = 0; offset < 9; offset++) {
            int slot = lastRow + offset;
            if (slot < 0 || slot >= size) {
                continue;
            }
            ItemStack current = inventory.getItem(slot);
            if (current == null || current.getType() == Material.AIR
                    || current.getType() == Material.BLACK_STAINED_GLASS_PANE
                    || current.getType() == Material.GRAY_STAINED_GLASS_PANE
                    || current.getType() == Material.LIGHT_GRAY_STAINED_GLASS_PANE) {
                inventory.setItem(slot, Ui.button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getRawSlot() < 0 || event.getRawSlot() != event.getSlot()) {
            return;
        }
        ItemStack item = event.getCurrentItem();
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.getDisplayName() == null || meta.getDisplayName().isEmpty()) {
            return;
        }
        String name = ChatColor.stripColor(meta.getDisplayName());
        if (name == null) {
            return;
        }
        Nav nav;
        if (name.contains("返回主菜单") || name.contains("主菜单")) {
            nav = Nav.HUB;
        } else if (name.contains("返回")) {
            nav = Nav.BACK;
        } else if (name.contains("关闭")) {
            nav = Nav.CLOSE;
        } else {
            return;
        }
        Inventory origin = event.getView().getTopInventory();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            Inventory current = player.getOpenInventory().getTopInventory();
            if (current != origin) {
                return;
            }
            switch (nav) {
                case HUB -> plugin.menuGui().openHub(player);
                case BACK, CLOSE -> player.closeInventory();
            }
        }, 3L);
    }
}