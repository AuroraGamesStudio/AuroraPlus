package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerLoginEvent;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 管理增强（20 项）：方块审计、管理员聊天、管理模式、封锁、玩家备注、
 * 聊天/命令记录、卡顿检测、区块清理、透视检测、世界备份、全体操作。
 */
public final class AdminPlus implements CommandExecutor, Listener {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<UUID, Boolean> staffChat = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> adminMode = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> playerNotes = new ConcurrentHashMap<>();
    private final Map<String, Deque<String>> blockLog = new ConcurrentHashMap<>();
    private final Deque<String> chatLog = new ArrayDeque<>();
    private final Deque<String> commandLog = new ArrayDeque<>();
    private final Map<UUID, int[]> mining = new ConcurrentHashMap<>();
    private boolean lockdown = false;

    public AdminPlus(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    public boolean lockdown() {
        return lockdown;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "inspect" -> inspect(sender, args);
            case "staffchat" -> staffChatToggle(sender, args);
            case "adminmode" -> adminModeToggle(sender);
            case "lockdown" -> lockdown(sender, args);
            case "playernote" -> playerNote(sender, args);
            case "althistory" -> altHistory(sender, args);
            case "altcheck" -> altCheck(sender);
            case "chatlog" -> showLog(sender, chatLog, "聊天记录");
            case "cmdlog" -> showLog(sender, commandLog, "命令记录");
            case "lagcheck" -> lagCheck(sender);
            case "chunkclear" -> chunkClear(sender, args);
            case "forceunload" -> forceUnload(sender);
            case "xraycheck" -> xrayCheck(sender, args);
            case "vanishlist" -> vanishList(sender);
            case "freezeall" -> freezeAll(sender);
            case "backupworld" -> backupWorld(sender);
            case "setspawnall" -> spawnAll(sender);
            case "healall" -> healAll(sender);
            case "feedall" -> feedAll(sender);
            default -> { }
        }
        return true;
    }

    // ==================================================================
    //  监听
    // ==================================================================
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        recordBlock(event.getPlayer(), event.getBlock(), "破坏");
        if (plugin.economyPlus() != null) {
            plugin.economyPlus().addQuestProgress(event.getPlayer());
        }
        int[] counters = mining.computeIfAbsent(event.getPlayer().getUniqueId(), key -> new int[2]);
        counters[0]++;
        if (event.getBlock().getType().name().endsWith("_ORE")
                || event.getBlock().getType() == Material.ANCIENT_DEBRIS) {
            counters[1]++;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        recordBlock(event.getPlayer(), event.getBlock(), "放置");
    }

