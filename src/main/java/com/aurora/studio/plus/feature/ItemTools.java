package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** 物品小工具：改名、改简介、加光效、不可破坏、九合一压缩。 */
public final class ItemTools implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public ItemTools(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!player.isOp() && !player.hasPermission("auroraplus.util.itemtools")) {
            msg.send(player, "&c没有权限。");
            return true;
        }
        switch (name) {
            case "itemname" -> itemName(player, args);
            case "itemlore" -> itemLore(player, args);
            case "glow" -> glow(player);
            case "unbreakable" -> unbreakable(player);
            case "condense" -> condense(player);
            default -> {
            }
        }
        return true;
    }

    private ItemStack hand(Player player) {
        ItemStack stack = player.getInventory().getItemInMainHand();
        if (stack.getType() == Material.AIR || stack.getAmount() <= 0) {
            msg.send(player, "&7你手上没有拿东西。");
            return null;
        }
        return stack;
    }

    private void itemName(Player player, String[] args) {
        ItemStack stack = hand(player);
        if (stack == null) {
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/itemname <名字> &7（用 &f& &7可以写颜色，&f- &7清除）");
            return;
        }
        String text = String.join(" ", args);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.setDisplayName(text.equals("-") ? null : Text.color(text));
        stack.setItemMeta(meta);
        player.getInventory().setItemInMainHand(stack);
        msg.send(player, "&a名字已修改。");
    }

    private void itemLore(Player player, String[] args) {
        ItemStack stack = hand(player);
        if (stack == null) {
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/itemlore 第一行|第二行 &7（&f- &7清除）");
            return;
        }
        String text = String.join(" ", args);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return;
        }
        if (text.equals("-")) {
            meta.setLore(null);
        } else {
            List<String> lore = new ArrayList<>();
            for (String line : text.split("\\|")) {
                lore.add(Text.color(line.trim()));
            }
            meta.setLore(lore);
        }
        stack.setItemMeta(meta);
        player.getInventory().setItemInMainHand(stack);
        msg.send(player, "&a简介已修改。");
    }

    private void glow(Player player) {
        ItemStack stack = hand(player);
        if (stack == null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return;
        }
        boolean glowing = meta.hasEnchant(Enchantment.UNBREAKING)
                && meta.hasItemFlag(ItemFlag.HIDE_ENCHANTS);
        if (glowing) {
            meta.removeEnchant(Enchantment.UNBREAKING);
            meta.removeItemFlags(ItemFlag.HIDE_ENCHANTS);
            msg.send(player, "&7已取消光效。");
        } else {
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            msg.send(player, "&a已加上光效。");
        }
        stack.setItemMeta(meta);
        player.getInventory().setItemInMainHand(stack);
    }

    private void unbreakable(Player player) {
        ItemStack stack = hand(player);
        if (stack == null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.setUnbreakable(!meta.isUnbreakable());
        if (meta.isUnbreakable()) {
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
        }
        stack.setItemMeta(meta);
        player.getInventory().setItemInMainHand(stack);
        msg.send(player, meta.isUnbreakable() ? "&a已设为不可破坏。" : "&7已取消不可破坏。");
    }

    /** 九合一：9 个锭/材料合成对应块，减少背包占用。 */
    private void condense(Player player) {
        int converted = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType() == Material.AIR) {
                continue;
            }
            Material block = blockOf(stack.getType());
            if (block == null || stack.getAmount() < 9) {
                continue;
            }
            int groups = stack.getAmount() / 9;
            int remain = stack.getAmount() % 9;
            stack.setAmount(remain == 0 ? 0 : remain);
            if (stack.getAmount() <= 0) {
                stack.setType(Material.AIR);
            }
            ItemStack compressed = new ItemStack(block, groups);
            player.getInventory().addItem(compressed).values()
                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            converted += groups;
        }
        if (converted == 0) {
            msg.send(player, "&7背包里没有能压缩的东西（需要 9 个一组）。");
            return;
        }
        msg.send(player, "&a已压缩出 &e" + converted + " &a个方块。");
    }

    private Material blockOf(Material material) {
        String name = material.name();
        Material block = Material.matchMaterial(name + "_BLOCK");
        if (block != null) {
            return block;
        }
        return switch (material) {
            case IRON_INGOT -> Material.IRON_BLOCK;
            case GOLD_INGOT -> Material.GOLD_BLOCK;
            case COPPER_INGOT -> Material.COPPER_BLOCK;
            case NETHERITE_INGOT -> Material.NETHERITE_BLOCK;
            case REDSTONE -> Material.REDSTONE_BLOCK;
            case COAL -> Material.COAL_BLOCK;
            case LAPIS_LAZULI -> Material.LAPIS_BLOCK;
            case DIAMOND -> Material.DIAMOND_BLOCK;
            case EMERALD -> Material.EMERALD_BLOCK;
            case QUARTZ -> Material.QUARTZ_BLOCK;
            case SLIME_BALL -> Material.SLIME_BLOCK;
            case WHEAT -> Material.HAY_BLOCK;
            case BONE_MEAL -> Material.BONE_BLOCK;
            default -> null;
        };
    }
}