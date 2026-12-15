package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** 程序化生成小游戏地图：每种玩法一套结构，variant 决定大小/配色/难度。 */
public final class ArenaBuilder {

    private static final int BASE_Y = 100;

    private ArenaBuilder() {
    }

    public static Arena build(AuroraPlusPlugin plugin, GameType type, String id, String variant) {
        String worldName = "mg_" + id;
        World world = Bukkit.getWorld(worldName);
        if (world != null) {
            Bukkit.unloadWorld(world, false);
        }
        world = new WorldCreator(worldName)
                .type(WorldType.FLAT)
                .generateStructures(false)
                .environment(World.Environment.NORMAL)
                .createWorld();
        if (world == null) {
            return null;
        }
        setup(world);
        Random random = new Random(id.hashCode());
        List<Location> spawns = new ArrayList<>();
        List<String> beds = new ArrayList<>();
        String water = "";
        int teams = 0;
        Location finish;
        int floorY = BASE_Y;
        String v = variant == null ? "" : variant.toLowerCase();

        switch (type) {
            case SPLEEF -> {
                int r = v.contains("giant") ? 14 : v.contains("small") ? 6 : 9;
                int layers = v.contains("triple") ? 3 : 1;
                Material floor = v.contains("ice") ? Material.ICE : Material.SNOW_BLOCK;
                for (int layer = 0; layer < layers; layer++) {
                    platform(world, -r, -r, r, r, BASE_Y - layer * 2, floor);
                }
                walls(world, -r - 1, -r - 1, r + 1, r + 1, BASE_Y, 4, Material.GLASS);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8;
                    spawns.add(new Location(world, Math.cos(angle) * (r - 1) + 0.5, BASE_Y + 1,
                            Math.sin(angle) * (r - 1) + 0.5));
                }
            }
            case TNTRUN -> {
                int r = v.contains("mega") ? 15 : 10;
                platform(world, -r, -r, r, r, BASE_Y, Material.SAND);
                walls(world, -r - 1, -r - 1, r + 1, r + 1, BASE_Y, 4, Material.GLASS);
                ringSpawns(spawns, world, r - 1, BASE_Y + 1, 8);
            }
            case SUMO -> {
                int r = v.contains("tiny") ? 5 : v.contains("big") ? 12 : 8;
                circle(world, r, BASE_Y, v.contains("nether") ? Material.NETHER_BRICKS : Material.SMOOTH_QUARTZ);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, -r + 1.5));
                spawns.add(new Location(world, 0.5, BASE_Y + 1, r - 1.5));
                spawns.add(new Location(world, -r + 1.5, BASE_Y + 1, 0.5));
                spawns.add(new Location(world, r - 1.5, BASE_Y + 1, 0.5));
            }
            case PARKOUR -> {
                int jumps = v.contains("insane") ? 30 : v.contains("hard") ? 24 : v.contains("easy") ? 8 : 16;
                Material block = v.contains("nether") ? Material.NETHER_BRICKS : Material.QUARTZ_BLOCK;
                Material gate = v.contains("nether") ? Material.CRIMSON_HYPHAE : Material.LIME_CONCRETE;
                // 起点平台
                platform(world, -3, -14, 3, -8, BASE_Y, block);
                platform(world, -3, -14, 3, -14, BASE_Y + 3, gate);
                int z = -10;
                for (int i = 0; i < jumps; i++) {
                    int y = BASE_Y + ((i / 3) % 3) * 1;
                    int xoff = (i % 4 < 2) ? -2 : 2;
                    if (i % 6 < 3) {
                        xoff = -xoff;
                    }
                    platform(world, xoff - 1, z, xoff + 1, z + 2, y, block);
                    // 拱门关卡：每 5 段来一道
                    if (i % 5 == 4) {
                        for (int dx = -1; dx <= 1; dx++) {
                            pillar(world, xoff + dx * 2, z + 1, y + 1, 3, gate);
                        }
                        for (int dx = -2; dx <= 2; dx++) {
                            world.getBlockAt(xoff + dx, y + 4, z + 1).setType(gate);
                        }
                    }
                    z += 3 + (v.contains("easy") ? 2 : 3);
                }
                platform(world, -2, z, 2, z + 3, BASE_Y + 3, Material.GOLD_BLOCK);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, -11.5));
                finish = new Location(world, 0.5, BASE_Y + 4, z + 1.5);
                Arena arena = write(plugin, type, id, world, spawns, finish, BASE_Y,
                        new ArrayList<>(), "", 0);
                return arena;
            }
            case LMS -> {
                int r = v.contains("lava") ? 12 : 15;
                platform(world, -r, -r, r, r, BASE_Y, Material.STONE_BRICKS);
                for (int i = 0; i < 10; i++) {
                    int x = random.nextInt(r * 2 - 2) - r + 1;
                    int z = random.nextInt(r * 2 - 2) - r + 1;
                    pillar(world, x, z, BASE_Y + 1, 3, Material.COBBLESTONE);
                }
                walls(world, -r - 1, -r - 1, r + 1, r + 1, BASE_Y, 3, Material.STONE_BRICK_WALL);
                ringSpawns(spawns, world, r - 2, BASE_Y + 1, 10);
            }
            case KOTH -> {
                int r = 12;
                platform(world, -r, -r, r, r, BASE_Y, Material.SMOOTH_STONE);
                platform(world, -3, -3, 3, 3, BASE_Y + 1, Material.GOLD_BLOCK);
                pillar(world, 0, 0, BASE_Y + 2, 2, Material.BEACON);
                ringSpawns(spawns, world, r - 2, BASE_Y + 1, 8);
            }
            case OITC -> {
                int r = 12;
                platform(world, -r, -r, r, r, BASE_Y, Material.OAK_PLANKS);
                walls(world, -r - 1, -r - 1, r + 1, r + 1, BASE_Y, 5, Material.OAK_FENCE);
                ringSpawns(spawns, world, r - 2, BASE_Y + 1, 8);
            }
            case TNT_TAG, HOT_POTATO -> {
                int r = 10;
                platform(world, -r, -r, r, r, BASE_Y, Material.RED_CONCRETE);
                walls(world, -r - 1, -r - 1, r + 1, r + 1, BASE_Y, 3, Material.BARRIER);
                ringSpawns(spawns, world, r - 2, BASE_Y + 1, 8);
            }
            case MUSICAL_CHAIRS -> {
                int r = 10;
                platform(world, -r, -r, r, r, BASE_Y, Material.SPRUCE_PLANKS);
                int chairs = v.contains("big") ? 12 : 8;
                for (int i = 0; i < chairs; i++) {
                    double angle = Math.PI * 2 * i / chairs;
                    int x = (int) Math.round(Math.cos(angle) * (r - 3));
                    int z = (int) Math.round(Math.sin(angle) * (r - 3));
                    world.getBlockAt(x, BASE_Y + 1, z).setType(Material.OAK_STAIRS);
                }
                ringSpawns(spawns, world, r - 1, BASE_Y + 1, 8);
            }
            case RED_LIGHT -> {
                int length = v.contains("long") ? 90 : 60;
                platform(world, -3, -5, 3, length, BASE_Y, Material.YELLOW_CONCRETE);
                walls(world, -4, -5, 4, length, BASE_Y, 4, Material.GLASS);
                platform(world, -2, length - 2, 2, length, BASE_Y + 0, Material.GOLD_BLOCK);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, -3.5));
                finish = new Location(world, 0.5, BASE_Y + 2, length - 1.5);
                return write(plugin, type, id, world, spawns, finish, BASE_Y,
                        new ArrayList<>(), "", 0);
            }
            case SNOWBALL -> {
                int r = 8;
                platform(world, -r, -24 - r, r, -24 + r, BASE_Y, Material.SNOW_BLOCK);
                platform(world, -r, 24 - r, r, 24 + r, BASE_Y, Material.SNOW_BLOCK);
                for (int i = -r; i <= r; i += 2) {
                    world.getBlockAt(i, BASE_Y + 1, -24 + r).setType(Material.SNOW_BLOCK);
                    world.getBlockAt(i, BASE_Y + 1, 24 - r).setType(Material.SNOW_BLOCK);
                }
                for (int i = 0; i < 8; i++) {
                    spawns.add(new Location(world, (i % 4) * 4 - 6 + 0.5, BASE_Y + 1, -24 + (i < 4 ? -2 : 2) + 0.5));
                }
            }
            case HIDE_SEEK -> {
                int r = 14;
                platform(world, -r, -r, r, r, BASE_Y, Material.GRASS_BLOCK);
                for (int i = -r + 2; i <= r - 2; i += 4) {
                    for (int j = -r + 2; j <= r - 2; j += 4) {
                        pillar(world, i, j, BASE_Y + 1, 4, Material.OAK_LOG);
                        wallLine(world, i, j, i + 3, j, BASE_Y + 1, 2, Material.OAK_LEAVES);
                    }
                }
                ringSpawns(spawns, world, r - 2, BASE_Y + 1, 8);
            }
            case DUEL -> {
                int r = 7;
                Material floor = v.contains("nether") ? Material.NETHER_BRICKS
                        : v.contains("sky") ? Material.QUARTZ_BLOCK : Material.STONE_BRICKS;
                platform(world, -r, -r, r, r, BASE_Y, floor);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, -r + 1.5));
                spawns.add(new Location(world, 0.5, BASE_Y + 1, r - 1.5));
            }
            case DEATH_RUN -> {
                int levels = 8;
                for (int i = 0; i < levels; i++) {
                    int y = BASE_Y + i * 5;
                    int offset = i % 2 == 0 ? 0 : 6;
                    platform(world, -3 + offset, -3, 3 + offset, 3, y, Material.DEEPSLATE_BRICKS);
                }
                platform(world, -2, -2, 2, 2, BASE_Y + levels * 5, Material.GOLD_BLOCK);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, 0.5));
            }
            case PILLARS -> {
                int count = v.contains("quick") ? 6 : 10;
                for (int i = 0; i < count; i++) {
                    double angle = Math.PI * 2 * i / count;
                    int x = (int) Math.round(Math.cos(angle) * 9);
                    int z = (int) Math.round(Math.sin(angle) * 9);
                    pillar(world, x, z, BASE_Y, 12, Material.SANDSTONE);
                    spawns.add(new Location(world, x + 0.5, BASE_Y + 13, z + 0.5));
                }
            }
            case LUCKY_PILLARS -> {
                int count = v.contains("chaos") ? 12 : 8;
                for (int i = 0; i < count; i++) {
                    double angle = Math.PI * 2 * i / count;
                    int x = (int) Math.round(Math.cos(angle) * 10);
                    int z = (int) Math.round(Math.sin(angle) * 10);
                    pillar(world, x, z, BASE_Y, 14, Material.SPONGE);
                    pillar(world, x, z, BASE_Y - 1, 1, Material.STONE);
                    world.getBlockAt(x, BASE_Y + 14, z).setType(Material.GOLD_BLOCK);
                    spawns.add(new Location(world, x + 0.5, BASE_Y + 15, z + 0.5));
                }
            }
            case BEDWARS -> {
                teams = v.contains("quad") ? 4 : 2;
                Material[] colors = {Material.RED_CONCRETE, Material.BLUE_CONCRETE,
                        Material.GREEN_CONCRETE, Material.YELLOW_CONCRETE};
                Material[] bedColors = {Material.RED_BED, Material.BLUE_BED,
                        Material.GREEN_BED, Material.YELLOW_BED};
                double radius = 26;
                for (int team = 0; team < teams; team++) {
                    double angle = Math.PI * 2 * team / teams + Math.PI / 4;
                    int cx = (int) Math.round(Math.cos(angle) * radius);
                    int cz = (int) Math.round(Math.sin(angle) * radius);
                    platform(world, cx - 6, cz - 6, cx + 6, cz + 6, BASE_Y, colors[team]);
                    platform(world, cx - 6, cz - 6, cx + 6, cz + 6, BASE_Y - 1, Material.STONE);
                    // 四周围一圈半高墙（留朝向中心的一面）
                    for (int dx = -6; dx <= 6; dx++) {
                        for (int dz = -6; dz <= 6; dz++) {
                            if (Math.abs(dx) != 6 && Math.abs(dz) != 6) {
                                continue;
                            }
                            world.getBlockAt(cx + dx, BASE_Y + 1, cz + dz)
                                    .setType(Material.LIGHT_GRAY_STAINED_GLASS);
                        }
                    }
                    // 床
                    org.bukkit.block.Block foot = world.getBlockAt(cx, BASE_Y + 1, cz);
                    org.bukkit.block.Block head = world.getBlockAt(cx, BASE_Y + 1, cz - 1);
                    org.bukkit.block.data.type.Bed footData =
                            (org.bukkit.block.data.type.Bed) org.bukkit.Bukkit.createBlockData(bedColors[team]);
                    footData.setFacing(org.bukkit.block.BlockFace.NORTH);
                    footData.setPart(org.bukkit.block.data.type.Bed.Part.FOOT);
                    foot.setBlockData(footData, false);
                    org.bukkit.block.data.type.Bed headData =
                            (org.bukkit.block.data.type.Bed) org.bukkit.Bukkit.createBlockData(bedColors[team]);
                    headData.setFacing(org.bukkit.block.BlockFace.NORTH);
                    headData.setPart(org.bukkit.block.data.type.Bed.Part.HEAD);
                    head.setBlockData(headData, false);
                    beds.add(head.getX() + "," + head.getY() + "," + head.getZ() + "," + team);
                    // 出生点
                    spawns.add(new Location(world, cx + 3.5, BASE_Y + 1, cz + 3.5));
                    spawns.add(new Location(world, cx - 3.5, BASE_Y + 1, cz + 3.5));
                    // 队旗灯柱
                    for (int dx = -6; dx <= 6; dx += 12) {
                        for (int dz = -6; dz <= 6; dz += 12) {
                            pillar(world, cx + dx, cz + dz, BASE_Y + 1, 3, colors[team]);
                            world.getBlockAt(cx + dx, BASE_Y + 4, cz + dz).setType(Material.SEA_LANTERN);
                        }
                    }
                }
                // 中央资源岛
                platform(world, -4, -4, 4, 4, BASE_Y, Material.SMOOTH_STONE);
                for (int dx = -4; dx <= 4; dx += 8) {
                    for (int dz = -4; dz <= 4; dz += 8) {
                        world.getBlockAt(dx, BASE_Y, dz).setType(Material.GOLD_BLOCK);
                    }
                }
                pillar(world, 0, 0, BASE_Y + 1, 2, Material.SEA_LANTERN);
                spawns.add(new Location(world, 0.5, BASE_Y + 1, 0.5));
            }
            case WATER_CUBE -> {
                // 底部水池平台
                platform(world, -7, -7, 7, 7, BASE_Y, Material.SMOOTH_STONE);
                for (int x = -1; x <= 1; x++) {
                    for (int z = -1; z <= 1; z++) {
                        for (int y = BASE_Y + 1; y <= BASE_Y + 2; y++) {
                            world.getBlockAt(x, y, z).setType(Material.WATER);
                        }
                    }
                }
                // 高台
                int top = BASE_Y + 45;
                platform(world, -4, -4, 4, 4, top, Material.QUARTZ_BLOCK);
                for (int x = -4; x <= 4; x++) {
                    for (int z = -4; z <= 4; z++) {
                        if (Math.abs(x) <= 1 && Math.abs(z) <= 1) {
                            world.getBlockAt(x, top, z).setType(Material.AIR);
                        }
                    }
                }
                for (int h = 1; h <= 2; h++) {
                    for (int x = -4; x <= 4; x++) {
                        for (int z = -4; z <= 4; z++) {
                            if (Math.abs(x) == 4 || Math.abs(z) == 4) {
                                world.getBlockAt(x, top + h, z).setType(Material.GLASS);
                            }
                        }
                    }
                }
                water = "0," + BASE_Y + ",0";
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * 2 * i / 8;
                    spawns.add(new Location(world, Math.cos(angle) * 3 + 0.5, top + 1,
                            Math.sin(angle) * 3 + 0.5));
                }
            }
        }
        beautify(world, type, v, spawns, BASE_Y);
        finish = new Location(world, 0.5, BASE_Y + 2, 0.5);
        return write(plugin, type, id, world, spawns, finish, floorY, beds, water, teams);
    }


    // ------------------------------------------------------------------
    //  美化装饰：边缘厚度、发光灯柱、出生台、云朵、主题花纹
    // ------------------------------------------------------------------
    private static Material accent(GameType type, String v) {
        return switch (type) {
            case SPLEEF -> v.contains("ice") ? Material.LIGHT_BLUE_CONCRETE : Material.CYAN_CONCRETE;
            case TNTRUN -> Material.ORANGE_CONCRETE;
            case SUMO -> v.contains("nether") ? Material.CRIMSON_HYPHAE : Material.RED_CONCRETE;
            case PARKOUR -> Material.LIME_CONCRETE;
            case LMS -> Material.PURPLE_CONCRETE;
            case KOTH -> Material.GOLD_BLOCK;
            case OITC -> Material.GREEN_CONCRETE;
            case TNT_TAG, HOT_POTATO -> Material.BLACK_CONCRETE;
            case MUSICAL_CHAIRS -> Material.BROWN_CONCRETE;
            case RED_LIGHT -> Material.RED_CONCRETE;
            case SNOWBALL -> Material.BLUE_CONCRETE;
            case HIDE_SEEK -> Material.GREEN_CONCRETE;
            case DUEL -> v.contains("nether") ? Material.CRIMSON_NYLIUM : Material.QUARTZ_BLOCK;
            case DEATH_RUN -> Material.NETHERITE_BLOCK;
            case PILLARS -> Material.SANDSTONE;
            case BEDWARS -> Material.RED_CONCRETE;
            case LUCKY_PILLARS -> Material.YELLOW_CONCRETE;
            case WATER_CUBE -> Material.LIGHT_BLUE_CONCRETE;
            case GOST -> Material.COBBLESTONE;
        };
    }

    private static int extent(GameType type, String v) {
        return switch (type) {
            case SPLEEF -> v.contains("giant") ? 14 : v.contains("small") ? 6 : 9;
            case TNTRUN -> v.contains("mega") ? 15 : 10;
            case SUMO -> v.contains("tiny") ? 5 : v.contains("big") ? 12 : 8;
            case LMS -> v.contains("lava") ? 12 : 15;
            case KOTH, OITC -> 12;
            case TNT_TAG, HOT_POTATO, MUSICAL_CHAIRS -> 10;
            case HIDE_SEEK -> 14;
            case DUEL -> 7;
            case BEDWARS -> 9;
            case GOST -> 12;
            default -> 0;
        };
    }

    private static void beautify(World world, GameType type, String v, List<Location> spawns, int y) {
        Material accent = accent(type, v);
        int r = extent(type, v);
        // 平台下方的“浮岛厚度”，从空中看像一块悬空岛
        if (r > 0) {
            for (int depth = 1; depth <= 3; depth++) {
                int shrink = depth;
                for (int x = -r + shrink; x <= r - shrink; x++) {
                    for (int z = -r + shrink; z <= r - shrink; z++) {
                        if (Math.abs(x) == r - shrink || Math.abs(z) == r - shrink) {
                            world.getBlockAt(x, y - depth, z).setType(
                                    depth == 3 ? Material.DEEPSLATE : Material.STONE);
                        }
                    }
                }
            }
            // 边缘一圈主题色压边
            for (int x = -r; x <= r; x++) {
                world.getBlockAt(x, y, -r).setType(accent);
                world.getBlockAt(x, y, r).setType(accent);
            }
            for (int z = -r; z <= r; z++) {
                world.getBlockAt(-r, y, z).setType(accent);
                world.getBlockAt(r, y, z).setType(accent);
            }
            // 四角灯柱
            for (int sx : new int[]{-r, r}) {
                for (int sz : new int[]{-r, r}) {
                    world.getBlockAt(sx, y + 1, sz).setType(accent);
                    world.getBlockAt(sx, y + 2, sz).setType(Material.SEA_LANTERN);
                    world.getBlockAt(sx, y + 3, sz).setType(accent);
                }
            }
            // 出生台：脚下主题色台面 + 头顶悬浮灯
            for (Location spawn : spawns) {
                int sx = spawn.getBlockX();
                int sz = spawn.getBlockZ();
                world.getBlockAt(sx, y, sz).setType(accent);
                world.getBlockAt(sx, y + 4, sz).setType(Material.SEA_LANTERN);
            }
        }
        // 空中云朵装饰
        java.util.Random cloud = new java.util.Random(("cloud" + type.name() + v).hashCode());
        for (int i = 0; i < 10; i++) {
            int cx = cloud.nextInt(80) - 40;
            int cz = cloud.nextInt(80) - 40;
            int cy = y + 16 + cloud.nextInt(10);
            int size = 2 + cloud.nextInt(3);
            for (int dx = -size; dx <= size; dx++) {
                for (int dz = -size; dz <= size; dz++) {
                    if (dx * dx + dz * dz <= size * size) {
                        world.getBlockAt(cx + dx, cy, cz + dz).setType(Material.WHITE_CONCRETE);
                    }
                }
            }
        }
        // 岩浆海（坠落类地图下方），掉下去有视觉反馈
        if (type == GameType.PILLARS || type == GameType.TNTRUN || type == GameType.DEATH_RUN
                || type == GameType.SPLEEF) {
            for (int x = -30; x <= 30; x++) {
                for (int z = -30; z <= 30; z++) {
                    world.getBlockAt(x, y - 8, z).setType(Material.LAVA);
                }
            }
        }
        // 主题围栏：用染色玻璃替换原有玻璃墙并加灯带
        if (r > 0) {
            for (int h = 1; h <= 3; h++) {
                for (int x = -r - 1; x <= r + 1; x++) {
                    for (int[] pos : new int[][]{{x, -r - 1}, {x, r + 1}}) {
                        Block block = world.getBlockAt(pos[0], y + h, pos[1]);
                        if (block.getType() == Material.GLASS || block.getType() == Material.AIR) {
                            block.setType(h % 2 == 0 ? Material.LIGHT_GRAY_STAINED_GLASS : Material.GLASS_PANE);
                        }
                    }
                }
                for (int z = -r - 1; z <= r + 1; z++) {
                    for (int[] pos : new int[][]{{-r - 1, z}, {r + 1, z}}) {
                        Block block = world.getBlockAt(pos[0], y + h, pos[1]);
                        if (block.getType() == Material.GLASS || block.getType() == Material.AIR) {
                            block.setType(h % 2 == 0 ? Material.LIGHT_GRAY_STAINED_GLASS : Material.GLASS_PANE);
                        }
                    }
                }
            }
        }
    }

    private static boolean arenaFileExists(String worldName) {
        return new File(new File(Bukkit.getWorldContainer(), worldName), "arena.yml").isFile();
    }

    private static Arena write(AuroraPlusPlugin plugin, GameType type, String id, World world,
                               List<Location> spawns, Location finish, int floorY,
                               List<String> beds, String water, int teams) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", id);
        yaml.set("type", type.name());
        yaml.set("name", type.display() + " · " + id);
        yaml.set("max-players", type.maxPlayers());
        String platform = "";
        switch (type) {
            case SPLEEF -> platform = "-14,-14,14,14," + floorY + ",SNOW_BLOCK";
            case TNTRUN -> platform = "-15,-15,15,15," + floorY + ",SAND";
            case SUMO -> platform = "-12,-12,12,12," + floorY + ",SMOOTH_QUARTZ";
            case LMS -> platform = "-15,-15,15,15," + floorY + ",STONE_BRICKS";
            case KOTH -> platform = "-12,-12,12,12," + floorY + ",SMOOTH_STONE";
            case OITC -> platform = "-12,-12,12,12," + floorY + ",OAK_PLANKS";
            case TNT_TAG, HOT_POTATO -> platform = "-10,-10,10,10," + floorY + ",RED_CONCRETE";
            case MUSICAL_CHAIRS -> platform = "-10,-10,10,10," + floorY + ",SPRUCE_PLANKS";
            case HIDE_SEEK -> platform = "-14,-14,14,14," + floorY + ",GRASS_BLOCK";
            case DUEL -> platform = "-7,-7,7,7," + floorY + ",STONE_BRICKS";
            case SNOWBALL -> platform = "";
            default -> platform = "";
        }
        yaml.set("platform", platform);
        yaml.set("floor-y", floorY);
        yaml.set("beds", beds == null ? new ArrayList<String>() : beds);
        yaml.set("water", water == null ? "" : water);
        yaml.set("teams", teams);
        List<String> raw = new ArrayList<>();
        for (Location location : spawns) {
            raw.add(String.format("%.2f,%.2f,%.2f", location.getX(), location.getY(), location.getZ()));
        }
        yaml.set("spawns", raw);
        if (finish != null) {
            yaml.set("finish", String.format("%.2f,%.2f,%.2f", finish.getX(), finish.getY(), finish.getZ()));
        }
        File folder = world.getWorldFolder();
        try {
            yaml.save(new File(folder, "arena.yml"));
        } catch (IOException exception) {
            plugin.getLogger().warning("写 arena.yml 失败：" + exception.getMessage());
        }
        world.save();
        world.setSpawnLocation(0, BASE_Y + 2, 0);
        return new Arena(id, type, yaml.getString("name", id), world.getName(), raw,
                yaml.getString("finish", ""), floorY, type.maxPlayers(), folder, platform,
                beds, water, teams);
    }

    private static void setup(World world) {
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.KEEP_INVENTORY, true);
        world.setGameRule(GameRule.DO_FIRE_TICK, false);
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
        world.setGameRule(GameRule.FALL_DAMAGE, true);
        world.setTime(6000);
        world.setStorm(false);
        world.setDifficulty(org.bukkit.Difficulty.EASY);
        world.getWorldBorder().setCenter(0, 0);
        world.getWorldBorder().setSize(220);
    }

    private static void platform(World world, int x1, int z1, int x2, int z2, int y, Material material) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                world.getBlockAt(x, y, z).setType(material);
            }
        }
    }

    private static void circle(World world, int radius, int y, Material material) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z <= radius * radius) {
                    world.getBlockAt(x, y, z).setType(material);
                }
            }
        }
    }

    private static void walls(World world, int x1, int z1, int x2, int z2, int y, int height, Material material) {
        for (int h = 1; h <= height; h++) {
            for (int x = x1; x <= x2; x++) {
                world.getBlockAt(x, y + h, z1).setType(material);
                world.getBlockAt(x, y + h, z2).setType(material);
            }
            for (int z = z1; z <= z2; z++) {
                world.getBlockAt(x1, y + h, z).setType(material);
                world.getBlockAt(x2, y + h, z).setType(material);
            }
        }
    }

    private static void pillar(World world, int x, int z, int y, int height, Material material) {
        for (int i = 0; i < height; i++) {
            world.getBlockAt(x, y + i, z).setType(material);
        }
    }

    private static void wallLine(World world, int x1, int z1, int x2, int z2, int y, int height, Material material) {
        for (int h = 0; h < height; h++) {
            int dx = Integer.compare(x2, x1);
            int dz = Integer.compare(z2, z1);
            int x = x1;
            int z = z1;
            while (true) {
                world.getBlockAt(x, y + h, z).setType(material);
                if (x == x2 && z == z2) {
                    break;
                }
                x += dx;
                z += dz;
            }
        }
    }

    private static void ringSpawns(List<Location> spawns, World world, int radius, int y, int count) {
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            spawns.add(new Location(world, Math.cos(angle) * radius + 0.5, y, Math.sin(angle) * radius + 0.5));
        }
    }

    /** 把地图文件夹打包成 zip（用于上传到官网地图库）。 */
    public static boolean zipFolder(File source, File target) {
        try (java.util.zip.ZipOutputStream out = new java.util.zip.ZipOutputStream(
                new java.io.FileOutputStream(target))) {
            File[] files = source.listFiles();
            if (files == null) {
                return false;
            }
            for (File file : files) {
                addToZip(out, file, file.getName());
            }
            return true;
        } catch (IOException exception) {
            return false;
        }
    }

    private static void addToZip(java.util.zip.ZipOutputStream out, File file, String name) throws IOException {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) {
                return;
            }
            out.putNextEntry(new java.util.zip.ZipEntry(name + "/"));
            out.closeEntry();
            for (File child : children) {
                addToZip(out, child, name + "/" + child.getName());
            }
            return;
        }
        out.putNextEntry(new java.util.zip.ZipEntry(name));
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        }
        out.closeEntry();
    }
}