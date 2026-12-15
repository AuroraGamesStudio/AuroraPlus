package com.aurora.studio.plus.task;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/**
 * 金融后台任务：存款利息、信用卡利息、贷款逾期、彩票开奖。
 */
public final class FinanceTask implements Runnable {

    private final AuroraPlusPlugin plugin;
    private BukkitTask task;

    public FinanceTask(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long interval = Math.max(10, plugin.configs().financeTaskSeconds()) * 20L;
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
            plugin.finance().tick();
            plugin.lottery().tick();
        } catch (Exception ex) {
            plugin.getLogger().warning("金融后台任务出错：" + ex.getMessage());
        }
    }
}
