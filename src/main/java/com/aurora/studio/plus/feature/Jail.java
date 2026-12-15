package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 监狱：/setjail 设点，/jail 关人，/unjail 放人，到点自动释放，越界自动拉回。 */
public final class Jail implements CommandExecutor, Listener {

    public record Inmate(UUID uuid, String name, long until, String by, String reason, String home) {
        public boolean permanent() {
            return until <= 0L;
        }

        public long remain() {
            return permanent() ? -1L : Math.max(0L, until - System.currentTimeMillis());
        }
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private BukkitTask task;

    public Jail(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        ensureTable();
    }

    private void ensureTable() {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS ap_jails (uuid VARCHAR(36) PRIMARY KEY, name VARCHAR(32),"
                             + " until BIGINT NOT NULL, by_name VARCHAR(32), reason TEXT, home VARCHAR(255))")) {
            statement.execute();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("ap_jails 建表失败：" + throwable.getMessage());
        }
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::releaseExpired, 1200L, 1200L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    // ==================================================================
    // 数据
    // ==================================================================

    public Location jailLocation() {
        Object raw = plugin.getConfig().get("jail.location");
        return raw instanceof Location location ? location : null;
    }

    public Inmate info(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT uuid, name, until, by_name, reason, home FROM ap_jails WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet set = statement.executeQuery()) {
                if (set.next()) {
                    return new Inmate(uuid, set.getString(2), set.getLong(3), set.getString(4),
                            set.getString(5), set.getString(6));
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public boolean isJailed(UUID uuid) {
        return info(uuid) != null;
    }

    public List<Inmate> list() {
        List<Inmate> list = new ArrayList<>();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT uuid, name, until, by_name, reason, home FROM ap_jails ORDER BY until")) {
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    UUID uuid;
                    try {
                        uuid = UUID.fromString(set.getString(1));
                    } catch (Throwable throwable) {
                        continue;
                    }
                    list.add(new Inmate(uuid, set.getString(2), set.getLong(3), set.getString(4),
                            set.getString(5), set.getString(6)));
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private static String encode(Location location) {
        if (location == null || location.getWorld() == null) {
            return "";
        }
        return location.getWorld().getName() + "," + location.getX() + "," + location.getY() + ","
                + location.getZ() + "," + location.getYaw() + "," + location.getPitch();
    }

    private static Location decode(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length < 4) {
            return null;
        }
        org.bukkit.World world = Bukkit.getWorld(parts[0]);
        if (world == null) {
            return null;
        }
        try {
            double x = Double.parseDouble(parts[1]);
            double y = Double.parseDouble(parts[2]);
            double z = Double.parseDouble(parts[3]);
            float yaw = parts.length > 4 ? Float.parseFloat(parts[4]) : 0.0F;
            float pitch = parts.length > 5 ? Float.parseFloat(parts[5]) : 0.0F;
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    // ==================================================================
    // 关 / 放
    // ==================================================================

    public boolean jail(Player player, long minutes, String reason, String by) {
        Location jail = jailLocation();
        if (jail == null) {
            return false;
        }
        long until = minutes <= 0L ? 0L : System.currentTimeMillis() + minutes * 60_000L;
        String home = encode(player.getLocation());
        try (Connection connection = plugin.db().connection()) {
            boolean exists;
            try (PreparedStatement check = connection.prepareStatement("SELECT 1 FROM ap_jails WHERE uuid = ?")) {
                check.setString(1, player.getUniqueId().toString());
                try (ResultSet set = check.executeQuery()) {
                    exists = set.next();
                }
            }
            String sql = exists
                    ? "UPDATE ap_jails SET name = ?, until = ?, by_name = ?, reason = ?, home = ? WHERE uuid = ?"
                    : "INSERT INTO ap_jails (name, until, by_name, reason, home, uuid) VALUES (?,?,?,?,?,?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, player.getName());
                statement.setLong(2, until);
                statement.setString(3, by);
                statement.setString(4, reason);
                statement.setString(5, home);
                statement.setString(6, player.getUniqueId().toString());
                statement.executeUpdate();
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("关押写入失败：" + throwable.getMessage());
            return false;
        }
        player.teleport(jail);
        return true;
    }

    public boolean release(Player player, boolean teleportHome) {
        Inmate inmate = info(player.getUniqueId());
        if (inmate == null) {
            return false;
        }
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM ap_jails WHERE uuid = ?")) {
            statement.setString(1, player.getUniqueId().toString());
            statement.executeUpdate();
        } catch (Throwable ignored) {
        }
        if (teleportHome) {
            Location home = decode(inmate.home());
            if (home != null) {
                player.teleport(home);
            } else {
                Location jail = jailLocation();
                if (jail != null && jail.getWorld() != null) {
                    player.teleport(jail.getWorld().getSpawnLocation());
                }
            }
        }
        return true;
    }

    /** 离线释放：只清记录，人下次上线就是普通状态。 */
    public void releaseOffline(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM ap_jails WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            statement.executeUpdate();
        } catch (Throwable ignored) {
        }
    }

    private void releaseExpired() {
        List<Inmate> inmates = list();
        for (Inmate inmate : inmates) {
            if (inmate.permanent() || inmate.remain() > 0L) {
                continue;
            }
            Player player = Bukkit.getPlayer(inmate.uuid());
            if (player != null && player.isOnline()) {
                release(player, true);
                msg.send(player, "&a关押时间已到，你被释放了。");
            } else {
                try (Connection connection = plugin.db().connection();
                     PreparedStatement statement = connection.prepareStatement(
                             "DELETE FROM ap_jails WHERE uuid = ?")) {
                    statement.setString(1, inmate.uuid().toString());
                    statement.executeUpdate();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // ==================================================================
    // 命令
    // ==================================================================

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("setjail")) {
            if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.jail")) {
                msg.send(sender, "&c没有权限。");
                return true;
            }
            if (!(sender instanceof Player player)) {
                msg.send(sender, "&c只有玩家可以设置监狱点。");
                return true;
            }
            plugin.getConfig().set("jail.location", player.getLocation());
            plugin.saveConfig();
            msg.send(player, "&a监狱点已设置为当前位置。");
            return true;
        }
        if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.jail")) {
            msg.send(sender, "&c没有权限。");
            return true;
        }
        switch (name) {
            case "jail" -> jailCommand(sender, args);
            case "unjail" -> unjailCommand(sender, args);
            case "jails" -> {
                if (sender instanceof Player player) {
                    plugin.menuGui().openJails(player);
                } else {
                    List<Inmate> list = list();
                    msg.send(sender, "&b=== 在押（" + list.size() + "）===");
                    for (Inmate inmate : list) {
                        msg.send(sender, "&f" + inmate.name() + " &7"
                                + (inmate.permanent() ? "永久" : "剩 " + TimeUtil.duration(inmate.remain()))
                                + " &8· &7" + inmate.reason());
                    }
                }
            }
            default -> {
            }
        }
        return true;
    }

    private void jailCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/jail <玩家> [分钟] [理由] &7（分钟填 0 = 永久）");
            return;
        }
        if (jailLocation() == null) {
            msg.send(sender, "&c还没设置监狱点，先用 &f/setjail &c在你站的位置设一个。");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(sender, "&c玩家必须在线才能关押。");
            return;
        }
        long minutes = 30L;
        int reasonIndex = 1;
        if (args.length >= 2) {
            try {
                minutes = Long.parseLong(args[1]);
                reasonIndex = 2;
            } catch (NumberFormatException ignored) {
                minutes = 30L;
                reasonIndex = 1;
            }
        }
        String reason = args.length > reasonIndex
                ? String.join(" ", java.util.Arrays.copyOfRange(args, reasonIndex, args.length))
                : "违反服务器规则";
        if (!jail(target, minutes, reason, sender.getName())) {
            msg.send(sender, "&c关押失败，检查一下监狱点设置。");
            return;
        }
        msg.send(sender, "&a已把 &f" + target.getName() + " &a关进监狱"
                + (minutes <= 0L ? "（永久）" : "（" + minutes + " 分钟）") + "，理由：" + reason);
        msg.send(target, "&c你被关进监狱" + (minutes <= 0L ? "（永久）" : "（" + minutes + " 分钟）")
                + "，理由：" + reason);
    }

