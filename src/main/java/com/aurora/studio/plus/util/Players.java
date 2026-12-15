package com.aurora.studio.plus.util;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** 玩家名解析：先找在线，再找曾经进过服的离线玩家。 */
public final class Players {

    private Players() {
    }

    public static OfflinePlayer resolve(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        if (offline.hasPlayedBefore() || offline.isOnline()) {
            return offline;
        }
        return null;
    }

    public static String name(OfflinePlayer player) {
        return player.getName() == null ? "未知玩家" : player.getName();
    }
}
