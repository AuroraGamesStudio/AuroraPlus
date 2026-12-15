package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一堆"装上就生效"的原版增强，全部可以在 config.yml 的 qol: 段单独关掉。
 * 铁块电梯、自动熔炼、自动补种、自动砍树、自动拾取等等。
 */
public final class QolListener implements Listener {

    private static final Set<Material> ELEVATOR = EnumSet.of(
            Material.IRON_BLOCK, Material.GOLD_BLOCK, Material.DIAMOND_BLOCK, Material.EMERALD_BLOCK);

    /** 电梯传送冷却，避免一帧一次抽搐。 */
    private final Map<UUID, Long> elevatorCooldown = new ConcurrentHashMap<>();
    /** 玩家刚丢出去的东西不自动吸回来。 */
    private final Map<UUID, Long> justDropped = new ConcurrentHashMap<>();

    private final AuroraPlusPlugin plugin;

    public QolListener(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean on(String key) {
        return plugin.getConfig().getBoolean("qol." + key, qolDefault(key));
    }

    private boolean qolDefault(String key) {
        return switch (key) {
            case "item-merge", "sign-color", "auto-pickup", "auto-smelt", "auto-replant", "tree-feller",
                    "elevator", "plate-jump", "keep-exp", "creeper-safe", "fire-spread" -> true;
            case "magma-safe", "item-forever", "weather-lock", "enderman-grief", "ghast-grief" -> false;
            default -> true;
        };
    }

    // ==================================================================
    //  铁块电梯
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!on("elevator")) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ())) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = elevatorCooldown.get(player.getUniqueId());
        if (last != null && now - last < 400L) {
            return;
        }
        // 客户端和服务端的 Y 有时差半格，往下探 3 格找电梯方块，别因为差一格就不认
        Block elevatorBlock = null;
        Block probe = to.getBlock();
        for (int i = 0; i < 3; i++) {
            if (ELEVATOR.contains(probe.getType())) {
                elevatorBlock = probe;
                break;
            }
            probe = probe.getRelative(0, -1, 0);
        }
        if (elevatorBlock == null) {
            return;
        }
        Location stand = elevatorBlock.getLocation().add(0.5D, 1.0D, 0.5D);
        stand.setX(to.getX());
        stand.setZ(to.getZ());
        Location target = player.isSneaking()
                ? findElevator(stand, -1)
                : findElevator(stand, 1);
        if (target == null) {
            return;
        }
        elevatorCooldown.put(player.getUniqueId(), now);
        player.sendActionBar(org.bukkit.ChatColor.AQUA + "电梯 → Y=" + target.getBlockY());
        player.teleport(target);
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_IRON_DOOR_OPEN, 0.6F, player.isSneaking() ? 0.8F : 1.4F);
    }

    private Location findElevator(Location origin, int direction) {
        // 向下时跳过脚下这块，否则会原地"传送"到同一格
        for (int step = direction < 0 ? 2 : 1; step <= 64; step++) {
            Location point = origin.clone().add(0, step * direction, 0);
            if (point.getY() <= point.getWorld().getMinHeight() + 1
                    || point.getY() >= point.getWorld().getMaxHeight() - 2) {
                return null;
            }
            Block block = point.getBlock();
            if (!ELEVATOR.contains(block.getType())) {
                continue;
            }
            Location landing = block.getLocation().add(0, 1, 0).add(
                    origin.getX() - origin.getBlockX(), 0, origin.getZ() - origin.getBlockZ());
            if (!landing.getBlock().isPassable() || !landing.clone().add(0, 1, 0).getBlock().isPassable()) {
                continue;
            }
            return landing;
        }
        return null;
    }

    // ==================================================================
    //  压力板弹跳
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onPlate(org.bukkit.event.player.PlayerInteractEvent event) {
        if (!on("plate-jump")) {
            return;
        }
        if (event.getAction() != org.bukkit.event.block.Action.PHYSICAL) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !block.getType().name().endsWith("PRESSURE_PLATE")) {
            return;
        }
        Player player = event.getPlayer();
        player.setVelocity(player.getLocation().getDirection().multiply(0.6D).setY(0.75D));
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_SLIME_JUMP, 0.8F, 1.4F);
    }

    // ==================================================================
    //  岩浆块不伤害
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onMagma(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!on("magma-safe")) {
            return;
        }
        if (event.getCause() != org.bukkit.event.entity.EntityDamageEvent.DamageCause.HOT_FLOOR) {
            return;
        }
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        event.setCancelled(true);
    }

    // ==================================================================
    //  告示牌颜色代码
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW)
    public void onSign(SignChangeEvent event) {
        if (!on("sign-color")) {
            return;
        }
        for (int i = 0; i < event.getLines().length; i++) {
            String line = event.getLine(i);
            if (line == null || !line.contains("&")) {
                continue;
            }
            event.setLine(i, org.bukkit.ChatColor.translateAlternateColorCodes('&', line));
        }
    }

    // ==================================================================
    //  自动拾取
    // ==================================================================
    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        ItemStack stack = item.getItemStack();
        if (on("item-merge")) {
            mergeNearby(item);
        }
        if (!on("auto-pickup")) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!item.isValid()) {
                return;
            }
            Player nearest = null;
            double best = 4.0D * 4.0D;
            for (Player player : item.getWorld().getPlayers()) {
                if (player.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                Long dropped = justDropped.get(player.getUniqueId());
                if (dropped != null && System.currentTimeMillis() - dropped < 2500L) {
                    continue;
                }
                double distance = player.getLocation().distanceSquared(item.getLocation());
                if (distance < best) {
                    best = distance;
                    nearest = player;
                }
            }
            if (nearest == null) {
                return;
            }
            Map<Integer, ItemStack> left = nearest.getInventory().addItem(item.getItemStack());
            if (left.isEmpty()) {
                item.remove();
            } else {
                item.setItemStack(left.values().iterator().next());
            }
        }, 6L);
        if (stack.getAmount() <= 0) {
            item.remove();
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        justDropped.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
    }

    private void mergeNearby(Item item) {
        if (!item.isValid()) {
            return;
        }
        ItemStack base = item.getItemStack();
        for (Entity entity : item.getNearbyEntities(1.2D, 1.2D, 1.2D)) {
            if (!(entity instanceof Item other) || other.equals(item) || !other.isValid()) {
                continue;
            }
            if (!other.getItemStack().isSimilar(base)) {
                continue;
            }
            int total = base.getAmount() + other.getItemStack().getAmount();
            if (total <= base.getMaxStackSize()) {
                base.setAmount(total);
                other.remove();
            }
        }
        item.setItemStack(base);
    }

    // ==================================================================
    //  自动熔炼 / 自动补种 / 自动砍树
    // ==================================================================
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        Block block = event.getBlock();
        Material type = block.getType();

        if (on("auto-smelt")) {
            Material smelted = smeltResult(type);
            if (smelted != null) {
                event.setDropItems(false);
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.3, 0.5), new ItemStack(smelted));
                return;
            }
        }

        if (on("auto-replant") && isCrop(type)) {
            Material seed = seedOf(type);
            if (seed != null && player.getInventory().containsAtLeast(new ItemStack(seed), 1)) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (block.getType() == Material.AIR) {
                        block.setType(type);
                        if (block.getBlockData() instanceof org.bukkit.block.data.Ageable ageable) {
                            ageable.setAge(0);
                            block.setBlockData(ageable);
                        }
                        player.getInventory().removeItem(new ItemStack(seed, 1));
                    }
                });
            }
        }

        if (on("tree-feller") && type.name().endsWith("_LOG") && player.isSneaking()) {
            fellTree(block, player);
        }
    }

    private void fellTree(Block origin, Player player) {
        List<Block> logs = new ArrayList<>();
        collectLogs(origin, logs, 96);
        for (Block log : logs) {
            if (log.equals(origin)) {
                continue;
            }
            log.breakNaturally(player.getInventory().getItemInMainHand());
        }
    }

    private void collectLogs(Block block, List<Block> out, int limit) {
        if (out.size() >= limit) {
            return;
        }
        for (int x = -1; x <= 1; x++) {
            for (int y = 0; y <= 2; y++) {
                for (int z = -1; z <= 1; z++) {
                    Block next = block.getRelative(x, y, z);
                    if (!next.getType().name().endsWith("_LOG") || out.contains(next)) {
                        continue;
                    }
                    out.add(next);
                    collectLogs(next, out, limit);
                }
            }
        }
    }

    private Material smeltResult(Material ore) {
        return switch (ore) {
            case IRON_ORE, DEEPSLATE_IRON_ORE -> Material.IRON_INGOT;
            case GOLD_ORE, DEEPSLATE_GOLD_ORE, NETHER_GOLD_ORE -> Material.GOLD_INGOT;
            case COPPER_ORE, DEEPSLATE_COPPER_ORE -> Material.COPPER_INGOT;
            case ANCIENT_DEBRIS -> Material.NETHERITE_SCRAP;
            case SAND, RED_SAND -> Material.GLASS;
            case COBBLESTONE, STONE -> Material.STONE;
            case CLAY -> Material.TERRACOTTA;
            case NETHERRACK -> Material.NETHER_BRICK;
            default -> null;
        };
    }

    private boolean isCrop(Material type) {
        return type == Material.WHEAT || type == Material.CARROTS || type == Material.POTATOES
                || type == Material.BEETROOTS || type == Material.NETHER_WART;
    }

    private Material seedOf(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    // ==================================================================
    //  死亡保留经验
    // ==================================================================
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        if (!on("keep-exp")) {
            return;
        }
        int keep = Math.max(0, Math.min(100, plugin.getConfig().getInt("qol.keep-exp-percent", 50)));
        int level = event.getEntity().getLevel();
        // 按百分比保留等级，剩下的一半照常掉落成经验球
        event.setNewLevel(level * keep / 100);
        event.setNewExp(0);
        event.setDroppedExp(Math.max(0, event.getDroppedExp() * (100 - keep) / 100));
    }

    // ==================================================================
    //  新人保护
    // ==================================================================
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.hasPlayedBefore() && on("newbie-protect")) {
            player.setInvulnerable(true);
            player.sendMessage(plugin.msg().head(" &a新人保护 ")
                    + org.bukkit.ChatColor.GREEN + " 前 10 秒不会受到伤害。");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.setInvulnerable(false);
                    player.sendMessage(org.bukkit.ChatColor.GRAY + "[极光Plus] 新人保护已结束。");
                }
            }, 200L);
        }
    }

    // ==================================================================
    //  爆炸 / 火焰 / 末影人
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Creeper && on("creeper-safe")) {
            event.blockList().clear();
        }
        if (entity != null && entity.getType() == org.bukkit.entity.EntityType.GHAST && on("ghast-grief")) {
            event.blockList().clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (!on("fire-spread")) {
            return;
        }
        BlockIgniteEvent.IgniteCause cause = event.getCause();
        if (cause == BlockIgniteEvent.IgniteCause.SPREAD || cause == BlockIgniteEvent.IgniteCause.LAVA) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEnderman(EntityChangeBlockEvent event) {
        if (!on("enderman-grief") && event.getEntity() instanceof Enderman) {
            event.setCancelled(true);
        }
    }

    // ==================================================================
    //  物品不消失 / 天气锁定
    // ==================================================================
    @EventHandler(ignoreCancelled = true)
    public void onDespawn(ItemDespawnEvent event) {
        if (on("item-forever") && event.getEntity().getItemStack().getType() != Material.AIR) {
            event.setCancelled(true);
            event.getEntity().setTicksLived(1);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onWeather(WeatherChangeEvent event) {
        if (on("weather-lock") && event.toWeatherState()) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        elevatorCooldown.remove(event.getPlayer().getUniqueId());
        justDropped.remove(event.getPlayer().getUniqueId());
    }
}