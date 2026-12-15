package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 封禁系统：/ban /tempban /unban /banlist，登录时拦截。 */
public final class BanSystem implements CommandExecutor, Listener {

    public record Ban(UUID uuid, String name, long until, String reason, String by, long created) {
        public boolean permanent() {
            return until <= 0L;
        }

        public long remain() {
            return permanent() ? -1L : Math.max(0L, until - System.currentTimeMillis());
        }
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public BanSystem(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        ensureTable();
    }

    private void ensureTable() {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS ap_bans (uuid VARCHAR(36) PRIMARY KEY, name VARCHAR(32),"
                             + " until BIGINT NOT NULL, reason TEXT, by_name VARCHAR(32), created BIGINT NOT NULL)")) {
            statement.execute();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("ap_bans 建表失败：" + throwable.getMessage());
        }
    }

    /** 把 30m / 12h / 7d / 90s 解析成毫秒，解析不出来返回 -1。 */
    public static long parseDuration(String input) {
        if (input == null || input.isBlank()) {
            return -1L;
        }
        String text = input.toLowerCase(Locale.ROOT).trim();
        if (text.equals("permanent") || text.equals("0")) {
            return 0L;
        }
        char unit = text.charAt(text.length() - 1);
        String digits = Character.isDigit(unit) ? text : text.substring(0, text.length() - 1);
        long amount;
        try {
            amount = Long.parseLong(digits);
        } catch (NumberFormatException exception) {
            return -1L;
        }
        long factor = switch (unit) {
            case 's' -> 1000L;
            case 'm' -> 60_000L;
            case 'h' -> 3_600_000L;
            case 'd' -> 86_400_000L;
            default -> Character.isDigit(unit) ? 60_000L : -1L;
        };
        if (factor < 0) {
            return -1L;
        }
        return amount * factor;
    }

    public Ban info(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT uuid, name, until, reason, by_name, created FROM ap_bans WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet set = statement.executeQuery()) {
                if (set.next()) {
                    Ban ban = new Ban(uuid, set.getString(2), set.getLong(3), set.getString(4),
                            set.getString(5), set.getLong(6));
                    if (!ban.permanent() && ban.remain() <= 0L) {
                        unban(uuid);
                        return null;
                    }
                    return ban;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public void ban(OfflinePlayer target, long durationMillis, String reason, String by) {
        long until = durationMillis <= 0L ? 0L : System.currentTimeMillis() + durationMillis;
        try (Connection connection = plugin.db().connection()) {
            boolean exists;
            try (PreparedStatement check = connection.prepareStatement("SELECT 1 FROM ap_bans WHERE uuid = ?")) {
                check.setString(1, target.getUniqueId().toString());
                try (ResultSet set = check.executeQuery()) {
                    exists = set.next();
                }
            }
            String sql = exists
                    ? "UPDATE ap_bans SET name = ?, until = ?, reason = ?, by_name = ?, created = ? WHERE uuid = ?"
                    : "INSERT INTO ap_bans (name, until, reason, by_name, created, uuid) VALUES (?,?,?,?,?,?)";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, target.getName() == null ? "?" : target.getName());
                statement.setLong(2, until);
                statement.setString(3, reason);
                statement.setString(4, by);
                statement.setLong(5, System.currentTimeMillis());
                statement.setString(6, target.getUniqueId().toString());
                statement.executeUpdate();
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("封禁写入失败：" + throwable.getMessage());
        }
    }

    public boolean unban(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM ap_bans WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            return statement.executeUpdate() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public List<Ban> list() {
        List<Ban> bans = new ArrayList<>();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT uuid, name, until, reason, by_name, created FROM ap_bans ORDER BY created DESC")) {
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    UUID uuid;
                    try {
                        uuid = UUID.fromString(set.getString(1));
                    } catch (Throwable throwable) {
                        continue;
                    }
                    bans.add(new Ban(uuid, set.getString(2), set.getLong(3), set.getString(4),
                            set.getString(5), set.getLong(6)));
                }
            }
        } catch (Throwable ignored) {
        }
        return bans;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.ban")) {
            msg.send(sender, "&c没有权限。");
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "ban", "tempban" -> banCommand(sender, args, name.equals("tempban"));
            case "unban" -> unbanCommand(sender, args);
            case "banlist" -> listCommand(sender);
            default -> {
            }
        }
        return true;
    }

    private void banCommand(CommandSender sender, String[] args, boolean temporary) {
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/ban <玩家> [时长] [理由] &7| &f/tempban <玩家> <时长> [理由]");
            msg.send(sender, "&7时长写法：&f30m 12h 7d permanent");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        if (target.getName() == null && !target.hasPlayedBefore()) {
            msg.send(sender, "&c找不到这个玩家。");
            return;
        }
        long duration = 0L;
        int reasonIndex = 1;
        if (temporary) {
            if (args.length < 2) {
                msg.send(sender, "&7用法：&f/tempban <玩家> <时长> [理由]");
                return;
            }
            duration = parseDuration(args[1]);
            if (duration < 0L) {
                msg.send(sender, "&c时长写法不对，例：&f30m &7/ &f12h &7/ &f7d");
                return;
            }
            reasonIndex = 2;
        } else if (args.length >= 2) {
            long parsed = parseDuration(args[1]);
            if (parsed > 0L) {
                duration = parsed;
                reasonIndex = 2;
            }
        }
        String reason = args.length > reasonIndex
                ? String.join(" ", java.util.Arrays.copyOfRange(args, reasonIndex, args.length))
                : "违反服务器规则";
        ban(target, duration, reason, sender.getName());
        String targetName = target.getName() == null ? args[0] : target.getName();
        String body = duration <= 0L ? "永久" : TimeUtil.duration(duration);
        msg.send(sender, "&a已封禁 &f" + targetName + " &7（" + body + "），理由：" + reason);
        Bukkit.broadcastMessage("§7[管理] §f" + targetName + " §7被封禁 " + body + "：§f" + reason);
        org.bukkit.entity.Player online = target.isOnline() ? target.getPlayer() : null;
        if (online != null) {
            online.kick(net.kyori.adventure.text.Component.text("§c你已被封禁（" + body + "）：" + reason));
        }
    }

    private void unbanCommand(CommandSender sender, String[] args) {
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/unban <玩家>");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        msg.send(sender, unban(target.getUniqueId())
                ? "&a已解封 &f" + args[0] + "&a。"
                : "&7" + args[0] + " 没有被封禁。");
    }

    private void listCommand(CommandSender sender) {
        List<Ban> bans = list();
        msg.send(sender, "&b=== 封禁名单（" + bans.size() + "）===");
        if (bans.isEmpty()) {
            msg.send(sender, "&7当前没有封禁记录。");
            return;
        }
        for (Ban ban : bans) {
            String body = ban.permanent() ? "永久" : "剩 " + TimeUtil.duration(ban.remain());
            msg.send(sender, "&f" + ban.name() + " &8· &7" + body + " &8· &7" + ban.reason()
                    + " &8· &7" + ban.by());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (!plugin.getConfig().getBoolean("features.ban", true)) {
            return;
        }
        Ban ban = info(event.getUniqueId());
        if (ban == null) {
            return;
        }
        String body = ban.permanent() ? "永久" : TimeUtil.duration(ban.remain());
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED,
                net.kyori.adventure.text.Component.text(
                        "§c你已被封禁（" + body + "）\n§7原因：" + ban.reason()));
    }
}