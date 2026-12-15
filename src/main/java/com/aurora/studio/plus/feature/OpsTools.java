package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 腐竹运维工具：自动备份、维护模式、/report 举报工单。
 * 配置在 config.yml 的 ops: 段；这些命令只有 OP 可用（/report 除外）。
 */
public final class OpsTools implements Listener, CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final java.util.Set<String> maintenanceWhitelist = new java.util.HashSet<>();
    private final java.util.Map<java.util.UUID, Long> reportCooldown = new java.util.HashMap<>();
    private BukkitTask backupTask;
    private boolean backingUp;

    public OpsTools(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (String name : plugin.getConfig().getStringList("ops.maintenance.whitelist")) {
            maintenanceWhitelist.add(name.toLowerCase());
        }
        ensureTables();
        long hours = plugin.getConfig().getLong("ops.backup.interval-hours", 6L);
        if (hours > 0L) {
            backupTask = Bukkit.getScheduler().runTaskTimer(plugin,
                    () -> Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> backup(null)),
                    hours * 3600L * 20L, hours * 3600L * 20L);
        }
    }

    public void stop() {
        if (backupTask != null) {
            backupTask.cancel();
            backupTask = null;
        }
    }

    // ------------------------------------------------------------------
    // 维护模式
    // ------------------------------------------------------------------

    public boolean maintenance() {
        return plugin.getConfig().getBoolean("ops.maintenance.enabled", false);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(PlayerLoginEvent event) {
        if (!maintenance()) {
            return;
        }
        Player player = event.getPlayer();
        if (player.isOp() || player.hasPermission("auroraplus.ops.maintenance.bypass")
                || maintenanceWhitelist.contains(player.getName().toLowerCase())) {
            return;
        }
        event.disallow(PlayerLoginEvent.Result.KICK_OTHER,
                color(plugin.getConfig().getString("ops.maintenance.kick-message",
                        "&c服务器正在维护，请稍后再来。")));
    }

    private void setMaintenance(boolean enabled) {
        plugin.getConfig().set("ops.maintenance.enabled", enabled);
        plugin.saveConfig();
        if (enabled) {
            String message = color(plugin.getConfig().getString("ops.maintenance.kick-message",
                    "&c服务器正在维护，请稍后再来。"));
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!player.isOp() && !player.hasPermission("auroraplus.ops.maintenance.bypass")
                        && !maintenanceWhitelist.contains(player.getName().toLowerCase())) {
                    player.kickPlayer(message);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 备份
    // ------------------------------------------------------------------

    private File backupDir() {
        File dir = new File(plugin.getDataFolder(),
                plugin.getConfig().getString("ops.backup.directory", "backups"));
        if (!dir.exists() && !dir.mkdirs()) {
            plugin.getLogger().warning("无法创建备份目录：" + dir.getAbsolutePath());
        }
        return dir;
    }

    /** sender 为 null 时是定时任务，不输出消息。 */
    private void backup(CommandSender sender) {
        if (backingUp) {
            if (sender != null) {
                sender.sendMessage("§c上一次备份还在进行中。");
            }
            return;
        }
        backingUp = true;
        long start = System.currentTimeMillis();
        List<String> worlds = plugin.getConfig().getStringList("ops.backup.worlds");
        if (worlds.isEmpty()) {
            worlds = Arrays.asList("world");
        }
        File dir = backupDir();
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File target = new File(dir, "backup-" + stamp + ".zip");
        int files = 0;
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(target))) {
            for (String world : worlds) {
                File folder = new File(Bukkit.getWorldContainer(), world);
                if (!folder.exists()) {
                    continue;
                }
                files += zipFolder(folder, "worlds/" + world + "/", zip, false);
            }
            File pluginFolder = new File(plugin.getDataFolder().getParentFile(), "AuroraPlus");
            if (plugin.getConfig().getBoolean("ops.backup.include-plugin-data", true) && pluginFolder.exists()) {
                files += zipFolder(pluginFolder, "plugins/AuroraPlus/", zip, true);
            }
        } catch (IOException exception) {
            plugin.getLogger().warning("备份失败：" + exception.getMessage());
            if (sender != null) {
                sender.sendMessage("§c备份失败：" + exception.getMessage());
            }
            backingUp = false;
            return;
        }
        int keep = Math.max(1, plugin.getConfig().getInt("ops.backup.keep", 5));
        prune(dir, keep);
        backingUp = false;
        long cost = System.currentTimeMillis() - start;
        plugin.getLogger().info("备份完成：" + target.getName() + "（" + files + " 个文件，" + cost + " ms）");
        if (sender != null) {
            sender.sendMessage("§a备份完成：§f" + target.getName() + "§7（" + files + " 个文件，" + cost + " ms）");
        }
    }

    private int zipFolder(File folder, String prefix, ZipOutputStream zip, boolean skipBackups) throws IOException {
        File[] children = folder.listFiles();
        if (children == null) {
            return 0;
        }
        int count = 0;
        for (File child : children) {
            if (child.isDirectory()) {
                if (skipBackups && child.getName().equalsIgnoreCase("backups")) {
                    continue;
                }
                count += zipFolder(child, prefix + child.getName() + "/", zip, false);
                continue;
            }
            if (child.getName().endsWith(".lock") || child.getName().endsWith(".zip")) {
                continue;
            }
            zip.putNextEntry(new ZipEntry(prefix + child.getName()));
            try (FileInputStream input = new FileInputStream(child)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) > 0) {
                    zip.write(buffer, 0, read);
                }
            }
            zip.closeEntry();
            count++;
        }
        return count;
    }

    private void prune(File dir, int keep) {
        File[] files = dir.listFiles((parent, name) -> name.startsWith("backup-") && name.endsWith(".zip"));
        if (files == null || files.length <= keep) {
            return;
        }
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int index = 0; index < files.length - keep; index++) {
            if (files[index].delete()) {
                plugin.getLogger().info("备份过期已删除：" + files[index].getName());
            }
        }
    }

    // ------------------------------------------------------------------
    // 举报工单
    // ------------------------------------------------------------------

    private void ensureTables() {
        String dialect = String.valueOf(plugin.db().dialect()).toUpperCase();
        String idColumn = dialect.contains("SQLITE")
                ? "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                : dialect.contains("H2")
                ? "id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,"
                : "id BIGINT AUTO_INCREMENT PRIMARY KEY,";
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS ap_reports (" + idColumn
                             + " reporter VARCHAR(32) NOT NULL, target VARCHAR(32) NOT NULL,"
                             + " reason TEXT NOT NULL, created BIGINT NOT NULL,"
                             + " status VARCHAR(16) NOT NULL DEFAULT 'open', handler VARCHAR(32))")) {
            statement.execute();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("ap_reports 建表失败：" + throwable.getMessage());
        }
    }

    private void submit(String reporter, String target, String reason) {
        ensureTables();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO ap_reports (reporter, target, reason, created) VALUES (?,?,?,?)")) {
            statement.setString(1, reporter);
            statement.setString(2, target);
            statement.setString(3, reason);
            statement.setLong(4, System.currentTimeMillis());
            statement.executeUpdate();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("写入举报失败：" + throwable.getMessage());
        }
    }

    /** 举报工单（举报界面用）。 */
    public record Report(long id, String reporter, String target, String reason, long created) {
    }

    public List<Report> openReports() {
        ensureTables();
        List<Report> reports = new ArrayList<>();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, reporter, target, reason, created FROM ap_reports WHERE status = 'open' ORDER BY id")) {
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    reports.add(new Report(set.getLong(1), set.getString(2), set.getString(3),
                            set.getString(4), set.getLong(5)));
                }
            }
        } catch (Throwable ignored) {
        }
        return reports;
    }

    public boolean closeReport(long id, String handler) {
        return close(id, handler);
    }

    private List<String> pending() {
        ensureTables();
        List<String> lines = new ArrayList<>();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, reporter, target, reason FROM ap_reports WHERE status = 'open' ORDER BY id")) {
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    lines.add("#" + set.getLong(1) + " §7" + set.getString(2) + " 举报 §f" + set.getString(3)
                            + " §7：" + set.getString(4));
                }
            }
        } catch (Throwable ignored) {
        }
        return lines;
    }

    private boolean close(long id, String handler) {
        ensureTables();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ap_reports SET status = 'closed', handler = ? WHERE id = ?")) {
            statement.setString(1, handler);
            statement.setLong(2, id);
            return statement.executeUpdate() > 0;
        } catch (Throwable throwable) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 命令
    // ------------------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        switch (name) {
            case "maintenance" -> {
                if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.maintenance")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
                    sender.sendMessage(maintenance() ? "§a维护模式：开启" : "§7维护模式：关闭");
                    return true;
                }
                if (args[0].equalsIgnoreCase("on")) {
                    setMaintenance(true);
                    sender.sendMessage("§a已开启维护模式，普通玩家已踢出，且暂时无法进入。");
                    return true;
                }
                if (args[0].equalsIgnoreCase("off")) {
                    setMaintenance(false);
                    sender.sendMessage("§a已关闭维护模式。");
                    return true;
                }
                if (args[0].equalsIgnoreCase("allow") && args.length >= 2) {
                    maintenanceWhitelist.add(args[1].toLowerCase());
                    plugin.getConfig().set("ops.maintenance.whitelist", new ArrayList<>(maintenanceWhitelist));
                    plugin.saveConfig();
                    sender.sendMessage("§a维护期已放行：" + args[1]);
                    return true;
                }
                if (args[0].equalsIgnoreCase("deny") && args.length >= 2) {
                    maintenanceWhitelist.remove(args[1].toLowerCase());
                    plugin.getConfig().set("ops.maintenance.whitelist", new ArrayList<>(maintenanceWhitelist));
                    plugin.saveConfig();
                    sender.sendMessage("§7已取消放行：" + args[1]);
                    return true;
                }
                sender.sendMessage("§c用法：/maintenance on|off|status|allow <玩家>|deny <玩家>");
            }
            case "backup" -> {
                if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.backup")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                sender.sendMessage("§7开始备份，请稍候……");
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> backup(sender));
            }
            case "report" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("§c只有玩家可以举报。");
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage("§c用法：/report <玩家> <理由>");
                    return true;
                }
                long cooldown = plugin.getConfig().getLong("ops.report.cooldown-seconds", 60L) * 1000L;
                long last = reportCooldown.getOrDefault(player.getUniqueId(), 0L);
                if (System.currentTimeMillis() - last < cooldown) {
                    player.sendMessage("§c举报太频繁，请稍后再试。");
                    return true;
                }
                reportCooldown.put(player.getUniqueId(), System.currentTimeMillis());
                submit(player.getName(), args[0], String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                player.sendMessage("§a举报已提交，管理员会尽快处理。");
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.isOp() || online.hasPermission("auroraplus.ops.reports")) {
                        online.sendMessage("§e新举报：§f" + player.getName() + " §7举报 §f" + args[0]);
                    }
                }
            }
            case "reports" -> {
                if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.reports")) {
                    sender.sendMessage("§c没有权限。");
                    return true;
                }
                if (args.length >= 2 && args[0].equalsIgnoreCase("close")) {
                    long id;
                    try {
                        id = Long.parseLong(args[1]);
                    } catch (NumberFormatException exception) {
                        sender.sendMessage("§c编号不正确。");
                        return true;
                    }
                    sender.sendMessage(close(id, sender.getName()) ? "§a已标记 #" + id + " 为已处理。"
                            : "§c没有这条举报或已处理。");
                    return true;
                }
                if (sender instanceof Player staff && args.length == 0) {
                    plugin.menuGui().openReports(staff);
                    return true;
                }
                List<String> lines = pending();
                if (lines.isEmpty()) {
                    sender.sendMessage("§7没有未处理的举报。");
                    return true;
                }
                sender.sendMessage("§b=== 未处理举报（" + lines.size() + "）===");
                for (String line : lines) {
                    sender.sendMessage(line);
                }
                sender.sendMessage("§7处理：/reports close <编号>");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static String color(String input) {
        return org.bukkit.ChatColor.translateAlternateColorCodes('&', input == null ? "" : input);
    }
}