    private void unjailCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/unjail <玩家>");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        Player online = target.isOnline() ? target.getPlayer() : null;
        if (online == null) {
            if (info(target.getUniqueId()) == null) {
                msg.send(sender, "&7" + args[0] + " 不在监狱里。");
                return;
            }
            try (Connection connection = plugin.db().connection();
                 PreparedStatement statement = connection.prepareStatement("DELETE FROM ap_jails WHERE uuid = ?")) {
                statement.setString(1, target.getUniqueId().toString());
                statement.executeUpdate();
            } catch (Throwable ignored) {
            }
            msg.send(sender, "&a已释放（离线）&f" + args[0] + "&a。");
            return;
        }
        if (release(online, true)) {
            msg.send(sender, "&a已释放 &f" + online.getName() + "&a。");
            msg.send(online, "&a你被释放了。");
        } else {
            msg.send(sender, "&7" + args[0] + " 不在监狱里。");
        }
    }

    // ==================================================================
    // 越界拉回
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMove(PlayerMoveEvent event) {
        if (!plugin.getConfig().getBoolean("jail.enabled", true)) {
            return;
        }
        Location jail = jailLocation();
        if (jail == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!isJailed(player.getUniqueId())) {
            return;
        }
        if (player.isOp() || player.hasPermission("auroraplus.ops.jail")) {
            return;
        }
        double radius = plugin.getConfig().getDouble("jail.radius", 8.0D);
        Location to = event.getTo();
        if (to.getWorld() == null || !to.getWorld().equals(jail.getWorld())
                || to.distance(jail) > radius) {
            event.setTo(jail);
            msg.send(player, "&c你不能离开监狱。");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (!isJailed(player.getUniqueId()) || player.hasPermission("auroraplus.ops.jail")) {
            return;
        }
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN) {
            return;
        }
        Location jail = jailLocation();
        if (jail == null) {
            return;
        }
        event.setTo(jail);
        msg.send(player, "&c你不能用传送离开监狱。");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Inmate inmate = info(player.getUniqueId());
        if (inmate == null) {
            return;
        }
        Location jail = jailLocation();
        if (jail != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.teleport(jail);
                    msg.send(player, "&c你还在监狱里"
                            + (inmate.permanent() ? "（永久）" : "（剩 " + TimeUtil.duration(inmate.remain()) + "）"));
                }
            }, 20L);
        }
    }
}