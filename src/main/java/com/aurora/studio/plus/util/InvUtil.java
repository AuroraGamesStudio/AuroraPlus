package com.aurora.studio.plus.util;

import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

/**
 * 背包容量判断与安全发放。
 */
public final class InvUtil {

    private InvUtil() {
    }

    /** 背包是否放得下指定数量的同类物品。 */
    public static boolean fits(Inventory inventory, ItemStack template, int amount) {
        int capacity = 0;
        int maxStack = Math.max(1, template.getMaxStackSize());
        for (ItemStack slot : inventory.getStorageContents()) {
            if (slot == null || slot.getType().isAir()) {
                capacity += maxStack;
            } else if (slot.isSimilar(template)) {
                capacity += Math.max(0, maxStack - slot.getAmount());
            }
            if (capacity >= amount) {
                return true;
            }
        }
        return capacity >= amount;
    }

    /** 放入背包，放不下的部分掉落在玩家脚下。 */
    public static void giveOrDrop(Player player, ItemStack item) {
        if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
            return;
        }
        ItemStack copy = item.clone();
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(copy);
        for (ItemStack rest : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
        }
    }
}
