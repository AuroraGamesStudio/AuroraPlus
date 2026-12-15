package com.aurora.studio.plus.teleport;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/** 传送读条期间移动或受伤则打断。 */
public final class TeleportListener implements Listener {

    private final AuroraPlusPlugin plugin;
    private final TeleportService teleports;

    public TeleportListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.teleports = plugin.teleports();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        TeleportService.Pending pending = teleports.pending(event.getPlayer().getUniqueId());
        if (pending == null) {
            return;
        }
        Location origin = pending.origin();
        Location to = event.getTo();
        if (origin.getWorld() != to.getWorld() || origin.distanceSquared(to) > 2.25D) {
            teleports.cancel(event.getPlayer(), true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (teleports.pending(player.getUniqueId()) != null) {
            teleports.cancel(player, true);
        }
    }
}
