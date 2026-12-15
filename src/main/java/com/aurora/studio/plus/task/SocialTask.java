package com.aurora.studio.plus.task;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.scheduler.BukkitTask;

/** 每秒结算组队博彩，每 10 秒检查好友借款逾期。 */
public final class SocialTask {

    private final AuroraPlusPlugin plugin;
    private BukkitTask task;
    private int counter;

    public SocialTask(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    private void tick() {
        try {
            plugin.parties().tick();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("组队博彩结算失败：" + throwable.getMessage());
        }
        if (++counter % 10 == 0) {
            try {
                plugin.friends().tick();
            } catch (Throwable throwable) {
                plugin.getLogger().warning("好友借款逾期检查失败：" + throwable.getMessage());
            }
        }
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
