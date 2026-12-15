package com.aurora.studio.plus.util;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 记录死亡点，让 /back 能回到死亡位置。 */
public final class DeathPoint implements Listener {

    private static final Map<UUID, Location> DEATH = new HashMap<>();

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        DEATH.put(player.getUniqueId(), player.getLocation().clone());
    }

    public static Location take(Player player) {
        return DEATH.remove(player.getUniqueId());
    }
}
