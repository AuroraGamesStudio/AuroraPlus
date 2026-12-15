package com.aurora.studio.plus.model;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** 一块领地（立方体区域 + 旗帜）。 */
public final class Claim {

    public long id;
    public String name;
    public String nameKey;
    public UUID owner;
    public String ownerName;
    public String world;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;
    /** 旗帜序列化：pvp=0;explosion=0;fire=0;use=1;container=0 */
    public String flags = defaults();
    public long createdAt;

    public static String defaults() {
        return "pvp=0;explosion=0;fire=0;use=1;container=0;enter=1";
    }

    public long volume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        if (!location.getWorld().getName().equals(world)) {
            return false;
        }
        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public boolean contains(String worldName, int x, int y, int z) {
        return worldName.equals(world) && x >= minX && x <= maxX && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public boolean intersects(Claim other) {
        if (!world.equals(other.world)) {
            return false;
        }
        return minX <= other.maxX && maxX >= other.minX
                && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public World bukkitWorld() {
        return Bukkit.getWorld(world);
    }

    public Location center() {
        World w = bukkitWorld();
        if (w == null) {
            return null;
        }
        return new Location(w, (minX + maxX) / 2.0, minY + 1, (minZ + maxZ) / 2.0);
    }

    public Map<String, Boolean> flagMap() {
        Map<String, Boolean> map = new LinkedHashMap<>();
        for (String part : flags.split(";")) {
            String[] kv = part.split("=");
            if (kv.length == 2) {
                map.put(kv[0].toLowerCase(Locale.ROOT), kv[1].equalsIgnoreCase("1")
                        || kv[1].equalsIgnoreCase("true"));
            }
        }
        return map;
    }

    public boolean flag(String key) {
        Boolean value = flagMap().get(key.toLowerCase(Locale.ROOT));
        return value != null && value;
    }

    public void flag(String key, boolean value) {
        Map<String, Boolean> map = flagMap();
        map.put(key.toLowerCase(Locale.ROOT), value);
        StringBuilder builder = new StringBuilder();
        for (Map.Entry<String, Boolean> entry : map.entrySet()) {
            if (builder.length() > 0) {
                builder.append(';');
            }
            builder.append(entry.getKey()).append('=').append(entry.getValue() ? 1 : 0);
        }
        this.flags = builder.toString();
    }

    public String sizeText() {
        return (maxX - minX + 1) + "x" + (maxY - minY + 1) + "x" + (maxZ - minZ + 1)
                + "（" + volume() + " 方块）";
    }
}
