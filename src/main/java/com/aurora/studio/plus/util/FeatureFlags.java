package com.aurora.studio.plus.util;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

/**
 * 功能开关：全部从 config.yml 的 features: 段读取，默认全开。
 * 关闭的功能不会注册监听器、也不会响应对应子命令。
 */
public final class FeatureFlags {

    private final FileConfiguration config;

    public FeatureFlags(Plugin plugin) {
        this.config = plugin.getConfig();
    }

    private boolean on(String key) {
        return config.getBoolean("features." + key, true);
    }

    public boolean market() {
        return on("market");
    }

    public boolean auction() {
        return on("auction");
    }

    public boolean mailbox() {
        return on("mailbox");
    }

    public boolean stock() {
        return on("stock");
    }

    public boolean bank() {
        return on("bank");
    }

    public boolean loan() {
        return on("loan");
    }

    public boolean creditCard() {
        return on("credit-card");
    }

    public boolean depositCard() {
        return on("deposit-card");
    }

    public boolean lottery() {
        return on("lottery");
    }

    public boolean gamble() {
        return on("gamble");
    }

    public boolean friend() {
        return on("friend");
    }

    public boolean party() {
        return on("party");
    }

    public boolean claim() {
        return on("claim");
    }

    public boolean teleport() {
        return on("teleport");
    }

    public boolean ops() {
        return on("ops");
    }

    public boolean guild() {
        return on("guild");
    }

    public boolean achievements() {
        return on("achievements");
    }

    public boolean economyLog() {
        return on("economy-log");
    }

    public boolean playerExtras() {
        return on("player-extras");
    }

    public boolean auxiliary() {
        return on("auxiliary");
    }

    public boolean signShop() {
        return on("sign-shop");
    }

    public boolean adminTools() {
        return on("admin-tools");
    }

    public boolean daily() {
        return on("daily");
    }

    public boolean quickSell() {
        return on("quick-sell");
    }

    public boolean ban() {
        return on("ban");
    }

    public boolean jail() {
        return on("jail");
    }

    public boolean shop() {
        return on("shop");
    }

    public boolean auth() {
        return on("auth");
    }

    public boolean lock() {
        return on("lock");
    }

    public boolean playerPanel() {
        return on("player-panel");
    }

    public boolean worlds() {
        return on("worlds");
    }

    public boolean whitelist() {
        return on("whitelist");
    }

    public boolean minigames() {
        return on("minigames");
    }

    public boolean autoRestart() {
        return on("auto-restart");
    }

    public boolean gost() {
        return on("gost");
    }

    public boolean itemTools() {
        return on("item-tools");
    }
}
