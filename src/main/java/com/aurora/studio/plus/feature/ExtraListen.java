package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 25 个"装上就生效"的服务器细节：
 * 自动重生、坐标 HUD、耐久提醒、背包满提醒、死亡点、水下呼吸保护、
 * 饥饿锁定、经验保护、掉落保护、聊天防刷屏、命令冷却、欢迎标题……
 */
public final class ExtraListen implements Listener {

    private final AuroraPlusPlugin plugin;
    /** 各玩家的开关状态。 */
    private final Set<UUID> autoRespawn = ConcurrentHashMap.newKeySet();
    private final Set<UUID> coordHud = ConcurrentHashMap.newKeySet();
    private final Set<UUID> durabilityWarn = ConcurrentHashMap.newKeySet();
    private final Set<UUID> potionHud = ConcurrentHashMap.newKeySet();
    private final Set<UUID> hungerLock = ConcurrentHashMap.newKeySet();
    private final Set<UUID> fallProtect = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Location> deathPoint = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMessage = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCommand = new ConcurrentHashMap<>();
    private final Map<UUID, Long> joinTime = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastFullWarn = new ConcurrentHashMap<>();
    private int hudTask = -1;

    public ExtraListen(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        startHud();
    }

    public Set<UUID> autoRespawn() {
        return autoRespawn;
    }

    public Set<UUID> coordHud() {
        return coordHud;
    }

    public Set<UUID> durabilityWarn() {
        return durabilityWarn;
    }

    public Set<UUID> potionHud() {
        return potionHud;
    }

    public Set<UUID> hungerLock() {
        return hungerLock;
    }

    public Set<UUID> fallProtect() {
        return fallProtect;
    }

    public Map<UUID, Location> deathPoints() {
        return deathPoint;
    }

