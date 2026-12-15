package com.aurora.studio.plus.util;

import com.aurora.studio.plus.gui.MenuHolder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/** 箱子界面通用绘制工具：黑框、按钮、玩家头颅。 */
public final class Ui {

    public static final String SEP = "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";

    private Ui() {
    }

    public static ItemStack icon(Material material, String name, List<String> lore) {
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

    public static ItemStack button(Material material, String name, String... lore) {
        List<String> lines = new ArrayList<>();
        lines.add(SEP);
        for (String line : lore) {
            lines.add("  &f&l▶ &6" + line);
        }
        lines.add(SEP);
        return icon(material, name, lines);
    }

    public static ItemStack head(OfflinePlayer owner, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof SkullMeta skull) {
            skull.setOwningPlayer(owner);
            skull.setDisplayName(Text.color(name));
            if (lore != null && !lore.isEmpty()) {
                skull.setLore(Text.color(lore));
            }
            item.setItemMeta(skull);
        }
        return item;
    }

    public static ItemStack filler() {
        return icon(Material.BLACK_STAINED_GLASS_PANE, " ", null);
    }

    public static void frame(Inventory inventory) {
        ItemStack pane = filler();
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, pane);
        }
        if (inventory.getSize() == 54) {
            for (int row = 1; row <= 4; row++) {
                for (int col = 1; col <= 7; col++) {
                    inventory.setItem(row * 9 + col, null);
                }
            }
        } else if (inventory.getSize() == 27) {
            for (int col = 1; col <= 7; col++) {
                inventory.setItem(9 + col, null);
                inventory.setItem(18 + col, null);
            }
        }
    }

    private static final int[] NAV_SLOTS = {49, 48, 50, 51, 45, 53, 47, 46, 52};

    /** 给界面补一个「返回主菜单」按钮（只在空槽位上放，已有就跳过）。 */
    public static void nav(Inventory inventory) {
        int size = inventory.getSize();
        boolean has = false;
        for (ItemStack stack : inventory.getContents()) {
            if (stack == null || !stack.hasItemMeta()) {
                continue;
            }
            ItemMeta meta = stack.getItemMeta();
            if (meta != null && meta.getDisplayName() != null
                    && org.bukkit.ChatColor.stripColor(meta.getDisplayName()) != null
                    && org.bukkit.ChatColor.stripColor(meta.getDisplayName()).contains("返回主菜单")) {
                has = true;
                break;
            }
        }
        if (has) {
            return;
        }
        // 只在底部操作栏找位置，绝不占用左上角边框，否则玩家根本看不到
        int lastRow = size >= 9 ? size - 9 : 0;
        for (int offset = 0; offset < 9; offset++) {
            int slot = lastRow + offset;
            if (slot < 0 || slot >= size) {
                continue;
            }
            ItemStack current = inventory.getItem(slot);
            boolean empty = current == null || current.getType() == Material.AIR;
            boolean pane = current != null && (current.getType() == Material.BLACK_STAINED_GLASS_PANE
                    || current.getType() == Material.GRAY_STAINED_GLASS_PANE
                    || current.getType() == Material.LIGHT_GRAY_STAINED_GLASS_PANE);
            if (empty || pane) {
                inventory.setItem(slot, button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
                return;
            }
        }
        // 底部整行都占满时，强制覆盖正中间那个，保证每个界面都能回主菜单
        int fallback = lastRow + 4;
        if (fallback >= 0 && fallback < size) {
            inventory.setItem(fallback, button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
        }
    }

    public static Inventory chest(Player player, int size, String title) {
        return Bukkit.createInventory(player, size, Text.color(title));
    }

    public static Inventory chest(MenuHolder holder, int size, String title) {
        Inventory inventory = Bukkit.createInventory(holder, size, Text.color(title));
        holder.inventory(inventory);
        return inventory;
    }

    public static String shortName(String name) {
        return name == null ? "" : name;
    }
}
