package com.aurora.studio.plus.task;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/**
 * 定时刷新股价。
 */
public final class StockTask implements Runnable {

    private final AuroraPlusPlugin plugin;
    private BukkitTask task;

    public StockTask(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (task != null) {
            task.cancel();
        }
        long interval = Math.max(10, plugin.configs().stockUpdateSeconds()) * 20L;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this, 200L, interval);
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
            plugin.stocks().tick();
        } catch (Exception ex) {
            plugin.getLogger().warning("刷新股价时出错：" + ex.getMessage());
        }
    }
}
