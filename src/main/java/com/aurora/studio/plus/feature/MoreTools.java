package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 一批 CMI 风格的原版增强工具：
 * /top /jumpto /lay /crawl /ride /ext /butcher /stack /spawner /lightning
 * /enchant /head /stats /compass /motd /worldborder /banip /suicide /toolbox
 */
public final class MoreTools implements CommandExecutor, Listener {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    /** 用姿势模拟躺下/爬行的玩家，移动即复位。 */
    private final Set<UUID> posing = ConcurrentHashMap.newKeySet();

    public MoreTools(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "banip" -> {
                return banIp(sender, args);
            }
            case "butcher", "worldborder" -> {
                return adminOnly(sender, name, args);
            }
            default -> {
            }
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用这个命令。");
            return true;
        }
        switch (name) {
            case "top" -> top(player);
            case "jumpto" -> jumpTo(player);
            case "lay" -> pose(player, org.bukkit.entity.Pose.SLEEPING, "&a躺下了，动一下就能起身。");
            case "crawl" -> pose(player, org.bukkit.entity.Pose.SWIMMING, "&a现在在爬行，动一下就恢复。");
            case "ride" -> ride(player, args);
            case "ext", "extinguish" -> extinguish(player);
            case "stack" -> stack(player);
            case "spawner" -> spawner(player, args);
            case "lightning" -> lightning(player, args);
            case "enchant" -> enchant(player, args);
            case "head" -> head(player, args);
            case "stats" -> stats(player, args);
            case "compass" -> compass(player);
            case "motd" -> motd(player);
            case "suicide" -> suicide(player, args);
            case "toolbox" -> openToolbox(player);
            default -> {
            }
        }
        return true;
    }

    // ==================================================================
    //  移动类
    // ==================================================================

    /** 自己算射线，避免不同服务端 getTargetBlockExact 行为差异导致"准心对着也不认"。 */
    private Block rayTrace(Player player, int distance) {
        Location eye = player.getEyeLocation();
        org.bukkit.util.Vector direction = eye.getDirection().normalize();
        for (double step = 0.2D; step <= distance; step += 0.2D) {
            Location point = eye.clone().add(direction.clone().multiply(step));
            Block block = point.getBlock();
            Material type = block.getType();
            if (type.isAir() || block.isPassable() || type == Material.WATER || type == Material.LAVA) {
                continue;
            }
            return block;
        }
        return null;
    }

    /** 玩家周围最近的某类方块，视线没对准时兜底用。 */
    private Block nearestBlock(Player player, Material material, int radius) {
        Location center = player.getLocation();
        Block best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Block block = center.clone().add(x, y, z).getBlock();
                    if (block.getType() != material) {
                        continue;
                    }
                    double distance = block.getLocation().distanceSquared(center);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = block;
                    }
                }
            }
        }
        return best;
    }

    private void top(Player player) {
        Location base = player.getLocation();
        World world = base.getWorld();
        // 先确保脚下区块已加载，否则最高点会读到未生成区块的假值
        world.getChunkAt(base.getBlockX() >> 4, base.getBlockZ() >> 4);
        int y = world.getHighestBlockYAt(base, org.bukkit.HeightMap.MOTION_BLOCKING);
        if (y <= world.getMinHeight()) {
            msg.send(player, "&7这里上方没有可站立的地面。");
            return;
        }
        Location target = base.clone();
        target.setY(y + 1);
        int guard = 0;
        while (target.getY() < world.getMaxHeight() - 1 && !isSafe(target) && guard++ < 32) {
            target.add(0, 1, 0);
        }
        player.teleport(target);
        msg.send(player, "&a已把你送到上方 &fY=" + target.getBlockY() + "&a。");
    }

    private boolean isSafe(Location location) {
        Block feet = location.getBlock();
        Block head = feet.getRelative(0, 1, 0);
        Block below = feet.getRelative(0, -1, 0);
        boolean free = feet.isPassable() && head.isPassable();
        return free && !below.isPassable() && below.getType() != Material.LAVA;
    }

    private void jumpTo(Player player) {
        Block block = rayTrace(player, 120);
        if (block == null) {
            block = player.getTargetBlockExact(120);
        }
        if (block == null) {
            msg.send(player, "&7请把准心对准要跳过去的地方（120 格内）。");
            return;
        }
        Location target = block.getLocation().add(0.5, 1.0, 0.5);
        player.teleport(target);
        msg.send(player, "&a已跳到 &f" + block.getType().name().toLowerCase(Locale.ROOT) + " &a上方。");
    }

    private void pose(Player player, org.bukkit.entity.Pose pose, String tip) {
        if (player.getPose() == pose) {
            player.setPose(org.bukkit.entity.Pose.STANDING);
            posing.remove(player.getUniqueId());
            msg.send(player, "&7姿势已恢复。");
            return;
        }
        player.setPose(pose);
        posing.add(player.getUniqueId());
        msg.send(player, tip);
    }

    private void ride(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.tools.ride") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/ride <玩家>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        if (target.equals(player)) {
            msg.send(player, "&7不能骑自己。");
            return;
        }
        target.addPassenger(player);
        msg.send(player, "&a你现在骑在 &f" + target.getName() + " &a头上，潜行可下来。");
    }

    private void extinguish(Player player) {
        player.setFireTicks(0);
        player.setFreezeTicks(0);
        msg.send(player, "&a身上的火已经灭了。");
    }

    // ==================================================================
    //  管理员工具
    // ==================================================================

    private boolean adminOnly(CommandSender sender, String name, String[] args) {
        if (!sender.hasPermission("auroraplus.tools.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return true;
        }
        switch (name) {
            case "butcher" -> butcher(sender, args);
            case "worldborder" -> worldBorder(sender, args);
            default -> {
            }
        }
        return true;
    }

    private void butcher(CommandSender sender, String[] args) {
        Location center;
        World world;
        if (sender instanceof Player player) {
            center = player.getLocation();
            world = player.getWorld();
        } else {
            msg.send(sender, "&c控制台请用 /butcher 无法确定位置，请在游戏内使用。");
            return;
        }
        int radius = 48;
        if (args.length > 0) {
            try {
                radius = Math.max(1, Math.min(300, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        int removed = 0;
        for (Entity entity : world.getNearbyEntities(center, radius, radius, radius)) {
            if (entity instanceof Player || entity instanceof ArmorStand) {
                continue;
            }
            if (entity instanceof LivingEntity living) {
                if (!living.getType().isAlive()) {
                    continue;
                }
                if (living.isDead()) {
                    continue;
                }
                // 保留已驯服的宠物与村民
                if (living instanceof org.bukkit.entity.Tameable tameable && tameable.isTamed()) {
                    continue;
                }
                if (living.getType() == EntityType.VILLAGER || living.getType() == EntityType.WANDERING_TRADER) {
                    continue;
                }
                living.remove();
                removed++;
            } else if (entity instanceof Item item) {
                item.remove();
                removed++;
            }
        }
        msg.send(sender, "&a已清理 &f" + removed + " &a个实体（半径 " + radius + " 格）。");
    }

    private void stack(Player player) {
        Location center = player.getLocation();
        List<Item> items = new ArrayList<>();
        for (Entity entity : player.getWorld().getNearbyEntities(center, 8, 8, 8)) {
            if (entity instanceof Item item) {
                items.add(item);
            }
        }
        if (items.isEmpty()) {
            msg.send(player, "&7附近没有掉落物。");
            return;
        }
        int merged = 0;
        List<Item> used = new ArrayList<>();
        // 多轮合并，避免一场里有三堆以上时只吃到一堆
        boolean changed = true;
        int rounds = 0;
        while (changed && rounds++ < 16) {
            changed = false;
            for (Item item : items) {
                if (used.contains(item) || item.isDead() || !item.isValid()) {
                    continue;
                }
                ItemStack base = item.getItemStack();
                for (Item other : items) {
                    if (other == item || used.contains(other) || other.isDead() || !other.isValid()) {
                        continue;
                    }
                    if (!other.getItemStack().isSimilar(base)) {
                        continue;
                    }
                    int total = base.getAmount() + other.getItemStack().getAmount();
                    if (total <= base.getMaxStackSize()) {
                        base.setAmount(total);
                        used.add(other);
                        other.remove();
                        merged++;
                        changed = true;
                    }
                }
                item.setItemStack(base);
            }
        }
        if (merged == 0) {
            msg.send(player, "&7附近没有可以合并的同类掉落物。");
        } else {
            msg.send(player, "&a已合并 &f" + merged + " &a堆掉落物。");
        }
    }

    private void spawner(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.tools.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/spawner <生物英文名> &7（比如 zombie、skeleton、blaze）");
            return;
        }
        EntityType type = null;
        try {
            type = EntityType.valueOf(args[0].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
        }
        if (type == null || !type.isSpawnable() || !type.isAlive()) {
            msg.send(player, "&c不认识的生物：&f" + args[0]);
            return;
        }
        Block block = rayTrace(player, 10);
        if (block == null || block.getType() != Material.SPAWNER) {
            block = player.getTargetBlockExact(10);
        }
        if (block == null || block.getType() != Material.SPAWNER) {
            block = nearestBlock(player, Material.SPAWNER, 8);
        }
        if (block == null || block.getType() != Material.SPAWNER) {
            msg.send(player, "&7附近 8 格内没找到刷怪笼，请站到刷怪笼旁边再用。");
            return;
        }
        if (!(block.getState() instanceof CreatureSpawner spawner)) {
            msg.send(player, "&c这个方块不是刷怪笼。");
            return;
        }
        spawner.setSpawnedType(type);
        spawner.update(true);
        msg.send(player, "&a刷怪笼已改成 &f" + type.name().toLowerCase(Locale.ROOT) + "&a。");
    }

    private void lightning(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.tools.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        Location target;
        if (args.length >= 1) {
            Player other = Bukkit.getPlayerExact(args[0]);
            if (other == null) {
                msg.send(player, "&c玩家不在线。");
                return;
            }
            target = other.getLocation();
        } else {
            Block block = rayTrace(player, 60);
            if (block == null) {
                block = player.getTargetBlockExact(60);
            }
            target = block == null ? player.getLocation() : block.getLocation();
        }
        target.getWorld().strikeLightning(target);
        msg.send(player, "&a闪电已落下。");
    }

    private void enchant(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.tools.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/enchant <附魔英文名> [等级] &7（比如 sharpness、protection、efficiency）");
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            msg.send(player, "&7请手上先拿一件物品。");
            return;
        }
        Enchantment enchantment = Enchantment.getByKey(NamespacedKey.minecraft(args[0].toLowerCase(Locale.ROOT)));
        if (enchantment == null) {
            msg.send(player, "&c找不到这个附魔：&f" + args[0]);
            return;
        }
        int level = 1;
        if (args.length >= 2) {
            try {
                level = Math.max(1, Math.min(255, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
            }
        }
        hand.addUnsafeEnchantment(enchantment, level);
        msg.send(player, "&a已给手上的物品加上 &f" + enchantment.getKey().getKey() + " " + level + "&a。");
    }

    private void head(Player player, String[] args) {
        String name = args.length == 0 ? player.getName() : args[0];
        org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayer(name);
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        if (skull.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(target);
            meta.setDisplayName("§b" + name + " §7的头");
            skull.setItemMeta(meta);
        }
        player.getInventory().addItem(skull);
        msg.send(player, "&a已给你 &f" + name + " &a的头颅。");
    }

    private void stats(Player player, String[] args) {
        Player target = player;
        if (args.length >= 1) {
            Player other = Bukkit.getPlayerExact(args[0]);
            if (other == null) {
                msg.send(player, "&c玩家不在线。");
                return;
            }
            target = other;
        }
        long minutes = target.getStatistic(org.bukkit.Statistic.PLAY_ONE_MINUTE);
        long deaths = target.getStatistic(org.bukkit.Statistic.DEATHS);
        long kills = target.getStatistic(org.bukkit.Statistic.PLAYER_KILLS);
        long mobKills = target.getStatistic(org.bukkit.Statistic.MOB_KILLS);
        Location location = target.getLocation();
        msg.lines(player,
                "&8&l▬▬▬ &b" + target.getName() + " 的档案 &8&l▬▬▬",
                "  &f&l▶ &6生命: &f" + Math.round(target.getHealth()) + "/" + Math.round(target.getMaxHealth())
                        + "  &6饥饿: &f" + target.getFoodLevel(),
                "  &f&l▶ &6等级: &f" + target.getLevel() + "  &6经验: &f" + Math.round(target.getExp() * 100) + "%",
                "  &f&l▶ &6位置: &f" + location.getWorld().getName()
                        + " " + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ(),
                "  &f&l▶ &6在线时长: &f" + (minutes / 60) + " 小时 " + (minutes % 60) + " 分",
                "  &f&l▶ &6击杀: &f玩家 " + kills + " &7/ &f怪物 " + mobKills + "  &6死亡: &f" + deaths,
                "  &f&l▶ &6余额: &f" + plugin.economy().format(plugin.economy().balance(target.getUniqueId())),
                "  &f&l▶ &6游戏模式: &f" + target.getGameMode().name(),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void compass(Player player) {
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player) || !online.getWorld().equals(player.getWorld())) {
                continue;
            }
            if (online.hasPotionEffect(PotionEffectType.INVISIBILITY)) {
                continue;
            }
            double distance = online.getLocation().distanceSquared(player.getLocation());
            if (distance < best) {
                best = distance;
                nearest = online;
            }
        }
        if (nearest == null) {
            Location spawn = player.getWorld().getSpawnLocation();
            player.setCompassTarget(spawn);
            msg.send(player, "&7附近没有其他玩家，指南针已指向出生点 &f"
                    + spawn.getBlockX() + ", " + spawn.getBlockZ() + "&7。");
            return;
        }
        player.setCompassTarget(nearest.getLocation());
        msg.send(player, "&a指南针现在指向 &f" + nearest.getName()
                + "&a，距离 &f" + Math.round(Math.sqrt(best)) + " &a格。");
    }

    private void motd(Player player) {
        String motd = Bukkit.getMotd();
        if (motd == null || motd.isBlank()) {
            motd = plugin.getConfig().getString("motd", "&b欢迎来到本服务器！");
        }
        msg.send(player, "&8&l▬▬▬ &b服务器信息 &8&l▬▬▬");
        for (String line : motd.split("\\\\n")) {
            msg.send(player, "  &f" + line);
        }
        msg.send(player, "  &7在线 &f" + Bukkit.getOnlinePlayers().size()
                + "&7/&f" + Bukkit.getMaxPlayers()
                + "  &7版本 &f" + Bukkit.getVersion());
    }

    private void worldBorder(CommandSender sender, String[] args) {
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/worldborder <直径> &7或 &f/worldborder reset");
            return;
        }
        World world = sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().get(0);
        if (args[0].equalsIgnoreCase("reset")) {
            world.getWorldBorder().reset();
            msg.send(sender, "&a世界边界已重置为默认大小。");
            return;
        }
        double size;
        try {
            size = Double.parseDouble(args[0]);
        } catch (NumberFormatException exception) {
            msg.send(sender, "&c请输入数字，比如 /worldborder 2000");
            return;
        }
        if (size < 16 || size > 59_999_968) {
            msg.send(sender, "&c大小要在 16 ~ 59999968 之间。");
            return;
        }
        world.getWorldBorder().setSize(size);
        msg.send(sender, "&a世界边界已设为 &f" + Math.round(size) + " &a格（" + world.getName() + "）。");
    }

    private boolean banIp(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.tools.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return true;
        }
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/banip <IP> [原因]");
            return true;
        }
        String ip = args[0];
        String reason = args.length >= 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))
                : "管理员封禁";
        Bukkit.getBanList(BanList.Type.IP).addBan(ip, reason, null, sender.getName());
        for (Player online : Bukkit.getOnlinePlayers()) {
            String address = online.getAddress() == null || online.getAddress().getAddress() == null
                    ? "" : online.getAddress().getAddress().getHostAddress();
            if (address.equals(ip)) {
                online.kickPlayer("§c你的 IP 已被封禁\n§7原因：" + reason);
            }
        }
        msg.send(sender, "&a已封禁 IP &f" + ip + "&a，原因：&f" + reason);
        return true;
    }

    private void suicide(Player player, String[] args) {
        if (args.length == 0 || !args[0].equalsIgnoreCase("confirm")) {
            msg.send(player, "&c这会把你的角色杀死。真的要执行请输入 &f/suicide confirm");
            return;
        }
        msg.send(player, "&7已执行。");
        player.setHealth(0.0D);
    }

    // ==================================================================
    //  工具箱界面
    // ==================================================================

    private static final String[][] TOOLBOX = {
            {"10", "LADDER", "&a&l/上到顶", "top"},
            {"11", "ENDER_PEARL", "&d&l/跳过去", "jumpto"},
            {"12", "RED_BED", "&c&l/躺下", "lay"},
            {"13", "SCAFFOLDING", "&e&l/爬行", "crawl"},
            {"14", "SADDLE", "&6&l/骑玩家", "ride"},
            {"15", "FLINT_AND_STEEL", "&7&l/灭火", "ext"},
            {"16", "COMPASS", "&b&l/找最近玩家", "compass"},
            {"19", "PLAYER_HEAD", "&b&l/玩家档案", "stats"},
            {"20", "NAME_TAG", "&b&l/看服务器信息", "motd"},
            {"21", "SKELETON_SKULL", "&7&l/拿头颅", "head"},
            {"28", "SPAWNER", "&8&l/改刷怪笼", "spawner"},
            {"29", "LIGHTNING_ROD", "&e&l/召唤闪电", "lightning"},
            {"30", "ENCHANTED_BOOK", "&d&l/给物品附魔", "enchant"},
            {"31", "IRON_SWORD", "&c&l/清理附近生物", "butcher"},
            {"32", "HOPPER", "&7&l/合并掉落物", "stack"},
            {"33", "BARRIER", "&4&l/世界边界", "worldborder"}
    };

    public void openToolbox(Player player) {
        MenuHolder holder = new MenuHolder("toolbox", "MAIN");
        Inventory inventory = Ui.chest(holder, 54, "&8极光Plus &7- &b实用工具箱");
        Ui.frame(inventory);
        for (String[] entry : TOOLBOX) {
            int slot = Integer.parseInt(entry[0]);
            Material material = Material.matchMaterial(entry[1]);
            inventory.setItem(slot, Ui.button(material == null ? Material.STONE : material, entry[2],
                    "&7指令：/" + entry[3], "&7点击直接执行"));
        }
        inventory.setItem(4, Ui.icon(Material.CRAFTING_TABLE, "&b&l实用工具箱", List.of(
                Ui.SEP,
                "  &f&l▶ &6原版没有、但很常用的操作",
                "  &f&l▶ &7点一下就执行，需要参数的会提示写法",
                Ui.SEP)));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onToolboxClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!holder.owner().equals("toolbox")) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            player.closeInventory();
            plugin.menuGui().openHub(player);
            return;
        }
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        for (String[] entry : TOOLBOX) {
            if (Integer.parseInt(entry[0]) != slot) {
                continue;
            }
            String command = entry[3];
            player.closeInventory();
            switch (command) {
                case "top" -> top(player);
                case "jumpto" -> jumpTo(player);
                case "lay" -> pose(player, org.bukkit.entity.Pose.SLEEPING, "&a躺下了，动一下就能起身。");
                case "crawl" -> pose(player, org.bukkit.entity.Pose.SWIMMING, "&a现在在爬行，动一下就恢复。");
                case "ext" -> extinguish(player);
                case "compass" -> compass(player);
                case "stats" -> stats(player, new String[0]);
                case "motd" -> motd(player);
                case "head" -> head(player, new String[0]);
                case "stack" -> stack(player);
                case "ride" -> msg.send(player, "&7在聊天里输入 &f/ride <玩家名>");
                case "spawner" -> msg.send(player, "&7准心对着刷怪笼，输入 &f/spawner <生物>");
                case "lightning" -> msg.send(player, "&7输入 &f/lightning [玩家]");
                case "enchant" -> msg.send(player, "&7手上拿好物品，输入 &f/enchant <附魔> [等级]");
                case "butcher" -> msg.send(player, "&7输入 &f/butcher [半径] &7清理附近生物");
                case "worldborder" -> msg.send(player, "&7输入 &f/worldborder <直径>");
                default -> {
                }
            }
            return;
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!posing.contains(player.getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            player.setPose(org.bukkit.entity.Pose.STANDING);
            posing.remove(player.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        posing.remove(event.getPlayer().getUniqueId());
    }
}