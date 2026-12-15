package com.aurora.studio.plus.economy;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SqlDatabase;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.util.UUID;

/**
 * 内置经济：余额保存在数据库 am_balances 表中，
 * 适合没有安装 Vault 的独立服务器，也可用于测试。
 */
public final class InternalEconomy implements EconomyProvider {

    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.##");

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase database;

    public InternalEconomy(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.db();
    }

    @Override
    public String name() {
        return "内置经济(" + plugin.configs().currencyName() + ")";
    }

    @Override
    public double balance(UUID uuid) {
        return database.balance(uuid);
    }

    @Override
    public boolean withdraw(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        double current = database.balance(uuid);
        if (current + 1.0E-6D < amount) {
            return false;
        }
        double after = Math.max(0.0D, current - amount);
        database.setBalance(uuid, after);
        database.logEconomy(uuid, null, -amount, after, "withdraw");
        return true;
    }

    @Override
    public boolean deposit(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        double after = database.balance(uuid) + amount;
        database.setBalance(uuid, after);
        database.logEconomy(uuid, null, amount, after, "deposit");
        return true;
    }

    @Override
    public String format(double amount) {
        return plugin.configs().currencySymbol() + FORMAT.format(amount);
    }

    @Override
    public void ensureAccount(Player player) {
        if (!database.hasAccount(player.getUniqueId())) {
            database.createAccount(player.getUniqueId(), player.getName(), plugin.configs().startingBalance());
        }
    }
}
