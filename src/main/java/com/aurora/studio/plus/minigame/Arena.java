package com.aurora.studio.plus.minigame;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** 一张小游戏地图（一个世界 + 出生点 + 终点）。 */
public final class Arena {

    private final String id;
    private final GameType type;
    private final String name;
    private final String worldName;
    private final List<String> spawns;
    private final String finish;
    private final int floorY;
    private final int maxPlayers;
    private final File folder;
    private final String platform;
    private final java.util.List<String> beds;
    private final String water;
    private final int teams;

    public Arena(String id, GameType type, String name, String worldName, List<String> spawns,
                 String finish, int floorY, int maxPlayers, File folder, String platform,
                 java.util.List<String> beds, String water, int teams) {
        this.id = id;
        this.type = type;
        this.name = name;
        this.worldName = worldName;
        this.spawns = spawns;
        this.finish = finish;
        this.floorY = floorY;
        this.maxPlayers = maxPlayers;
        this.folder = folder;
        this.platform = platform == null ? "" : platform;
        this.beds = beds == null ? new java.util.ArrayList<>() : beds;
        this.water = water == null ? "" : water;
        this.teams = teams;
    }

    /** 床的位置，格式：x,y,z,队伍序号。 */
    public java.util.List<String> beds() {
        return beds;
    }

    /** 水立方落水点，格式：x,y,z。 */
    public String water() {
        return water;
    }

    public int teams() {
        return teams;
    }

    /** 平台区域，格式：x1,z1,x2,z2,y,MATERIAL（开局时重建，防止地图有洞）。 */
    public String platform() {
        return platform;
    }

    public String id() {
        return id;
    }

    public GameType type() {
        return type;
    }

    public String name() {
        return name;
    }

    public String worldName() {
        return worldName;
    }

    public List<String> spawns() {
        return spawns;
    }

    public int floorY() {
        return floorY;
    }

    public int maxPlayers() {
        return maxPlayers;
    }

    public World world() {
        return Bukkit.getWorld(worldName);
    }

    public Location spawn(int index) {
        if (spawns.isEmpty()) {
            return new Location(world(), 0.5, floorY + 2, 0.5);
        }
        String raw = spawns.get(Math.floorMod(index, spawns.size()));
        return parse(raw);
    }

    public Location finish() {
        return finish == null || finish.isBlank() ? null : parse(finish);
    }

    private Location parse(String raw) {
        try {
            String[] parts = raw.split(",");
            return new Location(world(), Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                    Double.parseDouble(parts[2]));
        } catch (Throwable throwable) {
            return new Location(world(), 0.5, floorY + 2, 0.5);
        }
    }

    public File folder() {
        return folder;
    }

    /** 从世界目录里的 arena.yml 读取地图信息。 */
    public static Arena load(File worldFolder) {
        File file = new File(worldFolder, "arena.yml");
        if (!file.isFile()) {
            return null;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        String id = yaml.getString("id", worldFolder.getName());
        GameType type = GameType.parse(yaml.getString("type", ""));
        if (type == null) {
            return null;
        }
        List<String> spawns = new ArrayList<>(yaml.getStringList("spawns"));
        java.util.List<String> beds = yaml.getStringList("beds");
        return new Arena(id, type, yaml.getString("name", id), worldFolder.getName(), spawns,
                yaml.getString("finish", ""), yaml.getInt("floor-y", 100),
                yaml.getInt("max-players", type.maxPlayers()), worldFolder,
                yaml.getString("platform", ""), beds,
                yaml.getString("water", ""), yaml.getInt("teams", 0));
    }
}