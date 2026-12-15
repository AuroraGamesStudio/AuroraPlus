package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;

/** /mg 主命令：大厅、加入、离开、开房、地图库同步、地图生成/导出。 */
public final class MinigameCommand implements CommandExecutor {

    private final AuroraPlusPlugin plugin;

    public MinigameCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    private MinigameManager manager() {
        return plugin.minigames();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§7用法：/mg [list|join|leave|start|stop|maps|generate|export]");
                return true;
            }
            if (!player.hasPermission("auroraplus.minigame.use")) {
                plugin.msg().send(player, "&c没有权限。");
                return true;
            }
            plugin.minigameGui().open(player, 0);
            return true;
        }
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "join" -> {
                if (!(sender instanceof Player player) || args.length < 2) {
                    sender.sendMessage("§c用法：/mg join <地图ID>");
                    return true;
                }
                manager().join(player, args[1]);
            }
            case "leave" -> {
                if (sender instanceof Player player) {
                    if (!manager().leave(player)) {
                        plugin.msg().send(player, "&7你不在任何对局里。");
                    }
                }
            }
            case "start" -> {
                if (!(sender instanceof Player player) || !player.hasPermission("auroraplus.minigame.admin")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("§c用法：/mg start <地图ID>");
                    return true;
                }
                manager().forceStart(player, args[1]);
            }
            case "stop" -> {
                if (!(sender instanceof Player player) || !player.hasPermission("auroraplus.minigame.admin")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("§c用法：/mg stop <地图ID>");
                    return true;
                }
                manager().stopSession(player, args[1]);
            }
            case "list" -> {
                sender.sendMessage("§6===== 小游戏地图（" + manager().arenas().size() + "）=====");
                manager().arenas().values().forEach(arena -> sender.sendMessage("§7- §f" + arena.id()
                        + " §7[" + arena.type().display() + "] §7" + arena.worldName()));
            }
            case "maps" -> maps(sender);
            case "reload" -> {
                if (!sender.hasPermission("auroraplus.minigame.admin")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                manager().loadArenas();
                sender.sendMessage("§a已重新载入 " + manager().arenas().size() + " 张地图。");
            }
            case "shop" -> {
                if (sender instanceof Player player) {
                    plugin.bedwarsShop().open(player);
                } else {
                    sender.sendMessage("§c只有玩家能用商店。");
                }
            }
            case "generate" -> generate(sender, args);
            case "export" -> export(sender, args);
            case "zipall" -> zipAll(sender);
            default -> sender.sendMessage("§7用法：/mg [list|join|leave|start|stop|maps|generate|export|zipall]");
        }
        return true;
    }

    private void maps(CommandSender sender) {
        sender.sendMessage("§7正在从 " + new MapPack(plugin).baseUrl() + " 同步地图库……");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            int count = new MapPack(plugin).downloadAll(message -> plugin.getLogger().info("[地图库] " + message));
            Bukkit.getScheduler().runTask(plugin, () -> {
                manager().loadArenas();
                sender.sendMessage("§a同步完成，可用地图 " + count + " 张，当前载入 "
                        + manager().arenas().size() + " 张。");
            });
        });
    }

    private void generate(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.minigame.admin")) {
            sender.sendMessage("§c没有权限。");
            return;
        }
        if (args.length < 3) {
            sender.sendMessage("§c用法：/mg generate <玩法> <地图ID> [变体]");
            sender.sendMessage("§7玩法：" + String.join(", ",
                    java.util.Arrays.stream(GameType.values()).map(Enum::name).toList()));
            return;
        }
        GameType type = GameType.parse(args[1]);
        if (type == null) {
            sender.sendMessage("§c没有这种玩法。");
            return;
        }
        String id = args[2].toLowerCase().replaceAll("[^a-z0-9_]", "_");
        String variant = args.length > 3 ? args[3] : "";
        sender.sendMessage("§7正在生成 " + type.name() + " §7地图 §f" + id + " ……");
        Bukkit.getScheduler().runTask(plugin, () -> {
            Arena arena = ArenaBuilder.build(plugin, type, id, variant);
            if (arena == null) {
                sender.sendMessage("§c生成失败，看控制台。");
                return;
            }
            org.bukkit.World world = Bukkit.getWorld(arena.worldName());
            if (world != null) {
                world.save();
                Bukkit.unloadWorld(world, true);
            }
            File source = new File(Bukkit.getWorldContainer(), arena.worldName());
            File destination = new File(new MapPack(plugin).worldsDir(), arena.worldName());
            if (destination.exists()) {
                deleteTree(destination);
            }
            if (source.isDirectory()) {
                if (!source.renameTo(destination)) {
                    sender.sendMessage("§e世界文件夹搬移失败，请手动移动到 " + destination.getAbsolutePath());
                }
            }
            manager().loadArenas();
            sender.sendMessage("§a已生成地图 §f" + id + " §a（世界 " + arena.worldName() + "，"
                    + arena.spawns().size() + " 个出生点）。");
            sender.sendMessage("§7用 §f/mg export " + id + " §7打包成 zip 上传官网。");
        });
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private void export(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.minigame.admin")) {
            sender.sendMessage("§c没有权限。");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage("§c用法：/mg export <地图ID>");
            return;
        }
        Arena arena = manager().arena(args[1]);
        if (arena == null) {
            sender.sendMessage("§c没有这张地图。");
            return;
        }
        File folder = arena.folder();
        File target = new File(new MapPack(plugin).root(), "exports");
        //noinspection ResultOfMethodCallIgnored
        target.mkdirs();
        File zip = new File(target, arena.id() + ".zip");
        arena.world().save();
        boolean ok = ArenaBuilder.zipFolder(folder, zip);
        sender.sendMessage(ok ? "§a已打包：" + zip.getAbsolutePath()
                : "§c打包失败，看控制台。");
    }

    private void zipAll(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.minigame.admin")) {
            sender.sendMessage("§c没有权限。");
            return;
        }
        File target = new File(new MapPack(plugin).root(), "exports");
        //noinspection ResultOfMethodCallIgnored
        target.mkdirs();
        int count = 0;
        for (Arena arena : manager().arenas().values()) {
            org.bukkit.World world = arena.world();
            if (world != null) {
                world.save();
            }
            if (ArenaBuilder.zipFolder(arena.folder(), new File(target, arena.id() + ".zip"))) {
                count++;
            }
        }
        sender.sendMessage("§a已打包 " + count + " 张地图到 " + target.getAbsolutePath());
    }
}