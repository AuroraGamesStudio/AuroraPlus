package com.aurora.studio.plus.economy;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.Bukkit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * PlayerPoints（点券）经济桥接。点券是整数货币，交易时四舍五入。
 */
public final class PointsEconomy implements EconomyProvider {

    private final AuroraPlusPlugin plugin;
    private final PlayerPointsAPI api;

    private PointsEconomy(AuroraPlusPlugin plugin, PlayerPointsAPI api) {
        this.plugin = plugin;
        this.api = api;
    }

    /** 服务器没有 PlayerPoints 时返回 null。 */
    public static PointsEconomy create(AuroraPlusPlugin plugin) {
        if (Bukkit.getPluginManager().getPlugin("PlayerPoints") == null) {
            return null;
        }
        try {
            PlayerPoints instance = PlayerPoints.getInstance();
            if (instance == null) {
                return null;
            }
            return new PointsEconomy(plugin, instance.getAPI());
        } catch (Throwable throwable) {
            plugin.getLogger().warning("接入 PlayerPoints 失败：" + throwable.getMessage());
            return null;
        }
    }

    @Override
    public String name() {
        return "PlayerPoints(点券)";
    }

    @Override
    public double balance(UUID uuid) {
        try {
            return api.look(uuid);
        } catch (Throwable throwable) {
            return 0.0D;
        }
    }

    @Override
    public boolean withdraw(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        int points = toInt(amount);
        if (points <= 0) {
            return true;
        }
        try {
            return api.take(uuid, points);
        } catch (Throwable throwable) {
            return false;
        }
    }

    @Override
    public boolean deposit(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        int points = toInt(amount);
        if (points <= 0) {
            return true;
        }
        try {
            return api.give(uuid, points);
        } catch (Throwable throwable) {
            return false;
        }
    }

    @Override
    public String format(double amount) {
        return plugin.economies().symbol(com.aurora.studio.plus.model.MoneyCurrency.POINTS) + toInt(amount);
    }

    private int toInt(double amount) {
        return BigDecimal.valueOf(amount).setScale(0, RoundingMode.HALF_UP).intValue();
    }
}
