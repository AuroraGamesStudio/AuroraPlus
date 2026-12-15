package com.aurora.studio.plus.residence;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 一块 Residence 风格的领地：立方体 + 权限 + 旗标 + 子区域 + 租售信息。
 * 子区域的 parent 指向主区域名，主区域 parent 为 null。
 */
public final class ResZone {

    public long id;
    public String name;
    public UUID owner;
    public String ownerName;
    public String world;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;
    /** 子区域的父区域名，主区域为 null。 */
    public String parent;
    /** 旗标：key 用小写短横线（pvp、mob-spawning…），值 true = 允许。 */
    public final Map<String, Boolean> flags = new LinkedHashMap<>();
    /** 权限：第一个 key 是玩家 UUID 或 OWNER/ADMIN/MEMBER/DEFAULT，第二个是权限名。 */
    public final Map<String, Map<String, Boolean>> perms = new LinkedHashMap<>();
    /** 成员：UUID -> OWNER/ADMIN/MEMBER。 */
    public final Map<UUID, String> members = new LinkedHashMap<>();
    public boolean forSale;
    public double price;
    public double rent;
    public long expireAt;
    public long createdAt;
    public Location teleport;

    public long volume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    public boolean contains(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        return contains(location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public boolean contains(String worldName, int x, int y, int z) {
        return worldName.equals(world) && x >= minX && x <= maxX && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    public boolean intersects(ResZone other) {
        if (!world.equals(other.world)) {
            return false;
        }
        return minX <= other.maxX && maxX >= other.minX
                && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public String key() {
        return name.toLowerCase(Locale.ROOT);
    }

    public boolean isSubzone() {
        return parent != null && !parent.isBlank();
    }

    /** 该玩家在这块区域里的身份：OWNER / ADMIN / MEMBER / DEFAULT。 */
    public String groupOf(Player2 player) {
        if (player.uuid().equals(owner)) {
            return "OWNER";
        }
        String level = members.get(player.uuid());
        if (level != null) {
            return level;
        }
        return "DEFAULT";
    }

    /** 便于测试与内部使用的最小玩家抽象。 */
    public record Player2(UUID uuid, String name) {
        public static Player2 of(org.bukkit.entity.Player player) {
            return new Player2(player.getUniqueId(), player.getName());
        }
    }

    public boolean hasPermission(UUID uuid, String permission) {
        String group = groupOf(new Player2(uuid, ""));
        Map<String, Boolean> byPlayer = perms.get(uuid.toString());
        if (byPlayer != null && byPlayer.containsKey(permission)) {
            return Boolean.TRUE.equals(byPlayer.get(permission));
        }
        Map<String, Boolean> byGroup = perms.get(group);
        if (byGroup != null && byGroup.containsKey(permission)) {
            return Boolean.TRUE.equals(byGroup.get(permission));
        }
        // 没设置的权限走组默认
        return defaultPermission(group, permission);
    }

    /** Residence 的组默认值：主人和管理全给，成员给基本操作，外人按旗标决定。 */
    public static boolean defaultPermission(String group, String permission) {
        return switch (group) {
            case "OWNER" -> true;
            case "ADMIN" -> true;
            case "MEMBER" -> switch (permission) {
                case "build", "destroy", "use", "container", "enter", "move", "tp" -> true;
                default -> false;
            };
            default -> switch (permission) {
                case "enter" -> true;
                default -> false;
            };
        };
    }

    public boolean flag(String key) {
        Boolean value = flags.get(key.toLowerCase(Locale.ROOT));
        if (value != null) {
            return value;
        }
        return defaultFlag(key);
    }

    /** 旗标默认值，和 Residence 的习惯保持一致。 */
    public static boolean defaultFlag(String key) {
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "pvp", "damage", "explosion", "fire", "tnt", "mob-spawning", "mob-griefing",
                    "burn", "ignite", "flow", "piston", "trample", "animalkilling", "mobkilling",
                    "use", "build", "destroy", "shear", "leash", "itemdrop", "enderpearl",
                    "vehicle", "bucket", "crop", "snowman", "wither" -> false;
            default -> true;
        };
    }

    /** 这块区域的完整范围描述，给界面和信息用。 */
    public String bounds() {
        return world + " (" + minX + "," + minY + "," + minZ + ") → ("
                + maxX + "," + maxY + "," + maxZ + ")";
    }

    public String center() {
        return world + " " + ((minX + maxX) / 2) + ", " + ((minY + maxY) / 2) + ", " + ((minZ + maxZ) / 2);
    }

    public World bukkitWorld() {
        return Bukkit.getWorld(world);
    }
}