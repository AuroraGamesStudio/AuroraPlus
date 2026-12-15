package com.aurora.studio.plus.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.text.DecimalFormat;
import java.util.UUID;

/**
 * Vault 经济桥接。服务器装了 Vault 与任意经济插件时优先使用。
 */
public final class VaultEconomy implements EconomyProvider {

    private static final DecimalFormat FORMAT = new DecimalFormat("#,##0.##");

    private final Economy economy;

    public VaultEconomy(Economy economy) {
        this.economy = economy;
    }

    @Override
    public String name() {
        return "Vault(" + economy.getName() + ")";
    }

    @Override
    public double balance(UUID uuid) {
        return economy.getBalance(offline(uuid));
    }

    @Override
    public boolean withdraw(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        EconomyResponse response = economy.withdrawPlayer(offline(uuid), amount);
        return response.transactionSuccess();
    }

    @Override
    public boolean deposit(UUID uuid, double amount) {
        if (amount <= 0.0D) {
            return true;
        }
        EconomyResponse response = economy.depositPlayer(offline(uuid), amount);
        return response.transactionSuccess();
    }

    @Override
    public String format(double amount) {
        String formatted;
        try {
            formatted = economy.format(amount);
        } catch (Exception ex) {
            formatted = FORMAT.format(amount);
        }
        return formatted == null || formatted.isEmpty() ? FORMAT.format(amount) : formatted;
    }

    private OfflinePlayer offline(UUID uuid) {
        return Bukkit.getOfflinePlayer(uuid);
    }
}
