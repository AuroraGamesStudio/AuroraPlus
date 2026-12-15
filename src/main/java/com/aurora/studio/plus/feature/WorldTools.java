package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.Biome;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 世界与环境工具（20 项）：
 * 天气时间、世界增删查、区块/方块/生态/光照/史莱姆区块/结构查询。
 */
public final class WorldTools implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<String, Boolean> timeLocked = new ConcurrentHashMap<>();
    private final Map<String, Long> lockedTime = new ConcurrentHashMap<>();
    private final Map<String, Boolean> weatherLocked = new ConcurrentHashMap<>();
    private int task = -1;

    public WorldTools(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Map.Entry<String, Boolean> entry : timeLocked.entrySet()) {
                if (!entry.getValue()) {
                    continue;
                }
                World world = Bukkit.getWorld(entry.getKey());
                Long time = lockedTime.get(entry.getKey());
                if (world != null && time != null) {
                    world.setTime(time);
                }
            }
            for (Map.Entry<String, Boolean> entry : weatherLocked.entrySet()) {
                if (!entry.getValue()) {
                    continue;
                }
                World world = Bukkit.getWorld(entry.getKey());
                if (world != null) {
                    world.setStorm(false);
                    world.setThundering(false);
                }
            }
        }, 100L, 100L).getTaskId();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "sun" -> weather(sender, "sun");
            case "rain" -> weather(sender, "rain");
            case "storm" -> weather(sender, "storm");
            case "day" -> time(sender, 1000L);
            case "night" -> time(sender, 13000L);
            case "locktime" -> lockTime(sender, args);
            case "lockweather" -> lockWeather(sender, args);
            case "worldinfo" -> worldInfo(sender, args);
            case "worldcreate" -> worldCreate(sender, args);
            case "worlddel" -> worldDel(sender, args);
            case "worldgoto" -> worldGoto(sender, args);
            case "worldspawnset" -> worldSpawnSet(sender, args);
            case "worlddiff" -> worldDiff(sender, args);
            case "worldseed" -> worldSeed(sender, args);
            case "chunkinfo" -> chunkInfo(sender);
            case "blockinfo" -> blockInfo(sender);
            case "biome" -> biome(sender);
            case "lightlevel" -> lightLevel(sender);
            case "slimechunk" -> slimeChunk(sender);
            case "structures" -> structures(sender);
            default -> { }
        }
        return true;
    }

    private void weather(CommandSender sender, String type) {
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        switch (type) {
            case "sun" -> {
                world.setStorm(false);
                world.setThundering(false);
                Bukkit.broadcastMessage(Text.color("&e" + world.getName() + " &7的天气被设为 &f晴天&7。"));
            }
            case "rain" -> {
                world.setStorm(true);
                world.setThundering(false);
                Bukkit.broadcastMessage(Text.color("&e" + world.getName() + " &7开始 &f下雨&7。"));
            }
            default -> {
                world.setStorm(true);
                world.setThundering(true);
                Bukkit.broadcastMessage(Text.color("&e" + world.getName() + " &7出现 &c雷暴&7。"));
            }
        }
    }

    private void time(CommandSender sender, long time) {
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        world.setTime(time);
        msg.send(sender, "&a已把 &f" + world.getName() + " &a的时间设为 &f" + (time < 12000 ? "白天" : "夜晚") + "&a。");
    }

    private void lockTime(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.world.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        boolean lock = !timeLocked.getOrDefault(world.getName(), false);
        timeLocked.put(world.getName(), lock);
        if (lock) {
            lockedTime.put(world.getName(), world.getTime());
        }
        msg.send(sender, lock ? "&a已锁定 &f" + world.getName() + " &a的时间。" : "&7已解除时间锁定。");
    }

    private void lockWeather(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.world.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        boolean lock = !weatherLocked.getOrDefault(world.getName(), false);
        weatherLocked.put(world.getName(), lock);
        msg.send(sender, lock ? "&a已锁定 &f" + world.getName() + " &a为晴天。" : "&7已解除天气锁定。");
    }

    private World worldOf(CommandSender sender) {
        if (sender instanceof Player player) {
            return player.getWorld();
        }
        if (!Bukkit.getWorlds().isEmpty()) {
            return Bukkit.getWorlds().get(0);
        }
        msg.send(sender, "&c没有可用世界。");
        return null;
    }

    private void worldInfo(CommandSender sender, String[] args) {
        msg.send(sender, "&8&l▬▬▬ &b世界列表 &8&l▬▬▬");
        for (World world : Bukkit.getWorlds()) {
            msg.send(sender, "  &f" + world.getName() + " &7| 玩家 &f" + world.getPlayers().size()
                    + " &7| 实体 &f" + world.getEntities().size()
                    + " &7| 区块 &f" + world.getLoadedChunks().length
                    + " &7| 时间 &f" + (world.getTime() < 12000 ? "白天" : "夜晚")
                    + " &7| " + world.getEnvironment().name().toLowerCase(Locale.ROOT));
        }
    }

    private void worldCreate(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.world.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (args.length < 1) {
            msg.send(sender, "&7用法：&f/worldcreate <名字> [normal|nether|the_end]");
            return;
        }
        String worldName = args[0];
        if (Bukkit.getWorld(worldName) != null) {
            msg.send(sender, "&c这个世界已经存在。");
            return;
        }
        World.Environment environment = World.Environment.NORMAL;
        if (args.length > 1) {
            environment = switch (args[1].toLowerCase(Locale.ROOT)) {
                case "nether" -> World.Environment.NETHER;
                case "end", "the_end" -> World.Environment.THE_END;
                default -> World.Environment.NORMAL;
            };
        }
        WorldCreator creator = new WorldCreator(worldName).environment(environment).generateStructures(true);
        World world = creator.createWorld();
        msg.send(sender, world != null ? "&a世界 &f" + worldName + " &a创建成功。" : "&c创建失败。");
    }

    private void worldDel(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.world.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (args.length < 1) {
            msg.send(sender, "&7用法：&f/worlddel <名字> confirm");
            return;
        }
        World world = Bukkit.getWorld(args[0]);
        if (world == null) {
            msg.send(sender, "&c找不到世界。");
            return;
        }
        if (args.length < 2 || !args[1].equalsIgnoreCase("confirm")) {
            msg.send(sender, "&c再输入一次 &f/worlddel " + args[0] + " confirm &c确认卸载（不会删文件）。");
            return;
        }
        if (world.getPlayers().size() > 0) {
            msg.send(sender, "&c这个世界还有玩家，先让他们离开。");
            return;
        }
        Bukkit.unloadWorld(world, true);
        msg.send(sender, "&a已卸载世界 &f" + args[0] + "&a（存档保留）。");
    }

    private void worldGoto(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        if (args.length < 1) {
            msg.send(sender, "&7用法：&f/worldgoto <世界名>");
            return;
        }
        World world = Bukkit.getWorld(args[0]);
        if (world == null) {
            msg.send(sender, "&c找不到世界 &f" + args[0] + "&c。");
            return;
        }
        player.teleport(world.getSpawnLocation());
        msg.send(player, "&a已传送到世界 &f" + world.getName() + "&a。");
    }

    private void worldSpawnSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        player.getWorld().setSpawnLocation(player.getLocation());
        msg.send(player, "&a已把 &f" + player.getWorld().getName() + " &a的出生点设在这里。");
    }

    private void worldDiff(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.world.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        if (args.length == 0) {
            msg.send(sender, "&7当前难度：&f" + world.getDifficulty().name()
                    + " &7| 用法 &f/worlddiff peaceful|easy|normal|hard");
            return;
        }
        Difficulty difficulty = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "peaceful" -> Difficulty.PEACEFUL;
            case "easy" -> Difficulty.EASY;
            case "hard" -> Difficulty.HARD;
            default -> Difficulty.NORMAL;
        };
        world.setDifficulty(difficulty);
        Bukkit.broadcastMessage(Text.color("&e" + world.getName() + " &7的难度被设为 &f" + difficulty.name()));
    }

    private void worldSeed(CommandSender sender, String[] args) {
        World world = worldOf(sender);
        if (world == null) {
            return;
        }
        msg.send(sender, "&7世界 &f" + world.getName() + " &7的种子：&f" + world.getSeed());
    }

    private void chunkInfo(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Location location = player.getLocation();
        int cx = location.getBlockX() >> 4;
        int cz = location.getBlockZ() >> 4;
        var chunk = location.getWorld().getChunkAt(cx, cz);
        msg.lines(player,
                "&8&l▬▬▬ &b区块信息 &8&l▬▬▬",
                "  &f&l▶ &6坐标: &f" + cx + ", " + cz,
                "  &f&l▶ &6实体: &f" + chunk.getEntities().length,
                "  &f&l▶ &6已加载: &f" + chunk.isLoaded(),
                "  &f&l▶ &6史莱姆区块: &f" + (chunk.isSlimeChunk() ? "是" : "否"),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void blockInfo(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Block block;
        try {
            block = player.getTargetBlockExact(6);
        } catch (Throwable throwable) {
            block = null;
        }
        if (block == null) {
            block = player.getLocation().add(0, -1, 0).getBlock();
        }
        msg.lines(player,
                "&8&l▬▬▬ &b方块信息 &8&l▬▬▬",
                "  &f&l▶ &6类型: &f" + block.getType().name() + " &7(" + block.getType().getKey() + ")",
                "  &f&l▶ &6硬度: &f" + block.getType().getHardness(),
                "  &f&l▶ &6可燃: &f" + block.getType().isFlammable() ,
                "  &f&l▶ &6坐标: &f" + block.getX() + ", " + block.getY() + ", " + block.getZ(),
                "  &f&l▶ &6光照: &f" + block.getLightLevel() + " &7/ 天空 &f" + block.getLightFromSky(),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void biome(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Location location = player.getLocation();
        Biome biome = location.getWorld().getBiome(location);
        msg.send(player, "&7当前生态：&f" + biome.getKey().getKey());
    }

    private void lightLevel(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Block block = player.getLocation().getBlock();
        msg.send(player, "&7脚下光照：&f" + block.getLightLevel()
                + " &7| 方块光 &f" + block.getLightFromBlocks()
                + " &7| 天空光 &f" + block.getLightFromSky()
                + " &8(" + (block.getLightLevel() >= 8 ? "&a不会刷怪" : "&c会刷怪") + "&8)");
    }

    private void slimeChunk(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Location location = player.getLocation();
        int cx = location.getBlockX() >> 4;
        int cz = location.getBlockZ() >> 4;
        boolean slime = location.getWorld().getChunkAt(cx, cz).isSlimeChunk();
        msg.send(player, "&7当前区块 &f" + cx + ", " + cz + " &7是史莱姆区块："
                + (slime ? "&a是" : "&c不是"));
    }

    private void structures(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return;
        }
        Location location = player.getLocation();
        StringBuilder builder = new StringBuilder();
        Object[][] types = {
                {"村庄", org.bukkit.StructureType.VILLAGE},
                {"废弃矿井", org.bukkit.StructureType.MINESHAFT},
                {"要塞", org.bukkit.StructureType.STRONGHOLD},
                {"沉船", org.bukkit.StructureType.SHIPWRECK},
                {"海底遗迹", org.bukkit.StructureType.OCEAN_RUIN},
                {"掠夺者前哨", org.bukkit.StructureType.PILLAGER_OUTPOST},
        };
        for (Object[] entry : types) {
            try {
                var result = location.getWorld().locateNearestStructure(location,
                        (org.bukkit.StructureType) entry[1], 300, false);
                if (result != null) {
                    builder.append("&7  ▶ &f").append(entry[0]).append(" &7→ &f")
                            .append(result.getBlockX()).append(", ")
                            .append(result.getBlockZ()).append('\n');
                }
            } catch (Throwable ignored) {
            }
        }
        if (builder.length() == 0) {
            msg.send(player, "&7附近 300 格内没找到常见结构。");
        } else {
            msg.send(player, "&8&l▬▬▬ &b附近结构 &8&l▬▬▬");
            player.sendMessage(Text.color(builder.toString().trim()));
        }
    }
}
