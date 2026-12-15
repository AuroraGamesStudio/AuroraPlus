package com.aurora.studio.plus.listener;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * 玩家上线：建立经济账户、自动领取邮箱。
 */
public final class PlayerListener implements Listener {

    private final AuroraPlusPlugin plugin;

    public PlayerListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.economy().ensureAccount(player);

        if (!plugin.configs().autoClaimOnJoin()) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            int claimed = plugin.market().claimAll(player, false);
            if (claimed > 0) {
                player.sendMessage(plugin.messages().prefixed("mailbox.auto-claimed", "count", claimed));
            }
        }, 20L);
    }
}
