package com.aurora.studio.plus.task;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/**
 * 定时把过期挂单回收进卖家邮箱。
 */
public final class ExpiryTask implements Runnable {

    private final AuroraPlusPlugin plugin;
    private BukkitTask task;
    private long lastPurge;

    public ExpiryTask(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) {
            task.cancel();
        }
        long interval = plugin.configs().expiryIntervalSeconds() * 20L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 100L, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    @Override
    public void run() {
        try {
            int expired = plugin.market().expireListings();
            if (expired > 0) {
                plugin.getLogger().info("已回收 " + expired + " 件过期商品。");
            }
            long now = System.currentTimeMillis();
            int keepDays = plugin.configs().recordKeepDays();
            if (keepDays > 0 && now - lastPurge > 6 * 3600_000L) {
                lastPurge = now;
                int purged = plugin.records().purge(keepDays);
                if (purged > 0) {
                    plugin.getLogger().info("已清理 " + purged + " 条过期交易记录。");
                }
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("处理过期商品时出错：" + ex.getMessage());
        }
    }
}
