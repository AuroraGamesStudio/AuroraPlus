package com.aurora.studio.plus.claim;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Claim;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 领地保护：方块、容器、容器实体、爆炸、火焰、活塞、PvP、进入提示。 */
public final class ClaimListener implements Listener {

    private final AuroraPlusPlugin plugin;
    private final ClaimService claims;
    private final Msg msg;
    private final Map<UUID, Long> currentClaim = new HashMap<>();
    private final Map<UUID, Long> lastWarn = new HashMap<>();

    public ClaimListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.claims = plugin.claims();
        this.msg = plugin.msg();
    }

    // ------------------------------------------------------------------
    // 选区与交互
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null) {
            return;
        }
        if (claims.isWand(event.getItem())) {
            if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
                event.setCancelled(true);
                claims.select(player, block, true);
                return;
            }
            if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                event.setCancelled(true);
                claims.select(player, block, false);
                return;
            }
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.PHYSICAL) {
            return;
        }
        Location location = block.getLocation();
        Claim claim = claims.claimAt(location);
        if (claim == null || claims.isMember(claim, player) || player.hasPermission("auroraplus.claim.admin")) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL) {
            if (block.getType() == Material.FARMLAND && !claims.canBuild(player, location)) {
                event.setCancelled(true);
            }
            return;
        }
        if (block.getState() instanceof Container || block.getType() == Material.ENDER_CHEST) {
            if (!claims.canContainer(player, location)) {
                event.setCancelled(true);
                msg.send(player, "&c这是 " + claim.ownerName + " 的领地，你不能打开这里的容器。");
            }
            return;
        }
        if (isUseBlock(block.getType()) && !claims.canUse(player, location)) {
            event.setCancelled(true);
            msg.send(player, "&c这是 " + claim.ownerName + " 的领地，外人不能使用这个方块。");
        }
    }

    private boolean isUseBlock(Material material) {
        String name = material.name();
        return name.endsWith("_DOOR") || name.endsWith("_TRAPDOOR") || name.endsWith("_FENCE_GATE")
                || name.endsWith("_BUTTON") || name.endsWith("_PRESSURE_PLATE")
                || material == Material.LEVER || name.endsWith("_BED")
                || material == Material.NOTE_BLOCK || material == Material.JUKEBOX
                || material == Material.ANVIL || material == Material.BELL
                || material == Material.ENCHANTING_TABLE || material == Material.CRAFTING_TABLE
                || material == Material.CAKE;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (claims.canBuild(event.getPlayer(), event.getBlock().getLocation())) {
            return;
        }
        event.setCancelled(true);
        Claim claim = claims.claimAt(event.getBlock().getLocation());
        msg.send(event.getPlayer(), "&c你不能在 " + (claim == null ? "别人" : claim.ownerName)
                + " 的领地里破坏方块。");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (claims.canBuild(event.getPlayer(), event.getBlock().getLocation())) {
            return;
        }
        event.setCancelled(true);
        Claim claim = claims.claimAt(event.getBlock().getLocation());
        msg.send(event.getPlayer(), "&c你不能在 " + (claim == null ? "别人" : claim.ownerName)
                + " 的领地里放置方块。");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (!claims.canBuild(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            msg.send(event.getPlayer(), "&c你不能在这里倒液体。");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (!claims.canBuild(event.getPlayer(), event.getBlock().getLocation())) {
            event.setCancelled(true);
            msg.send(event.getPlayer(), "&c你不能在这里取液体。");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        if (!(entity instanceof ItemFrame) && !(entity instanceof ArmorStand)) {
            return;
        }
        if (!claims.canBuild(event.getPlayer(), entity.getLocation())) {
            event.setCancelled(true);
            msg.send(event.getPlayer(), "&c这是别人的领地，不能动这里的展示框/盔甲架。");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        if (event.getEntity().getLocation() == null) {
            return;
        }
        Claim claim = claims.claimAt(event.getEntity().getLocation());
        if (claim == null) {
            return;
        }
        Entity remover = event.getRemover();
        if (remover instanceof Player player && claims.isMember(claim, player)) {
            return;
        }
        event.setCancelled(true);
    }

    // ------------------------------------------------------------------
    // 战斗与爆炸
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity victim = event.getEntity();
        Player attacker = resolveAttacker(event.getDamager());
        if (attacker == null) {
            return;
        }
        if (victim instanceof Player defender) {
            if (claims.pvpAllowed(victim.getLocation()) && claims.pvpAllowed(attacker.getLocation())) {
                return;
            }
            Claim claim = claims.claimAt(victim.getLocation());
            if (claim == null) {
                claim = claims.claimAt(attacker.getLocation());
            }
            if (claim != null) {
                event.setCancelled(true);
                msg.send(attacker, "&c领地 &f" + claim.name + " &c内禁止 PvP。");
            }
            return;
        }
        if (!claims.canBuild(attacker, victim.getLocation())) {
            event.setCancelled(true);
            msg.send(attacker, "&c这是别人的领地，不能攻击这里的动物/实体。");
        }
    }

    private Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onExplode(EntityExplodeEvent event) {
        if (event.blockList().isEmpty()) {
            return;
        }
        event.blockList().removeIf(block -> !claims.explosionAllowed(block.getLocation()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (event.blockList().isEmpty()) {
            return;
        }
        event.blockList().removeIf(block -> !claims.explosionAllowed(block.getLocation()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onIgnite(BlockIgniteEvent event) {
        if (claims.fireAllowed(event.getBlock().getLocation())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBurn(BlockBurnEvent event) {
        if (claims.fireAllowed(event.getBlock().getLocation())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSpread(BlockSpreadEvent event) {
        if (event.getNewState().getType() != Material.FIRE) {
            return;
        }
        if (claims.fireAllowed(event.getBlock().getLocation())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (pistonBlocked(event.getBlock(), event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (pistonBlocked(event.getBlock(), event.getBlocks(), event.getDirection())) {
            event.setCancelled(true);
        }
    }

    private boolean pistonBlocked(Block piston, java.util.List<Block> blocks, org.bukkit.block.BlockFace direction) {
        Claim pistonClaim = claims.claimAt(piston.getLocation());
        for (Block block : blocks) {
            Claim source = claims.claimAt(block.getLocation());
            Claim target = claims.claimAt(block.getRelative(direction).getLocation());
            if (pistonClaim == null) {
                if (source != null || target != null) {
                    return true;
                }
            } else if (source != pistonClaim || target != pistonClaim) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 进入提示 / 禁止进入
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || (from.getBlockX() == to.getBlockX() && from.getBlockZ() == to.getBlockZ()
                && from.getBlockY() == to.getBlockY() && from.getWorld() == to.getWorld())) {
            return;
        }
        Player player = event.getPlayer();
        Claim claim = claims.claimAt(to);
        Long previous = currentClaim.get(player.getUniqueId());
        long currentId = claim == null ? -1 : claim.id;
        if (previous != null && previous == currentId) {
            return;
        }
        currentClaim.put(player.getUniqueId(), currentId);
        if (claim == null) {
            return;
        }
        if (!claims.isMember(claim, player) && !claim.flag("enter")) {
            long now = System.currentTimeMillis();
            long last = lastWarn.getOrDefault(player.getUniqueId(), 0L);
            if (now - last > 1500L) {
                msg.send(player, "&c领地 &f" + claim.name + " &c禁止外人进入。");
                lastWarn.put(player.getUniqueId(), now);
            }
            event.setTo(from.clone());
            currentClaim.put(player.getUniqueId(), -1L);
            return;
        }
        player.sendActionBar(net.kyori.adventure.text.Component.text(
                "§7进入领地 §b" + claim.name + " §7（§f" + claim.ownerName + "§7）"));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        currentClaim.remove(uuid);
        lastWarn.remove(uuid);
        claims.forget(event.getPlayer());
    }
}
