package com.aurora.studio.plus.residence;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 领地存储：全部放在 plugins/AuroraPlus/residence/res.yml，读写直接落盘，重启不丢。
 */
public final class ResStore {

    private final AuroraPlusPlugin plugin;
    private final File file;
    private final Map<String, ResZone> zones = new LinkedHashMap<>();
    private long nextId = 1L;

    public ResStore(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        File folder = new File(plugin.getDataFolder(), "residence");
        if (!folder.exists() && !folder.mkdirs()) {
            plugin.getLogger().warning("领地目录创建失败：" + folder.getAbsolutePath());
        }
        this.file = new File(folder, "res.yml");
        load();
    }

    public synchronized void load() {
        zones.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        nextId = config.getLong("next-id", 1L);
        ConfigurationSection root = config.getConfigurationSection("zones");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            ResZone zone = new ResZone();
            zone.id = section.getLong("id", nextId++);
            zone.name = section.getString("name", key);
            zone.ownerName = section.getString("owner-name", "?");
            try {
                zone.owner = UUID.fromString(section.getString("owner", ""));
            } catch (IllegalArgumentException exception) {
                zone.owner = new UUID(0L, 0L);
            }
            zone.world = section.getString("world", "world");
            zone.minX = section.getInt("min.x");
            zone.minY = section.getInt("min.y");
            zone.minZ = section.getInt("min.z");
            zone.maxX = section.getInt("max.x");
            zone.maxY = section.getInt("max.y");
            zone.maxZ = section.getInt("max.z");
            zone.parent = section.getString("parent");
            zone.forSale = section.getBoolean("for-sale", false);
            zone.price = section.getDouble("price", 0);
            zone.rent = section.getDouble("rent", 0);
            zone.expireAt = section.getLong("expire-at", 0);
            zone.createdAt = section.getLong("created-at", System.currentTimeMillis());
            ConfigurationSection flags = section.getConfigurationSection("flags");
            if (flags != null) {
                for (String flag : flags.getKeys(false)) {
                    zone.flags.put(flag.toLowerCase(Locale.ROOT), flags.getBoolean(flag));
                }
            }
            ConfigurationSection perms = section.getConfigurationSection("perms");
            if (perms != null) {
                for (String who : perms.getKeys(false)) {
                    ConfigurationSection inner = perms.getConfigurationSection(who);
                    if (inner == null) {
                        continue;
                    }
                    Map<String, Boolean> map = new LinkedHashMap<>();
                    for (String perm : inner.getKeys(false)) {
                        map.put(perm.toLowerCase(Locale.ROOT), inner.getBoolean(perm));
                    }
                    zone.perms.put(who, map);
                }
            }
            ConfigurationSection members = section.getConfigurationSection("members");
            if (members != null) {
                for (String uuidText : members.getKeys(false)) {
                    try {
                        zone.members.put(UUID.fromString(uuidText), members.getString(uuidText, "MEMBER"));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
            String tp = section.getString("tp");
            if (tp != null && tp.contains(",")) {
                String[] parts = tp.split(",");
                World world = Bukkit.getWorld(parts[0]);
                if (world != null && parts.length >= 4) {
                    try {
                        zone.teleport = new Location(world, Double.parseDouble(parts[1]),
                                Double.parseDouble(parts[2]), Double.parseDouble(parts[3]));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            zones.put(zone.key(), zone);
            nextId = Math.max(nextId, zone.id + 1);
        }
    }

    public synchronized void save() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("next-id", nextId);
        for (ResZone zone : zones.values()) {
            String path = "zones." + zone.key();
            config.set(path + ".id", zone.id);
            config.set(path + ".name", zone.name);
            config.set(path + ".owner", zone.owner == null ? "" : zone.owner.toString());
            config.set(path + ".owner-name", zone.ownerName);
            config.set(path + ".world", zone.world);
            config.set(path + ".min.x", zone.minX);
            config.set(path + ".min.y", zone.minY);
            config.set(path + ".min.z", zone.minZ);
            config.set(path + ".max.x", zone.maxX);
            config.set(path + ".max.y", zone.maxY);
            config.set(path + ".max.z", zone.maxZ);
            if (zone.parent != null) {
                config.set(path + ".parent", zone.parent);
            }
            config.set(path + ".for-sale", zone.forSale);
            config.set(path + ".price", zone.price);
            config.set(path + ".rent", zone.rent);
            config.set(path + ".expire-at", zone.expireAt);
            config.set(path + ".created-at", zone.createdAt);
            for (Map.Entry<String, Boolean> flag : zone.flags.entrySet()) {
                config.set(path + ".flags." + flag.getKey(), flag.getValue());
            }
            for (Map.Entry<String, Map<String, Boolean>> entry : zone.perms.entrySet()) {
                for (Map.Entry<String, Boolean> perm : entry.getValue().entrySet()) {
                    config.set(path + ".perms." + entry.getKey() + "." + perm.getKey(), perm.getValue());
                }
            }
            for (Map.Entry<UUID, String> member : zone.members.entrySet()) {
                config.set(path + ".members." + member.getKey(), member.getValue());
            }
            if (zone.teleport != null) {
                config.set(path + ".tp", zone.teleport.getWorld().getName() + ","
                        + zone.teleport.getX() + "," + zone.teleport.getY() + "," + zone.teleport.getZ());
            }
        }
        try {
            config.save(file);
        } catch (Exception exception) {
            plugin.getLogger().warning("领地文件保存失败：" + exception.getMessage());
        }
    }

    public synchronized long nextId() {
        return nextId++;
    }

    public synchronized void put(ResZone zone) {
        zones.put(zone.key(), zone);
        save();
    }

    public synchronized void remove(String name) {
        zones.remove(name.toLowerCase(Locale.ROOT));
        save();
    }

    public synchronized ResZone get(String name) {
        return zones.get(name.toLowerCase(Locale.ROOT));
    }

    public synchronized List<ResZone> all() {
        return new ArrayList<>(zones.values());
    }

    public synchronized int size() {
        return zones.size();
    }
}