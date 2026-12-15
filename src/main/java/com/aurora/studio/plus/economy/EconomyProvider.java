package com.aurora.studio.plus.economy;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * 经济系统抽象，便于在 Vault 与内置经济之间切换。
 */
public interface EconomyProvider {

    String name();

    double balance(UUID uuid);

    default boolean has(UUID uuid, double amount) {
        return balance(uuid) + 1.0E-6D >= amount;
    }

    boolean withdraw(UUID uuid, double amount);

    boolean deposit(UUID uuid, double amount);

    String format(double amount);

    /** 玩家上线/首次交易时确保账户存在。 */
    default void ensureAccount(Player player) {
    }
}