    private void recordBlock(Player player, Block block, String action) {
        Deque<String> log = blockLog.computeIfAbsent(block.getWorld().getName() + ":" + block.getX() + ","
                + block.getY() + "," + block.getZ(), key -> new ArrayDeque<>());
        log.addFirst("&7" + player.getName() + " &8" + action + " &f" + block.getType().name()
                + " &8" + new java.text.SimpleDateFormat("MM-dd HH:mm").format(new java.util.Date()));
        while (log.size() > 6) {
            log.removeLast();
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String line = "&8[" + new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date()) + "] &f"
                + player.getName() + "&7: &f" + event.getMessage();
        synchronized (chatLog) {
            chatLog.addLast(line);
            while (chatLog.size() > 60) {
                chatLog.removeFirst();
            }
        }
        if (staffChat.getOrDefault(player.getUniqueId(), false) && !event.getMessage().startsWith("#")) {
            event.setCancelled(true);
            String staffLine = "&8[&b管理&8] &f" + player.getName() + "&7: &f" + event.getMessage();
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.hasPermission("auroraplus.admin") || online.isOp() || staffChat.containsKey(online.getUniqueId())) {
                        online.sendMessage(Text.color(staffLine));
                    }
                }
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String line = "&8[" + new java.text.SimpleDateFormat("HH:mm").format(new java.util.Date()) + "] &f"
                + event.getPlayer().getName() + "&7: &f" + event.getMessage();
        synchronized (commandLog) {
            commandLog.addLast(line);
            while (commandLog.size() > 60) {
                commandLog.removeFirst();
            }
        }
    }

    @EventHandler
    public void onLogin(PlayerLoginEvent event) {
        if (!lockdown) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isOp() && !player.hasPermission("auroraplus.admin")) {
            event.disallow(PlayerLoginEvent.Result.KICK_OTHER, Text.color("&c服务器正在封锁维护中，请稍后再来。"));
        }
    }

    // ==================================================================
    //  审计
    // ==================================================================
    private void inspect(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Block block = player.getTargetBlockExact(6);
        if (block == null) {
            block = player.getLocation().add(0, -1, 0).getBlock();
        }
        String key = block.getWorld().getName() + ":" + block.getX() + "," + block.getY() + "," + block.getZ();
        Deque<String> log = blockLog.get(key);
        msg.send(player, "&8&l▬▬▬ &b方块记录 &8&l" + key);
        if (log == null || log.isEmpty()) {
            msg.send(player, "  &7没有记录（服务器启动后的操作才会被记录）。");
        } else {
            log.forEach(line -> player.sendMessage(Text.color("  " + line)));
        }
    }

    private void staffChatToggle(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        boolean next = !staffChat.getOrDefault(player.getUniqueId(), false);
        if (next) {
            staffChat.put(player.getUniqueId(), true);
        } else {
            staffChat.remove(player.getUniqueId());
        }
        msg.send(player, next ? "&a管理聊天已开启，你说话只有管理能看见。" : "&7管理聊天已关闭。");
    }

    private void adminModeToggle(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        boolean next = !adminMode.getOrDefault(player.getUniqueId(), false);
        if (next) {
            adminMode.put(player.getUniqueId(), true);
            player.setGameMode(GameMode.CREATIVE);
            player.setAllowFlight(true);
            player.setFlying(true);
            plugin.getServer().dispatchCommand(Bukkit.getConsoleSender(), "vanish " + player.getName());
            msg.send(player, "&a管理模式已开启（创造 + 飞行 + 隐身）。");
        } else {
            adminMode.remove(player.getUniqueId());
            player.setGameMode(GameMode.SURVIVAL);
            player.setFlying(false);
            player.setAllowFlight(false);
            plugin.getServer().dispatchCommand(Bukkit.getConsoleSender(), "vanish " + player.getName());
            msg.send(player, "&7管理模式已关闭。");
        }
    }

    private void lockdown(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        lockdown = !lockdown;
        if (lockdown) {
            for (Player online : new ArrayList<>(Bukkit.getOnlinePlayers())) {
                if (!online.isOp() && !online.hasPermission("auroraplus.admin")) {
                    online.kickPlayer(Text.color("&c服务器进入封锁维护，请稍后再来。"));
                }
            }
            Bukkit.broadcastMessage(Text.color("&c&l服务器已封锁，只有管理员能进入。"));
        } else {
            Bukkit.broadcastMessage(Text.color("&a&l服务器已解除封锁。"));
        }
        msg.send(sender, lockdown ? "&c封锁已开启。" : "&a封锁已解除。");
    }

    private void playerNote(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/playernote <玩家> [备注内容]");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        UUID uuid = target != null ? target.getUniqueId()
                : java.util.UUID.nameUUIDFromBytes(("OfflinePlayer:" + args[0]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        List<String> list = playerNotes.computeIfAbsent(uuid, key -> new ArrayList<>());
        if (args.length == 1) {
            msg.send(sender, "&8&l▬▬▬ &b备注：&f" + args[0]);
            if (list.isEmpty()) {
                msg.send(sender, "  &7还没有备注。");
            } else {
                list.forEach(line -> msg.send(sender, "  &7" + line));
            }
            return;
        }
        list.add("&7[" + new java.text.SimpleDateFormat("MM-dd HH:mm").format(new java.util.Date()) + "] "
                + String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)));
        msg.send(sender, "&a已给 &f" + args[0] + " &a记了一条备注（共 " + list.size() + " 条）。");
    }

    private void altHistory(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (plugin.extraCmds() == null) {
            msg.send(sender, "&7登录记录模块未就绪。");
            return;
        }
        msg.send(sender, "&8&l▬▬▬ &b玩家登录历史 &8&l▬▬▬");
        plugin.extraCmds().loginLog().forEach((uuid, records) -> {
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            msg.send(sender, "  &f" + (name == null ? uuid.toString().substring(0, 8) : name)
                    + " &7共 " + records.size() + " 次");
        });
    }

    private void altCheck(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Map<String, List<String>> byIp = new LinkedHashMap<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getAddress() == null || online.getAddress().getAddress() == null) {
                continue;
            }
            byIp.computeIfAbsent(online.getAddress().getAddress().getHostAddress(), key -> new ArrayList<>())
                    .add(online.getName());
        }
        long suspicious = byIp.values().stream().filter(list -> list.size() > 1).count();
        msg.send(sender, "&8&l▬▬▬ &b小号检测 &8&l▬▬▬");
        byIp.forEach((ip, names) -> {
            if (names.size() > 1) {
                msg.send(sender, "  &c" + ip + " &7→ &f" + String.join(", ", names));
            }
        });
        msg.send(sender, "&7共 &f" + suspicious + " &7组疑似同 IP。");
    }

    private void showLog(CommandSender sender, Deque<String> log, String title) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        msg.send(sender, "&8&l▬▬▬ &b" + title + " &8&l（最近 15 条）");
        List<String> snapshot;
        synchronized (log) {
            snapshot = new ArrayList<>(log);
        }
        int from = Math.max(0, snapshot.size() - 15);
        for (int index = from; index < snapshot.size(); index++) {
            sender.sendMessage(Text.color("  " + snapshot.get(index)));
        }
    }

    private void lagCheck(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Map<String, Integer> entities = new LinkedHashMap<>();
        Bukkit.getWorlds().forEach(world -> entities.put(world.getName(), world.getEntities().size()));
        msg.send(sender, "&8&l▬▬▬ &b性能检查 &8&l▬▬▬");
        msg.send(sender, "  &7TPS: &f" + String.format("%.2f", Bukkit.getTPS()[0]));
        long used = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024;
        msg.send(sender, "  &7内存: &f" + used + " MB");
        entities.forEach((world, count) ->
                msg.send(sender, "  &7" + world + ": &f" + count + " &7实体"));
        msg.send(sender, "  &7在线: &f" + Bukkit.getOnlinePlayers().size());
    }

    private void chunkClear(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        int radius = 2;
        if (args.length > 0) {
            try {
                radius = Math.max(1, Math.min(8, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        int cx = player.getLocation().getBlockX() >> 4;
        int cz = player.getLocation().getBlockZ() >> 4;
        int removed = 0;
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                for (Entity entity : player.getWorld().getChunkAt(x, z).getEntities()) {
                    if (entity instanceof Player || entity instanceof org.bukkit.entity.Villager) {
                        continue;
                    }
                    entity.remove();
                    removed++;
                }
            }
        }
        msg.send(player, "&a已清理附近 &f" + removed + " &a个实体（玩家和村民保留）。");
    }

    private void forceUnload(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        int cx = player.getLocation().getBlockX() >> 4;
        int cz = player.getLocation().getBlockZ() >> 4;
        boolean ok = player.getWorld().unloadChunkRequest(cx, cz);
        msg.send(player, "&7区块 &f" + cx + "," + cz + " &7卸载请求：" + (ok ? "&a已发出" : "&c失败（有玩家在附近）"));
    }

    private void xrayCheck(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        msg.send(sender, "&8&l▬▬▬ &b挖矿比例 &8&l▬▬▬");
        mining.forEach((uuid, counters) -> {
            if (counters[0] < 20) {
                return;
            }
            double ratio = counters[1] * 100.0 / counters[0];
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            msg.send(sender, "  &f" + (name == null ? "?" : name) + " &7挖了 &f" + counters[0]
                    + " &7块，其中矿物 &f" + counters[1] + " &7(" + String.format("%.1f", ratio) + "%)"
                    + (ratio > 15 ? " &c⚠ 偏高" : ""));
        });
        msg.send(sender, "&7矿物占比 >15% 的一般需要人工复查。");
    }

    private void vanishList(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        msg.send(sender, "&8&l▬▬▬ &b隐身中的玩家");
        int count = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getGameMode() == GameMode.SPECTATOR || online.isInvisible()) {
                msg.send(sender, "  &f" + online.getName() + " &7(" + online.getGameMode().name() + ")");
                count++;
            }
        }
        if (count == 0) {
            msg.send(sender, "  &7当前没有隐身玩家。");
        }
    }

    private void freezeAll(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (plugin.extraCmds() == null) {
            msg.send(sender, "&7冻结模块未就绪。");
            return;
        }
        boolean freeze = plugin.extraCmds().frozen().isEmpty();
        if (freeze) {
            Bukkit.getOnlinePlayers().forEach(online -> plugin.extraCmds().frozen().add(online.getUniqueId()));
            Bukkit.broadcastMessage(Text.color("&c所有玩家已被冻结。"));
        } else {
            plugin.extraCmds().frozen().clear();
            Bukkit.broadcastMessage(Text.color("&a所有玩家已解冻。"));
        }
        msg.send(sender, freeze ? "&c已冻结全部玩家。" : "&a已解冻全部玩家。");
    }

    private void backupWorld(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        File source = new File(Bukkit.getWorldContainer(), player.getWorld().getName());
        if (!source.exists()) {
            msg.send(player, "&c世界目录不存在。");
            return;
        }
        File target = new File(plugin.getDataFolder(), "backups/" + player.getWorld().getName()
                + "-" + new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date()));
        msg.send(player, "&7正在后台备份 &f" + source.getName() + "&7...");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                copyFolder(source.toPath(), target.toPath(), new File(source, "session.lock").toPath());
                Bukkit.getScheduler().runTask(plugin, () -> msg.send(player,
                        "&a备份完成：&f" + target.getPath()));
            } catch (IOException exception) {
                Bukkit.getScheduler().runTask(plugin, () -> msg.send(player, "&c备份失败：" + exception.getMessage()));
            }
        });
    }

    private void copyFolder(Path source, Path target, Path skip) throws IOException {
        Files.walk(source).forEach(path -> {
            try {
                if (path.equals(skip)) {
                    return;
                }
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException ignored) {
            }
        });
    }

    private void spawnAll(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Location spawn = Bukkit.getWorlds().get(0).getSpawnLocation();
        Bukkit.getOnlinePlayers().forEach(online -> online.teleport(spawn));
        Bukkit.broadcastMessage(Text.color("&a所有人已回到出生点。"));
    }

    private void healAll(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Bukkit.getOnlinePlayers().forEach(online -> {
            online.setHealth(online.getMaxHealth());
            online.setFireTicks(0);
            online.getActivePotionEffects().forEach(effect -> online.removePotionEffect(effect.getType()));
        });
        Bukkit.broadcastMessage(Text.color("&a所有人已治疗并清除负面状态。"));
    }

    private void feedAll(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Bukkit.getOnlinePlayers().forEach(online -> {
            online.setFoodLevel(20);
            online.setSaturation(20F);
        });
        Bukkit.broadcastMessage(Text.color("&a所有人的饥饿值已填满。"));
    }
}