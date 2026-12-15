package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * CMI 风格的辅助功能合集：定时公告、进服退服消息、侧边栏计分板、出生点保护、/kit。
 * 全部由 config.yml 的 auxiliary: 段控制，features.auxiliary 为 false 时整体不启用。
 */
public final class Auxiliary implements Listener, CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Random random = new Random();
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private BukkitTask announceTask;
    private BukkitTask boardTask;
    private int announceIndex;
    private org.bukkit.configuration.file.YamlConfiguration settings;

    public Auxiliary(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    /** 读取 auxiliary 配置：以内置 config.yml 为底，用户文件里的值覆盖它。 */
    private void loadSettings() {
        try (java.io.InputStream stream = plugin.getResource("config.yml")) {
            org.bukkit.configuration.file.YamlConfiguration bundled =
                    stream == null ? new org.bukkit.configuration.file.YamlConfiguration()
                            : org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                            new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8));
            org.bukkit.configuration.file.YamlConfiguration live =
                    org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                            new java.io.File(plugin.getDataFolder(), "config.yml"));
            org.bukkit.configuration.ConfigurationSection liveAux = live.getConfigurationSection("auxiliary");
            if (liveAux != null) {
                for (String key : liveAux.getKeys(true)) {
                    if (!liveAux.isConfigurationSection(key)) {
                        bundled.set("auxiliary." + key, liveAux.get(key));
                    }
                }
            }
            this.settings = bundled;
            if (liveAux == null) {
                plugin.getLogger().info("config.yml 中没有 auxiliary 段，本次使用插件内置默认值；"
                        + "如需修改请手动把辅助功能配置复制到 plugins/AuroraPlus/config.yml。");
            }
        } catch (Throwable throwable) {
            this.settings = new org.bukkit.configuration.file.YamlConfiguration();
            plugin.getLogger().warning("读取 auxiliary 配置失败：" + throwable.getMessage());
        }
    }

    public void start() {
        loadSettings();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        long interval = settings.getLong("auxiliary.announcer.interval-seconds", 300L);
        List<String> messages = settings.getStringList("auxiliary.announcer.messages");
        if (interval > 0L && !messages.isEmpty()) {
            boolean shuffle = settings.getBoolean("auxiliary.announcer.random", true);
            announceTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (messages.isEmpty()) {
                    return;
                }
                String line;
                if (shuffle) {
                    line = messages.get(random.nextInt(messages.size()));
                } else {
                    line = messages.get(announceIndex % messages.size());
                    announceIndex++;
                }
                Bukkit.broadcastMessage(color(settings.getString("auxiliary.announcer.prefix", "§8[§b公告§8] §f") + line));
            }, interval * 20L, interval * 20L);
        }
        long boardTicks = settings.getLong("auxiliary.scoreboard.interval-ticks", 100L);
        if (settings.getBoolean("auxiliary.scoreboard.enabled", true) && boardTicks > 0L) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                applyBoard(player);
            }
            boardTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    applyBoard(player);
                }
            }, boardTicks, boardTicks);
        }
    }

    public void stop() {
        if (announceTask != null) {
            announceTask.cancel();
            announceTask = null;
        }
        if (boardTask != null) {
            boardTask.cancel();
            boardTask = null;
        }
    }

    private static String color(String input) {
        return ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }

    // ------------------------------------------------------------------
    // 进服 / 退服
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (isVanished(player)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> hideFromEveryone(player), 2L);
        }
        if (!settings.getBoolean("auxiliary.join-quit.enabled", false)) {
            return;
        }
        String template = player.hasPlayedBefore()
                ? settings.getString("auxiliary.join-quit.join", "")
                : plugin.getConfig().getString("auxiliary.join-quit.first-join",
                settings.getString("auxiliary.join-quit.join", ""));
        if (template == null || template.isEmpty()) {
            return;
        }
        event.setJoinMessage(color(template.replace("{player}", player.getName())));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuit(PlayerQuitEvent event) {
        if (!settings.getBoolean("auxiliary.join-quit.enabled", false)) {
            return;
        }
        String template = settings.getString("auxiliary.join-quit.quit", "");
        if (template == null || template.isEmpty()) {
            return;
        }
        event.setQuitMessage(color(template.replace("{player}", event.getPlayer().getName())));
    }

    // ------------------------------------------------------------------
    // 计分板
    // ------------------------------------------------------------------

    private void applyBoard(Player player) {
        if (!settings.getBoolean("auxiliary.scoreboard.enabled", true)) {
            return;
        }
        List<String> raw = settings.getStringList("auxiliary.scoreboard.lines");
        if (raw.isEmpty()) {
            return;
        }
        Scoreboard board = player.getScoreboard();
        if (board == null || board.getObjective("ap_sidebar") == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective objective = board.registerNewObjective("ap_sidebar", "dummy",
                    color(settings.getString("auxiliary.scoreboard.title", "§b§l服务器")));
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
            player.setScoreboard(board);
        }
        Objective objective = board.getObjective("ap_sidebar");
        if (objective == null) {
            return;
        }
        for (String entry : new ArrayList<>(board.getEntries())) {
            board.resetScores(entry);
        }
        int score = raw.size();
        for (String line : raw) {
            String rendered = render(player, line);
            if (rendered.isEmpty()) {
                rendered = "§r";
            }
            while (board.getEntries().contains(rendered)) {
                rendered = rendered + "§r";
            }
            objective.getScore(rendered.length() > 40 ? rendered.substring(0, 40) : rendered).setScore(score);
            score--;
        }
    }

    private String render(Player player, String line) {
        var economy = plugin.economy();
        String out = line
                .replace("{player}", player.getName())
                .replace("{online}", String.valueOf(Bukkit.getOnlinePlayers().size()))
                .replace("{max}", String.valueOf(Bukkit.getMaxPlayers()))
                .replace("{world}", player.getWorld().getName())
                .replace("{ping}", String.valueOf(player.getPing()))
                .replace("{money}", economy.format(economy.balance(player.getUniqueId())))
                .replace("{balance}", economy.format(economy.balance(player.getUniqueId())));
        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try {
                out = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, out);
            } catch (Throwable ignored) {
            }
        }
        return color(out);
    }

    // ------------------------------------------------------------------
    // 出生点保护
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (protectedAt(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c出生点保护范围内无法破坏方块。");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (protectedAt(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§c出生点保护范围内无法放置方块。");
        }
    }

    private boolean protectedAt(Player player, Location location) {
        double radius = settings.getDouble("auxiliary.spawn-protection.radius", 0.0D);
        if (radius <= 0.0D) {
            return false;
        }
        if (player.hasPermission("auroraplus.spawnprotect.bypass") || player.isOp()) {
            return false;
        }
        if (location.getWorld() == null || !location.getWorld().equals(player.getWorld())) {
            return false;
        }
        // 小游戏地图不套用出生点保护
        if (location.getWorld().getName().startsWith("mg_")) {
            return false;
        }
        Location spawn = location.getWorld().getSpawnLocation();
        return location.distanceSquared(spawn) <= radius * radius;
    }

    // ------------------------------------------------------------------
    // 隐身联动
    // ------------------------------------------------------------------

    public boolean isVanished(Player player) {
        return player.getMetadata("aurora_vanish").stream().anyMatch(meta -> meta.asBoolean());
    }

    private void hideFromEveryone(Player player) {
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.equals(player)) {
                other.hidePlayer(plugin, player);
            }
        }
    }

    // ------------------------------------------------------------------
    // /kit
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c只有玩家可以使用该指令。");
            return true;
        }
        ConfigurationSection kits = kits();
        if (kits == null || kits.getKeys(false).isEmpty()) {
            player.sendMessage("§c没有配置任何礼包。");
            return true;
        }
        if (args.length == 0) {
            plugin.menuGui().openKits(player);
            return true;
        }
        giveKit(player, args[0]);
        return true;
    }

    /** 礼包配置段（/kit 指令与礼包界面共用）。 */
    public ConfigurationSection kits() {
        return settings == null ? null : settings.getConfigurationSection("auxiliary.kits");
    }

    /** 该礼包还剩多少毫秒冷却。 */
    public long kitRemain(Player player, String name) {
        ConfigurationSection kits = kits();
        if (kits == null) {
            return 0L;
        }
        ConfigurationSection kit = kits.getConfigurationSection(name.toLowerCase());
        if (kit == null) {
            return 0L;
        }
        long cooldown = kit.getLong("cooldown-seconds", 86400L);
        Map<String, Long> own = cooldowns.get(player.getUniqueId());
        long last = own == null ? 0L : own.getOrDefault(name.toLowerCase(), 0L);
        return Math.max(0L, last + cooldown * 1000L - System.currentTimeMillis());
    }

    /** 领取礼包：权限、冷却、发物品、回执一条龙。界面和指令都走这里。 */
    public boolean giveKit(Player player, String rawName) {
        ConfigurationSection kits = kits();
        if (kits == null) {
            player.sendMessage("§c没有配置任何礼包。");
            return false;
        }
        String name = rawName.toLowerCase();
        ConfigurationSection kit = kits.getConfigurationSection(name);
        if (kit == null) {
            player.sendMessage("§c没有名为 " + name + " 的礼包。");
            return false;
        }
        String permission = kit.getString("permission", "");
        if (!permission.isEmpty() && !player.hasPermission(permission)) {
            player.sendMessage("§c你没有权限领取该礼包。");
            return false;
        }
        long remain = kitRemain(player, name);
        if (remain > 0L) {
            player.sendMessage("§c该礼包还需等待 " + (remain / 1000L / 60L + 1L) + " 分钟。");
            return false;
        }
        List<String> items = kit.getStringList("items");
        int given = 0;
        for (String spec : items) {
            String[] parts = spec.split(":");
            Material material;
            try {
                material = Material.matchMaterial(parts[0].trim().toUpperCase());
            } catch (Throwable ignored) {
                material = null;
            }
            if (material == null) {
                continue;
            }
            int amount;
            try {
                amount = parts.length > 1 ? Math.max(1, Integer.parseInt(parts[1].trim())) : 1;
            } catch (NumberFormatException exception) {
                amount = 1;
            }
            ItemStack stack = new ItemStack(material, Math.min(amount, material.getMaxStackSize()));
            player.getInventory().addItem(stack);
            given++;
        }
        cooldowns.computeIfAbsent(player.getUniqueId(), key -> new HashMap<>())
                .put(name, System.currentTimeMillis());
        player.sendMessage("§a已领取礼包 " + name + "（" + given + " 种物品）。");
        return true;
    }
}
