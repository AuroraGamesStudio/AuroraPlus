package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** 物品回收：/worth 看单价，/sell hand|all 直接卖给系统，扣税后入账。 */
public final class QuickSell implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<Material, Double> fallback = new HashMap<>();

    public QuickSell(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        fallback.put(Material.COBBLESTONE, 1.0D);
        fallback.put(Material.STONE, 1.5D);
        fallback.put(Material.DIRT, 1.0D);
        fallback.put(Material.SAND, 1.5D);
        fallback.put(Material.GRAVEL, 1.5D);
        fallback.put(Material.OAK_LOG, 4.0D);
        fallback.put(Material.BIRCH_LOG, 4.0D);
        fallback.put(Material.COAL, 6.0D);
        fallback.put(Material.IRON_INGOT, 12.0D);
        fallback.put(Material.GOLD_INGOT, 20.0D);
        fallback.put(Material.DIAMOND, 80.0D);
        fallback.put(Material.EMERALD, 70.0D);
        fallback.put(Material.NETHERITE_INGOT, 400.0D);
        fallback.put(Material.WHEAT, 3.0D);
        fallback.put(Material.CARROT, 3.0D);
        fallback.put(Material.POTATO, 3.0D);
        fallback.put(Material.SUGAR_CANE, 3.0D);
        fallback.put(Material.BREAD, 6.0D);
        fallback.put(Material.ROTTEN_FLESH, 1.0D);
        fallback.put(Material.BONE, 2.0D);
        fallback.put(Material.STRING, 2.0D);
        fallback.put(Material.GUNPOWDER, 4.0D);
        fallback.put(Material.ENDER_PEARL, 25.0D);
        fallback.put(Material.BLAZE_ROD, 20.0D);
    }

    /** 单价：先读 config.yml 的 worth.prices，读不到用内置表，都没有返回 0。 */
    public double price(Material material) {
        if (material == null || material == Material.AIR) {
            return 0.0D;
        }
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection("worth.prices");
        if (prices != null) {
            String key = material.name().toLowerCase(Locale.ROOT);
            for (String name : prices.getKeys(false)) {
                if (name.equalsIgnoreCase(key) || name.equalsIgnoreCase(material.name())) {
                    return prices.getDouble(name, 0.0D);
                }
            }
        }
        return fallback.getOrDefault(material, plugin.getConfig().getDouble("worth.default-price", 0.0D));
    }

    /** 完整单价表：内置表 + 配置覆盖，供 GUI 展示。 */
    public Map<Material, Double> priceTable() {
        Map<Material, Double> table = new java.util.LinkedHashMap<>(fallback);
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection("worth.prices");
        if (prices != null) {
            for (String name : prices.getKeys(false)) {
                Material material = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
                if (material != null) {
                    table.put(material, prices.getDouble(name, 0.0D));
                }
            }
        }
        table.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue() <= 0.0D);
        return table;
    }

    /** 税后单价，GUI 展示用。 */
    public double netPrice(Material material) {
        return price(material) * (1.0D - tax());
    }

    private double tax() {
        return Math.max(0.0D, Math.min(1.0D, plugin.getConfig().getDouble("worth.tax", 0.05D)));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("worth")) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) {
                msg.send(player, "&7你手上没有拿东西。");
                return true;
            }
            double unit = price(hand.getType());
            if (unit <= 0.0D) {
                msg.send(player, "&7" + hand.getType().name() + " &7系统不收，卖不出去。");
                return true;
            }
            msg.send(player, "&e" + hand.getType().name() + " &7单价 &e" + plugin.economy().format(unit)
                    + " &7× " + hand.getAmount() + " = &a" + plugin.economy().format(unit * hand.getAmount()));
            msg.send(player, "&7指令出售：&f/sell hand [数量] &7或 &f/sell all");
            return true;
        }
        String mode = args.length == 0 ? "hand" : args[0].toLowerCase(Locale.ROOT);
        switch (mode) {
            case "hand" -> sellHand(player, args);
            case "all" -> sellAll(player);
            default -> msg.send(player, "&7用法：&f/sell hand [数量] &7| &f/sell all");
        }
        return true;
    }

    private void sellHand(Player player, String[] args) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            msg.send(player, "&7你手上没有拿东西。");
            return;
        }
        double unit = price(hand.getType());
        if (unit <= 0.0D) {
            msg.send(player, "&7系统不收这个东西。");
            return;
        }
        int amount = hand.getAmount();
        if (args.length >= 2) {
            try {
                amount = Math.max(1, Math.min(amount, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
                amount = hand.getAmount();
            }
        }
        double gross = unit * amount;
        double net = gross * (1.0D - tax());
        hand.setAmount(hand.getAmount() - amount);
        player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? new ItemStack(Material.AIR) : hand);
        plugin.economy().deposit(player.getUniqueId(), net);
        msg.send(player, "&a卖出 &e" + amount + " &a个 " + hand.getType().name()
                + "，到手 &e" + plugin.economy().format(net));
    }

    private void sellAll(Player player) {
        double gross = 0.0D;
        int count = 0;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() == Material.AIR) {
                continue;
            }
            double unit = price(stack.getType());
            if (unit <= 0.0D) {
                continue;
            }
            if (stack.hasItemMeta() && stack.getItemMeta() != null
                    && (stack.getItemMeta().hasDisplayName() || !stack.getItemMeta().getEnchants().isEmpty())) {
                continue;
            }
            gross += unit * stack.getAmount();
            count += stack.getAmount();
            contents[i] = null;
        }
        if (count == 0) {
            msg.send(player, "&7背包里没有系统能收的东西。");
            return;
        }
        player.getInventory().setContents(contents);
        double net = gross * (1.0D - tax());
        plugin.economy().deposit(player.getUniqueId(), net);
        msg.send(player, "&a卖出 &e" + count + " &a个物品，到手 &e" + plugin.economy().format(net)
                + " &7（税 " + String.format("%.0f", tax() * 100) + "%）");
    }
}