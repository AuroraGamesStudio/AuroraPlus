package com.aurora.studio.plus.util;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 物品展示、名称与匹配相关工具。
 */
public final class Items {

    private Items() {
    }

    /** 玩家可见名称：优先自定义名，其次中文名，最后英文可读名。 */
    public static String displayName(ItemStack item) {
        if (item == null) {
            return "未知物品";
        }
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            String custom = Text.strip(meta.getDisplayName());
            if (!custom.isEmpty()) {
                return custom;
            }
        }
        return ZhNames.get(item.getType());
    }

    /** 用于数据库模糊搜索的小写名称。 */
    public static String searchKey(ItemStack item) {
        return Text.normalize(displayName(item));
    }

    public static boolean isDamaged(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        return meta instanceof org.bukkit.inventory.meta.Damageable damageable && damageable.getDamage() > 0;
    }

    public static List<String> lore(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore()) {
            return new ArrayList<>();
        }
        List<String> lines = new ArrayList<>();
        for (String line : meta.getLore()) {
            lines.add(Text.strip(line));
        }
        return lines;
    }

    /** 两个物品是否属于同一种可堆叠物品（用于背包空间计算）。 */
    public static boolean sameKind(ItemStack first, ItemStack second) {
        if (first == null || second == null) {
            return false;
        }
        return first.isSimilar(second);
    }

    public static String describe(ItemStack item) {
        if (item == null) {
            return "未知物品";
        }
        return displayName(item) + " x" + item.getAmount();
    }
}
