package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 多世界管理：/world 界面（传送 / 设出生点 / 创建 / 删除），不用再装 MultiWorld。 */
public final class WorldAdmin implements Listener, org.bukkit.command.CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final java.util.Map<UUID, Boolean> confirmDelete = new java.util.HashMap<>();

    public WorldAdmin(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int page) {
        List<World> worlds = new ArrayList<>(Bukkit.getWorlds());
        int perPage = 28;
        int maxPage = Math.max(0, (worlds.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("world", "LIST");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8世界管理 &7- &b" + worlds.size() + " 个世界");
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= worlds.size()) {
                break;
            }
            World world = worlds.get(index);
            int slot = 10 + (i / 7) * 9 + (i % 7);
            inventory.setItem(slot, Ui.icon(world.getEnvironment() == World.Environment.NETHER ? Material.NETHERRACK
                            : world.getEnvironment() == World.Environment.THE_END ? Material.END_STONE : Material.GRASS_BLOCK,
                    "&e&l" + world.getName(), List.of(
                            Ui.SEP,
                            "  &f&l▶ &6类型: &f" + world.getEnvironment().name(),
                            "  &f&l▶ &6玩家: &f" + world.getPlayers().size(),
                            "  &f&l▶ &6时间: &f" + world.getTime() + "，天气: " + (world.hasStorm() ? "下雨" : "晴"),
                            "  &f&l▶ &7左键传送",
                            "  &f&l▶ &7Shift+左键设为主城出生点",
                            "  &f&l▶ &c右键删除世界（需再点确认）",
                            Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(48, Ui.button(Material.MAP, "&a&l创建普通世界", "点击后在聊天输入名字"));
        inventory.setItem(49, Ui.button(Material.NETHER_STAR, "&b&l创建超平坦世界", "点击后在聊天输入名字"));
        inventory.setItem(47, Ui.button(Material.BLAZE_POWDER, "&c&l创建下界世界", "点击后在聊天输入名字"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"world".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        if (!player.hasPermission("auroraplus.world.admin") && !player.isOp()) {
            plugin.msg().send(player, "&c没有权限。");
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 45 || slot == 50) {
            open(player, holder.page() + (slot == 45 ? -1 : 1));
            return;
        }
        if (slot == 48 || slot == 49 || slot == 47) {
            WorldType type = slot == 49 ? WorldType.FLAT : WorldType.NORMAL;
            World.Environment environment = slot == 47 ? World.Environment.NETHER : World.Environment.NORMAL;
            player.closeInventory();
            plugin.prompts().ask(player, "输入新世界的名字（英文，别带空格）", name -> {
                if (!name.matches("[A-Za-z0-9_]{2,20}")) {
                    plugin.msg().send(player, "&c名字只能用字母数字下划线，2-20 位。");
                    return;
                }
                if (Bukkit.getWorld(name) != null) {
                    plugin.msg().send(player, "&c这个世界已经存在了。");
                    return;
                }
                World created = new WorldCreator(name).type(type).environment(environment).createWorld();
                if (created == null) {
                    plugin.msg().send(player, "&c创建失败，看控制台日志。");
                    return;
                }
                plugin.msg().send(player, "&a已创建世界 &f" + name + "&a，可以用 /world 传送过去。");
            });
            return;
        }
        int index = gridIndex(slot);
        if (index < 0) {
            return;
        }
        List<World> worlds = new ArrayList<>(Bukkit.getWorlds());
        int target = holder.page() * 28 + index;
        if (target >= worlds.size()) {
            return;
        }
        World world = worlds.get(target);
        if (event.isRightClick()) {
            if (Bukkit.getWorlds().size() <= 1) {
                plugin.msg().send(player, "&c不能删除最后一个世界。");
                return;
            }
            if (Boolean.TRUE.equals(confirmDelete.remove(player.getUniqueId()))) {
                world.getPlayers().forEach(p -> p.teleport(Bukkit.getWorlds().get(0).getSpawnLocation()));
                Bukkit.unloadWorld(world, true);
                deleteFolder(new File(Bukkit.getWorldContainer(), world.getName()));
                plugin.msg().send(player, "&c已删除世界 &f" + world.getName());
                open(player, holder.page());
                return;
            }
            confirmDelete.put(player.getUniqueId(), true);
            plugin.msg().send(player, "&e再右键一次 &f" + world.getName() + " &e确认删除（玩家会被送回主城，存档一并删除）。");
            return;
        }
        if (event.isShiftClick()) {
            world.setSpawnLocation(player.getLocation());
            plugin.msg().send(player, "&a已把 &f" + world.getName() + " &a的出生点设在这里。");
            open(player, holder.page());
            return;
        }
        player.teleport(world.getSpawnLocation());
        plugin.msg().send(player, "&a已传送到 &f" + world.getName());
        player.closeInventory();
    }

    private void deleteFolder(File folder) {
        if (folder == null || !folder.isDirectory()) {
            return;
        }
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                deleteFolder(file);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        folder.delete();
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

    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                             String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                open(player, 0);
            } else {
                for (World world : Bukkit.getWorlds()) {
                    sender.sendMessage("§7- §f" + world.getName() + " §7(" + world.getEnvironment() + ", "
                            + world.getPlayers().size() + " 人)");
                }
            }
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "list" -> {
                for (World world : Bukkit.getWorlds()) {
                    sender.sendMessage("§7- §f" + world.getName() + " §7(" + world.getEnvironment() + ", "
                            + world.getPlayers().size() + " 人)");
                }
            }
            case "create" -> {
                if (!(sender instanceof Player player) || args.length < 2) {
                    sender.sendMessage("§c用法：/world create <名字> [flat|nether]");
                    return true;
                }
                if (!player.hasPermission("auroraplus.world.admin") && !player.isOp()) {
                    plugin.msg().send(player, "&c没有权限。");
                    return true;
                }
                WorldType type = args.length > 2 && args[2].equalsIgnoreCase("flat") ? WorldType.FLAT : WorldType.NORMAL;
                World.Environment environment = args.length > 2 && args[2].equalsIgnoreCase("nether")
                        ? World.Environment.NETHER : World.Environment.NORMAL;
                new WorldCreator(args[1]).type(type).environment(environment).createWorld();
                plugin.msg().send(player, "&a已创建世界 &f" + args[1]);
            }
            case "tp" -> {
                if (!(sender instanceof Player player) || args.length < 2) {
                    sender.sendMessage("§c用法：/world tp <名字>");
                    return true;
                }
                World world = Bukkit.getWorld(args[1]);
                if (world == null) {
                    plugin.msg().send(player, "&c没有这个世界。");
                    return true;
                }
                player.teleport(world.getSpawnLocation());
                plugin.msg().send(player, "&a已传送到 &f" + world.getName());
            }
            default -> sender.sendMessage("§7用法：/world [list|create|tp]");
        }
        return true;
    }
}