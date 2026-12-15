package com.aurora.studio.plus.residence;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 领地事件拦截：把 Residence 的 build / destroy / use / container / enter 和常用旗标落到实际事件上。
 */
public final class ResListener implements Listener {

    private final AuroraPlusPlugin plugin;
    private final ResService res;
    private final Msg msg;
    /** 防止进入提示刷屏。 */
    private final Map<UUID, String> lastZone = new HashMap<>();

    public ResListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.res = plugin.residence();
        this.msg = plugin.msg();
    }

    // ==================================================================
    //  木锄选点
    // ==================================================================
    @EventHandler
    public void onSelect(PlayerInteractEvent event) {
        ItemStack hand = event.getItem();
        if (hand == null || hand.getType() != Material.WOODEN_HOE) {
            return;
        }
        if (hand.getItemMeta() == null || hand.getItemMeta().getDisplayName() == null
                || !hand.getItemMeta().getDisplayName().contains("领地")) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            res.setPoint(player, block.getLocation(), 0);
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            res.setPoint(player, block.getLocation(), 1);
        }
    }

    // ==================================================================
    //  破坏 / 放置
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Location location = event.getBlock().getLocation();
        ResZone zone = res.at(location);
        if (zone == null) {
            return;
        }
        if (!res.can(player, zone, "destroy")) {
            event.setCancelled(true);
            msg.send(player, "&c你不能破坏 &f" + zone.ownerName + " &c的领地。");
            return;
        }
        if (!res.flag(zone, "destroy")) {
            event.setCancelled(true);
            msg.send(player, "&c这块领地禁止破坏方块。");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone == null) {
            return;
        }
        if (!res.can(player, zone, "build")) {
            event.setCancelled(true);
            msg.send(player, "&c你不能在 &f" + zone.ownerName + " &c的领地里放方块。");
            return;
        }
        if (!res.flag(zone, "build")) {
            event.setCancelled(true);
            msg.send(player, "&c这块领地禁止放置方块。");
        }
    }

    // ==================================================================
    //  交互 / 容器
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || block.getType().isAir()) {
            return;
        }
        Player player = event.getPlayer();
        ResZone zone = res.at(block.getLocation());
        if (zone == null) {
            return;
        }
        Material type = block.getType();
        // 踩农田
        if (event.getAction() == Action.PHYSICAL && (type == Material.FARMLAND || type == Material.TURTLE_EGG)) {
            if (!res.flag(zone, "trample") && !res.can(player, zone, "destroy")) {
                event.setCancelled(true);
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        boolean container = isContainer(type);
        String permission = container ? "container" : "use";
        if (!res.can(player, zone, permission)) {
            event.setCancelled(true);
            msg.send(player, container ? "&c你不能打开别人的容器。" : "&c你不能在这里使用这个方块。");
            return;
        }
        if (!container && !res.flag(zone, "use")) {
            event.setCancelled(true);
            msg.send(player, "&c这块领地禁止外人使用按钮和门。");
        }
    }

    private boolean isContainer(Material type) {
        String name = type.name();
        return name.contains("CHEST") || name.equals("BARREL") || name.contains("SHULKER_BOX")
                || name.equals("FURNACE") || name.equals("BLAST_FURNACE") || name.equals("SMOKER")
                || name.equals("HOPPER") || name.equals("DISPENSER") || name.equals("DROPPER")
                || name.equals("BREWING_STAND") || name.equals("BEACON") || name.equals("LECTERN")
                || name.equals("JUKEBOX") || name.equals("CRAFTER");
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Location location = event.getInventory().getLocation();
        if (location == null) {
            return;
        }
        ResZone zone = res.at(location);
        if (zone == null) {
            return;
        }
        if (!res.can(player, zone, "container")) {
            event.setCancelled(true);
            msg.send(player, "&c你不能打开 &f" + zone.ownerName + " &c领地里的容器。");
        }
    }

    // ==================================================================
    //  进入
    // ==================================================================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("auroraplus.residence.admin") || player.isOp()) {
            return;
        }
        ResZone zone = res.at(to);
        String key = zone == null ? "" : zone.name;
        String previous = lastZone.get(player.getUniqueId());
        if (key.equals(previous)) {
            return;
        }
        lastZone.put(player.getUniqueId(), key);
        if (zone == null) {
            return;
        }
        if (!res.can(player, zone, "enter") || !res.flag(zone, "enter")) {
            msg.send(player, "&c你不能进入 &f" + zone.name + "&c。");
            Location back = event.getFrom().clone();
            player.teleport(back);
            lastZone.remove(player.getUniqueId());
        } else if (!zone.owner.equals(player.getUniqueId())) {
            msg.send(player, "&7进入领地 &f" + zone.name + " &7（主人 " + zone.ownerName + "）");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Location to = event.getTo();
        Player player = event.getPlayer();
        if (player.hasPermission("auroraplus.residence.admin") || player.isOp()) {
            return;
        }
        ResZone zone = res.at(to);
        if (zone == null) {
            return;
        }
        if (!res.can(player, zone, "enter") || !res.flag(zone, "enter")) {
            event.setCancelled(true);
            msg.send(player, "&c你不能进入 &f" + zone.name + "&c。");
        }
    }

    // ==================================================================
    //  PvP / 动物 / 怪物
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Player attacker = null;
        if (event.getDamager() instanceof Player player) {
            attacker = player;
        } else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null) {
            return;
        }
        if (event.getEntity() instanceof Player victim) {
            ResZone zone = res.at(victim.getLocation());
            if (zone != null && !res.flag(zone, "pvp")) {
                event.setCancelled(true);
                msg.send(attacker, "&c这块领地不允许 PvP。");
            }
            return;
        }
        if (event.getEntity() instanceof Animals) {
            ResZone zone = res.at(event.getEntity().getLocation());
            if (zone != null && !res.flag(zone, "animalkilling")
                    && !res.can(attacker, zone, "destroy")) {
                event.setCancelled(true);
                msg.send(attacker, "&c这块领地禁止杀动物。");
            }
            return;
        }
        if (event.getEntity() instanceof Monster) {
            ResZone zone = res.at(event.getEntity().getLocation());
            if (zone != null && !res.flag(zone, "mobkilling")
                    && !res.can(attacker, zone, "destroy")) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ResZone zone = res.at(player.getLocation());
        if (zone == null) {
            return;
        }
        if (!res.flag(zone, "damage")) {
            event.setCancelled(true);
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.FIRE
                || event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK
                || event.getCause() == EntityDamageEvent.DamageCause.LAVA) {
            if (!res.flag(zone, "burn")) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ResZone zone = res.at(player.getLocation());
        if (zone != null && !res.flag(zone, "healing")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ResZone zone = res.at(player.getLocation());
        if (zone != null && !res.flag(zone, "feed")) {
            event.setCancelled(true);
        }
    }

    // ==================================================================
    //  爆炸 / 火 / 活塞 / 水流
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        ResZone zone = res.at(event.getLocation());
        if (zone == null) {
            return;
        }
        if (!res.flag(zone, "explosion")) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone == null) {
            return;
        }
        switch (event.getCause()) {
            case SPREAD -> {
                if (!res.flag(zone, "fire")) {
                    event.setCancelled(true);
                }
            }
            case LAVA, FIREBALL, EXPLOSION -> {
                if (!res.flag(zone, "ignite")) {
                    event.setCancelled(true);
                }
            }
            default -> { }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone != null && !res.flag(zone, "fire")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        ResZone zone = res.at(event.getToBlock().getLocation());
        if (zone != null && !res.flag(zone, "flow")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPiston(BlockPistonExtendEvent event) {
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone != null && !res.flag(zone, "piston")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone != null && !res.flag(zone, "piston")) {
            event.setCancelled(true);
        }
    }

    // ==================================================================
    //  刷怪 / 怪物破坏
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM
                || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG
                || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND) {
            return;
        }
        ResZone zone = res.at(event.getLocation());
        if (zone != null && !res.flag(zone, "mob-spawning")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player) {
            return;
        }
        ResZone zone = res.at(event.getBlock().getLocation());
        if (zone != null && !res.flag(zone, "mob-griefing")) {
            event.setCancelled(true);
        }
    }

    // ==================================================================
    //  丢 / 捡 / 剪毛 / 拴绳
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ResZone zone = res.at(event.getPlayer().getLocation());
        if (zone != null && !res.flag(zone, "itemdrop") && !res.can(event.getPlayer(), zone, "build")) {
            event.setCancelled(true);
            msg.send(event.getPlayer(), "&c这块领地禁止丢物品。");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        ResZone zone = res.at(event.getEntity().getLocation());
        if (zone != null && !res.flag(zone, "pickup") && !res.can(player, zone, "build")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        ResZone zone = res.at(event.getEntity().getLocation());
        if (zone != null && !res.flag(zone, "shear") && !res.can(event.getPlayer(), zone, "build")) {
            event.setCancelled(true);
            msg.send(event.getPlayer(), "&c这块领地禁止剪羊毛。");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        ResZone zone = res.at(event.getEntity().getLocation());
        if (zone != null && !res.flag(zone, "leash") && !res.can(event.getPlayer(), zone, "build")) {
            event.setCancelled(true);
        }
    }
}