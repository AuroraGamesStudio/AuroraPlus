package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** 每日签到：一天一次，连签有额外奖励，记录写进 ap_daily。 */
public final class Daily implements CommandExecutor {

    public record Info(boolean claimedToday, int streak, double nextReward) {
    }

    public enum Result {
        OK, ALREADY, DISABLED
    }

    public record Claim(Result result, double reward, int streak) {
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public Daily(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        ensureTable();
    }

    private void ensureTable() {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS ap_daily (uuid VARCHAR(36) PRIMARY KEY,"
                             + " last_day VARCHAR(10), streak INT NOT NULL DEFAULT 0)")) {
            statement.execute();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("ap_daily 建表失败：" + throwable.getMessage());
        }
    }

    private String today() {
        return LocalDate.now().toString();
    }

    private String[] row(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT last_day, streak FROM ap_daily WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet set = statement.executeQuery()) {
                if (set.next()) {
                    return new String[]{set.getString(1), String.valueOf(set.getInt(2))};
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 连签奖励：基础 + 每连一天加一点，封顶。 */
    public double rewardForStreak(int streak) {
        double base = plugin.getConfig().getDouble("daily.base-reward", 500.0D);
        double bonus = plugin.getConfig().getDouble("daily.streak-bonus", 100.0D);
        double cap = plugin.getConfig().getDouble("daily.max-bonus", 1000.0D);
        double extra = Math.min(cap, Math.max(0, streak - 1) * bonus);
        return base + extra;
    }

    public Info info(UUID uuid) {
        LocalDate now = LocalDate.now();
        String[] row = row(uuid);
        if (row == null) {
            return new Info(false, 0, rewardForStreak(1));
        }
        boolean claimed = today().equals(row[0]);
        int streak = Integer.parseInt(row[1]);
        int nextStreak = claimed ? streak : streakForNext(row[0], streak);
        return new Info(claimed, streak, rewardForStreak(nextStreak));
    }

    private int streakForNext(String lastDay, int streak) {
        try {
            LocalDate last = LocalDate.parse(lastDay);
            long gap = ChronoUnit.DAYS.between(last, LocalDate.now());
            return gap == 1L ? streak + 1 : 1;
        } catch (Throwable throwable) {
            return 1;
        }
    }

    public Claim claim(Player player) {
        if (!plugin.getConfig().getBoolean("daily.enabled", true)) {
            return new Claim(Result.DISABLED, 0.0D, 0);
        }
        String[] row = row(player.getUniqueId());
        int streak;
        if (row == null) {
            streak = 1;
        } else if (today().equals(row[0])) {
            return new Claim(Result.ALREADY, 0.0D, Integer.parseInt(row[1]));
        } else {
            streak = streakForNext(row[0], Integer.parseInt(row[1]));
        }
        double reward = rewardForStreak(streak);
        try (Connection connection = plugin.db().connection()) {
            String sql = row == null
                    ? "INSERT INTO ap_daily (uuid, last_day, streak) VALUES (?,?,?)"
                    : "UPDATE ap_daily SET last_day = ?, streak = ? WHERE uuid = ?";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                if (row == null) {
                    statement.setString(1, player.getUniqueId().toString());
                    statement.setString(2, today());
                    statement.setInt(3, streak);
                } else {
                    statement.setString(1, today());
                    statement.setInt(2, streak);
                    statement.setString(3, player.getUniqueId().toString());
                }
                statement.executeUpdate();
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("签到写入失败：" + throwable.getMessage());
            return new Claim(Result.ALREADY, 0.0D, streak);
        }
        plugin.economy().deposit(player.getUniqueId(), reward);
        if (plugin.getConfig().getBoolean("daily.broadcast", true) && streak >= 7) {
            Bukkit.broadcastMessage("§6[签到] §f" + player.getName() + " §7已连续签到 §e" + streak + " §7天！");
        }
        return new Claim(Result.OK, reward, streak);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以签到。");
            return true;
        }
        plugin.menuGui().openDaily(player);
        return true;
    }
}