    // ==================================================================
    //  HUD：坐标 / 药水 / 时间
    // ==================================================================
    private void startHud() {
        if (hudTask != -1) {
            return;
        }
        hudTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                List<String> parts = new ArrayList<>();
                if (coordHud.contains(player.getUniqueId())) {
                    Location location = player.getLocation();
                    parts.add("&b" + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ());
                }
                if (potionHud.contains(player.getUniqueId()) && !player.getActivePotionEffects().isEmpty()) {
                    StringBuilder builder = new StringBuilder();
                    player.getActivePotionEffects().forEach(effect ->
                            builder.append("&d").append(effect.getType().getKey().getKey())
                                    .append("&7:").append(effect.getDuration() / 20).append("s "));
                    parts.add(builder.toString());
                }
                if (!parts.isEmpty()) {
                    player.sendActionBar(Text.color(String.join(" &8| ", parts)));
                }
            }
        }, 20L, 20L).getTaskId();
    }

    // ==================================================================
    //  加入 / 离开 / 世界切换
    // ==================================================================
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        joinTime.put(player.getUniqueId(), System.currentTimeMillis());
        int online = Bukkit.getOnlinePlayers().size();
        String title = plugin.getConfig().getString("extra.welcome-title", "&b欢迎来到服务器");
        String subtitle = plugin.getConfig().getString("extra.welcome-subtitle", "&7当前在线 &f%online% &7人");
        player.sendTitle(Text.color(title), Text.color(subtitle.replace("%online%", String.valueOf(online))), 10, 50, 10);
        if (plugin.extraCmds() != null) {
            String ip = "-";
            if (player.getAddress() != null && player.getAddress().getAddress() != null) {
                ip = player.getAddress().getAddress().getHostAddress();
            }
            List<String> records = plugin.extraCmds().loginLog()
                    .computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
            records.add(new java.text.SimpleDateFormat("MM-dd HH:mm").format(new java.util.Date()) + " @" + ip);
            while (records.size() > 20) {
                records.remove(0);
            }
        }
        if (!player.hasPlayedBefore()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(Text.color("&8&l▬▬▬ &b新手指引 &8&l▬▬▬"));
                    player.sendMessage(Text.color("  &f▶ &7输入 &f/menu &7打开功能总览"));
                    player.sendMessage(Text.color("  &f▶ &7输入 &f/kit &7领新手礼包"));
                    player.sendMessage(Text.color("  &f▶ &7输入 &f/res help &7圈一块自己的地"));
                    player.sendMessage(Text.color("&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬"));
                }
            }, 40L);
        }
        // 首次进服摔落保护
        if (plugin.getConfig().getBoolean("extra.fall-protect-join", true)) {
            fallProtect.add(player.getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                fallProtect.remove(player.getUniqueId());
            }, 100L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        joinTime.remove(id);
        coordHud.remove(id);
        if (plugin.getConfig().getBoolean("extra.quit-message", true)) {
            event.setQuitMessage(Text.color("&8[&c-&8] &7" + event.getPlayer().getName() + " &7离开了服务器"));
        }
    }

    @EventHandler
    public void onChangeWorld(PlayerChangedWorldEvent event) {
        if (plugin.getConfig().getBoolean("extra.fall-protect-join", true)) {
            fallProtect.add(event.getPlayer().getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin, () -> fallProtect.remove(event.getPlayer().getUniqueId()), 100L);
        }
    }

    // ==================================================================
    //  摔落保护 / 溺水保护 / 饥饿
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) {
            return;
        }
        if (fallProtect.contains(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        double scale = plugin.getConfig().getDouble("extra.fall-damage-scale", 1.0D);
        if (scale < 1.0D) {
            event.setDamage(event.getDamage() * scale);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHunger(org.bukkit.event.entity.FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (hungerLock.contains(player.getUniqueId()) && event.getFoodLevel() < player.getFoodLevel()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFrozenMove(PlayerMoveEvent event) {
        if (plugin.extraCmds() == null) {
            return;
        }
        if (!plugin.extraCmds().frozen().contains(event.getPlayer().getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
            event.setTo(from.clone());
        }
    }

    @EventHandler
    public void onMoveWater(PlayerMoveEvent event) {
        if (!plugin.getConfig().getBoolean("extra.water-breath", true)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getRemainingAir() < 80 && player.isInWater()) {
            player.setRemainingAir(Math.min(player.getMaximumAir(), player.getRemainingAir() + 40));
        }
    }

    // ==================================================================
    //  死亡 / 重生
    // ==================================================================
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        deathPoint.put(player.getUniqueId(), player.getLocation().clone());
        if (plugin.getConfig().getBoolean("extra.death-message", true)) {
            Location location = player.getLocation();
            event.setDeathMessage(Text.color("&8[&c☠&8] &f" + player.getName() + " &7在 &f"
                    + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ() + " &7阵亡"));
        }
        if (autoRespawn.contains(player.getUniqueId())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && player.isDead()) {
                    player.spigot().respawn();
                }
            }, 20L);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Location point = deathPoint.get(player.getUniqueId());
        if (point != null) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(Text.color("&7上次死亡点：&f" + point.getBlockX() + ", "
                            + point.getBlockY() + ", " + point.getBlockZ() + " &8[&f/backtod&8]"));
                }
            }, 20L);
        }
    }

    // ==================================================================
    //  耐久 / 背包满提醒
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onItemDamage(PlayerItemDamageEvent event) {
        Player player = event.getPlayer();
        if (!durabilityWarn.contains(player.getUniqueId())) {
            return;
        }
        ItemStack item = event.getItem();
        short max = item.getType().getMaxDurability();
        if (max <= 0) {
            return;
        }
        int left = max - item.getDurability() - event.getDamage();
        if (left > 0 && left <= max / 10) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.5F, 1.6F);
            player.sendActionBar(Text.color("&c" + item.getType().name().toLowerCase() + " 快坏了！剩 " + left));
        }
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastFullWarn.get(player.getUniqueId());
        if (last != null && now - last < 15000L) {
            return;
        }
        if (player.getInventory().firstEmpty() == -1) {
            lastFullWarn.put(player.getUniqueId(), now);
            player.sendActionBar(Text.color("&c背包满了，捡不起更多东西"));
        }
    }

    // ==================================================================
    //  经验球吸引
    // ==================================================================
    @EventHandler
    public void onOrbSpawn(org.bukkit.event.entity.EntitySpawnEvent event) {
        if (!(event.getEntity() instanceof ExperienceOrb orb)) {
            return;
        }
        if (!plugin.getConfig().getBoolean("extra.exp-attract", true)) {
            return;
        }
        Player nearest = null;
        double best = 100.0D;
        for (Player player : orb.getWorld().getPlayers()) {
            if (player.getGameMode() == GameMode.SPECTATOR) {
                continue;
            }
            double distance = player.getLocation().distanceSquared(orb.getLocation());
            if (distance < best) {
                best = distance;
                nearest = player;
            }
        }
        if (nearest != null) {
            orb.setVelocity(nearest.getLocation().toVector().subtract(orb.getLocation().toVector()).normalize().multiply(0.6D));
        }
    }

    // ==================================================================
    //  聊天防刷屏 / 命令冷却
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("auroraplus.extra.bypass")) {
            return;
        }
        long interval = plugin.getConfig().getLong("extra.chat-interval-ms", 800L);
        if (interval <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(player.getUniqueId());
        if (last != null && now - last < interval) {
            event.setCancelled(true);
            player.sendMessage(Text.color("&c别刷屏，慢一点。"));
            return;
        }
        lastMessage.put(player.getUniqueId(), now);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission("auroraplus.extra.bypass")) {
            return;
        }
        String command = event.getMessage().toLowerCase();
        if (command.startsWith("/login") || command.startsWith("/register") || command.startsWith("/ap")) {
            return;
        }
        long interval = plugin.getConfig().getLong("extra.command-interval-ms", 300L);
        if (interval <= 0) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastCommand.get(player.getUniqueId());
        if (last != null && now - last < interval) {
            event.setCancelled(true);
            player.sendMessage(Text.color("&7命令太快了，等一下。"));
            return;
        }
        lastCommand.put(player.getUniqueId(), now);
    }
}