package com.aurora.studio.plus.residence;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Residence 风格领地系统的核心：选区、增删、权限判定、旗标判定、租售、限额。
 */
public final class ResService {

    /** 8 个基础权限，和 Residence 的 build/destroy/use/container/enter/move/tp/anchor 对应。 */
    public static final List<String> PERMISSIONS = List.of(
            "build", "destroy", "use", "container", "enter", "move", "tp", "anchor");

    /** 40 个旗标，名字沿用 Residence 的习惯写法。 */
    public static final Map<String, String> FLAGS = new LinkedHashMap<>();

    static {
        FLAGS.put("pvp", "允许玩家互殴");
        FLAGS.put("damage", "允许受到伤害");
        FLAGS.put("mob-spawning", "允许自然刷怪");
        FLAGS.put("mob-griefing", "允许怪物破坏方块");
        FLAGS.put("explosion", "允许爆炸破坏");
        FLAGS.put("tnt", "允许点燃 TNT");
        FLAGS.put("fire", "允许火焰蔓延");
        FLAGS.put("ignite", "允许点火");
        FLAGS.put("burn", "允许火焰伤害");
        FLAGS.put("flow", "允许水/岩浆流动");
        FLAGS.put("piston", "允许活塞推动");
        FLAGS.put("trample", "允许踩坏农田");
        FLAGS.put("use", "允许外人对按钮/门交互");
        FLAGS.put("build", "允许外人放置方块");
        FLAGS.put("destroy", "允许外人破坏方块");
        FLAGS.put("animalkilling", "允许杀动物");
        FLAGS.put("mobkilling", "允许杀怪物");
        FLAGS.put("shear", "允许剪羊毛");
        FLAGS.put("leash", "允许拴绳动物");
        FLAGS.put("itemdrop", "允许丢物品");
        FLAGS.put("pickup", "允许捡物品");
        FLAGS.put("exp", "允许获得经验");
        FLAGS.put("enderpearl", "允许使用末影珍珠");
        FLAGS.put("vehicle", "允许使用矿车/船");
        FLAGS.put("bucket", "允许使用桶");
        FLAGS.put("crop", "允许破坏作物");
        FLAGS.put("snowman", "允许雪人留下雪");
        FLAGS.put("wither", "允许凋零破坏");
        FLAGS.put("healing", "允许生命恢复");
        FLAGS.put("feed", "允许饥饿值变化");
        FLAGS.put("teleport", "允许随机传送进来");
        FLAGS.put("hidden", "在列表里隐藏");
        FLAGS.put("keep-inventory", "死亡不掉落");
        FLAGS.put("keep-exp", "死亡不掉经验");
        FLAGS.put("no-fly", "禁止飞行");
        FLAGS.put("no-elytra", "禁止鞘翅");
        FLAGS.put("no-command", "禁止使用命令");
        FLAGS.put("no-chat", "禁止聊天");
        FLAGS.put("no-item-damage", "物品不掉耐久");
        FLAGS.put("spawn-animals", "允许动物生成");
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final ResStore store;
    private final Map<UUID, Location[]> selections = new HashMap<>();

    public ResService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        this.store = new ResStore(plugin);
    }

    public ResStore store() {
        return store;
    }

    // ==================================================================
    //  选区
    // ==================================================================
    public void giveWand(Player player) {
        ItemStack item = new ItemStack(Material.WOODEN_HOE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(com.aurora.studio.plus.util.Text.color("&a&l领地选择木锄"));
            meta.setLore(List.of(
                    com.aurora.studio.plus.util.Text.color("&7左键点一个角，右键点另一个角"),
                    com.aurora.studio.plus.util.Text.color("&7然后 &f/res create <名字> &7创建")));
            item.setItemMeta(meta);
        }
        player.getInventory().addItem(item);
        msg.send(player, "&a已给你领地选择木锄，左键一个角、右键另一个角。");
    }

    public void setPoint(Player player, Location location, int index) {
        Location[] points = selections.computeIfAbsent(player.getUniqueId(), key -> new Location[2]);
        points[index] = location.clone();
        msg.send(player, "&a已选择第 &f" + (index + 1) + " &a个角：&f"
                + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ());
        if (points[0] != null && points[1] != null) {
            long volume = volume(points[0], points[1]);
            msg.send(player, "&7选区大小：&f" + volume + " &7格（&f/res create <名字>&7）");
        }
    }

    public Location[] selection(Player player) {
        return selections.get(player.getUniqueId());
    }

    private long volume(Location first, Location second) {
        return (long) (Math.abs(first.getBlockX() - second.getBlockX()) + 1)
                * (Math.abs(first.getBlockY() - second.getBlockY()) + 1)
                * (Math.abs(first.getBlockZ() - second.getBlockZ()) + 1);
    }

    // ==================================================================
    //  创建 / 删除
    // ==================================================================
    public long limit(Player player) {
        long limit = plugin.getConfig().getLong("residence.limit.default", 40000L);
        if (player.hasPermission("auroraplus.residence.huge")) {
            return Math.max(limit, plugin.getConfig().getLong("residence.limit.huge", 400000L));
        }
        if (player.hasPermission("auroraplus.residence.large")) {
            return Math.max(limit, plugin.getConfig().getLong("residence.limit.large", 120000L));
        }
        return limit;
    }

    public int countLimit(Player player) {
        int base = plugin.getConfig().getInt("residence.count.default", 3);
        if (player.hasPermission("auroraplus.residence.vip")) {
            return base + plugin.getConfig().getInt("residence.count.vip", 7);
        }
        return base;
    }

    public int ownedCount(UUID uuid) {
        int count = 0;
        for (ResZone zone : store.all()) {
            if (uuid.equals(zone.owner) && !zone.isSubzone()) {
                count++;
            }
        }
        return count;
    }

    public long usedArea(UUID uuid) {
        long total = 0L;
        for (ResZone zone : store.all()) {
            if (uuid.equals(zone.owner) && !zone.isSubzone()) {
                total += zone.volume();
            }
        }
        return total;
    }

    public ResZone create(Player player, String name) {
        return create(player, name, null);
    }

    /** parent 不为空时创建子区域。 */
    public ResZone create(Player player, String name, String parent) {
        String key = name.toLowerCase(Locale.ROOT);
        if (!key.matches("[a-z0-9_\\-]{2,20}")) {
            msg.send(player, "&c名字只能用 2-20 位字母、数字、下划线或短横线。");
            return null;
        }
        if (store.get(key) != null) {
            msg.send(player, "&c已经有叫 &f" + name + " &c的领地了。");
            return null;
        }
        Location[] points = selections.get(player.getUniqueId());
        if (points == null || points[0] == null || points[1] == null) {
            msg.send(player, "&c请先用 &f/res select &c或者木锄选两个角。");
            return null;
        }
        Location first = points[0];
        Location second = points[1];
        if (first.getWorld() == null || !first.getWorld().equals(second.getWorld())) {
            msg.send(player, "&c两个角必须在同一个世界。");
            return null;
        }
        ResZone zone = new ResZone();
        zone.id = store.nextId();
        zone.name = name;
        zone.owner = player.getUniqueId();
        zone.ownerName = player.getName();
        zone.world = first.getWorld().getName();
        zone.minX = Math.min(first.getBlockX(), second.getBlockX());
        zone.maxX = Math.max(first.getBlockX(), second.getBlockX());
        zone.minY = Math.min(first.getBlockY(), second.getBlockY());
        zone.maxY = Math.max(first.getBlockY(), second.getBlockY());
        zone.minZ = Math.min(first.getBlockZ(), second.getBlockZ());
        zone.maxZ = Math.max(first.getBlockZ(), second.getBlockZ());
        zone.parent = parent;
        zone.createdAt = System.currentTimeMillis();
        zone.members.put(player.getUniqueId(), "OWNER");

        if (parent == null) {
            long limit = limit(player);
            long used = usedArea(player.getUniqueId());
            if (used + zone.volume() > limit) {
                msg.send(player, "&c超过圈地上限：已用 &f" + used + " &c格，这块要 &f"
                        + zone.volume() + " &c格，上限 &f" + limit + " &c格。");
                return null;
            }
            if (ownedCount(player.getUniqueId()) >= countLimit(player)) {
                msg.send(player, "&c领地数量已达上限（&f" + countLimit(player) + " &c块）。");
                return null;
            }
            for (ResZone other : store.all()) {
                if (other.isSubzone()) {
                    continue;
                }
                if (other.intersects(zone)) {
                    msg.send(player, "&c和已有领地 &f" + other.name + " &c重叠了。");
                    return null;
                }
            }
        } else {
            ResZone parentZone = store.get(parent);
            if (parentZone == null) {
                msg.send(player, "&c找不到父领地 &f" + parent + "&c。");
                return null;
            }
            if (!parentZone.contains(first) || !parentZone.contains(second)) {
                msg.send(player, "&c子区域必须完全在父领地 &f" + parent + " &c里面。");
                return null;
            }
            zone.members.clear();
        }

        store.put(zone);
        selections.remove(player.getUniqueId());
        msg.send(player, "&a领地 &f" + name + " &a创建成功，大小 &f" + zone.volume() + " &a格。"
                + (parent == null ? "" : " &7（子区域，父领地 " + parent + "）"));
        return zone;
    }

    public boolean remove(Player player, String name) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + name + "&c。");
            return false;
        }
        if (!zone.owner.equals(player.getUniqueId()) && !player.hasPermission("auroraplus.residence.admin")) {
            msg.send(player, "&c这不是你的领地。");
            return false;
        }
        // 子区域一起删
        for (ResZone child : store.all()) {
            if (zone.name.equalsIgnoreCase(child.parent)) {
                store.remove(child.name);
            }
        }
        store.remove(zone.name);
        msg.send(player, "&a领地 &f" + name + " &a已删除。");
        return true;
    }

    // ==================================================================
    //  查询
    // ==================================================================
    /** 返回覆盖该位置的最具体的领地（子区域优先）。 */
    public ResZone at(Location location) {
        ResZone best = null;
        for (ResZone zone : store.all()) {
            if (!zone.contains(location)) {
                continue;
            }
            if (best == null) {
                best = zone;
            } else if (zone.isSubzone() && !best.isSubzone()) {
                best = zone;
            } else if (zone.isSubzone() == best.isSubzone() && zone.volume() < best.volume()) {
                best = zone;
            }
        }
        return best;
    }

    public List<ResZone> ownedBy(UUID uuid) {
        List<ResZone> list = new ArrayList<>();
        for (ResZone zone : store.all()) {
            if (uuid.equals(zone.owner)) {
                list.add(zone);
            }
        }
        list.sort(Comparator.comparing(zone -> zone.name));
        return list;
    }

    public List<ResZone> childrenOf(String parent) {
        List<ResZone> list = new ArrayList<>();
        for (ResZone zone : store.all()) {
            if (parent.equalsIgnoreCase(zone.parent)) {
                list.add(zone);
            }
        }
        return list;
    }

    public boolean isMember(ResZone zone, UUID uuid) {
        return zone.members.containsKey(uuid);
    }

    // ==================================================================
    //  权限判定
    // ==================================================================
    public boolean can(Player player, ResZone zone, String permission) {
        if (zone == null) {
            return true;
        }
        if (player.hasPermission("auroraplus.residence.admin") || player.isOp()) {
            return true;
        }
        if (zone.owner.equals(player.getUniqueId())) {
            return true;
        }
        if (!zone.hasPermission(player.getUniqueId(), permission)) {
            return false;
        }
        // 子区域还要看父区域是否允许
        if (zone.isSubzone()) {
            ResZone parent = store.get(zone.parent);
            if (parent != null && !parent.owner.equals(player.getUniqueId())
                    && !parent.hasPermission(player.getUniqueId(), permission)) {
                return false;
            }
        }
        return true;
    }

    public boolean canBuild(Player player, Location location) {
        ResZone zone = at(location);
        if (zone == null) {
            return true;
        }
        String permission = "build";
        return can(player, zone, permission) || can(player, zone, "destroy");
    }

    // ==================================================================
    //  旗标判定
    // ==================================================================
    public boolean flag(Location location, String key) {
        ResZone zone = at(location);
        if (zone == null) {
            return true;
        }
        if (zone.flag(key)) {
            return true;
        }
        if (zone.isSubzone()) {
            ResZone parent = store.get(zone.parent);
            return parent == null || parent.flag(key);
        }
        return false;
    }

    public boolean flag(ResZone zone, String key) {
        return zone == null || zone.flag(key);
    }

    // ==================================================================
    //  权限设置
    // ==================================================================
    public void setPermission(Player actor, String name, String who, String permission, Boolean value) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(actor, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!zone.owner.equals(actor.getUniqueId()) && !actor.hasPermission("auroraplus.residence.admin")) {
            msg.send(actor, "&c这不是你的领地。");
            return;
        }
        String key = who.equalsIgnoreCase("owner") ? "OWNER"
                : who.equalsIgnoreCase("admin") ? "ADMIN"
                        : who.equalsIgnoreCase("member") ? "MEMBER"
                                : who.equalsIgnoreCase("default") || who.equalsIgnoreCase("all") ? "DEFAULT"
                                        : resolveUuid(who);
        if (key == null) {
            msg.send(actor, "&c找不到玩家 &f" + who + "&c，组名只有 owner/admin/member/default。");
            return;
        }
        Map<String, Boolean> map = zone.perms.computeIfAbsent(key, k -> new LinkedHashMap<>());
        if (value == null) {
            map.remove(permission.toLowerCase(Locale.ROOT));
            msg.send(actor, "&7已把 &f" + who + " &7的 &f" + permission + " &7恢复默认。");
        } else {
            map.put(permission.toLowerCase(Locale.ROOT), value);
            msg.send(actor, "&a已把 &f" + who + " &a的 &f" + permission + " &a设为 &f" + value + "&a。");
        }
        store.save();
    }

    private String resolveUuid(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online.getUniqueId().toString();
        }
        org.bukkit.OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        return offline.getUniqueId() != null && offline.hasPlayedBefore()
                ? offline.getUniqueId().toString() : null;
    }

    public void setFlag(Player actor, String name, String flag, Boolean value) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(actor, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!zone.owner.equals(actor.getUniqueId()) && !actor.hasPermission("auroraplus.residence.admin")) {
            msg.send(actor, "&c这不是你的领地。");
            return;
        }
        String key = flag.toLowerCase(Locale.ROOT);
        if (!FLAGS.containsKey(key)) {
            msg.send(actor, "&c没有这个旗标：&f" + flag + "&c，用 &f/res flags &c看全部。");
            return;
        }
        if (value == null) {
            zone.flags.remove(key);
            msg.send(actor, "&7旗标 &f" + key + " &7已恢复默认。");
        } else {
            zone.flags.put(key, value);
            msg.send(actor, "&a旗标 &f" + key + " &a设为 &f" + value + "&a。");
        }
        store.save();
    }

    // ==================================================================
    //  成员管理
    // ==================================================================
    public void addMember(Player actor, String name, String who, String level) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(actor, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!zone.owner.equals(actor.getUniqueId()) && !actor.hasPermission("auroraplus.residence.admin")) {
            msg.send(actor, "&c这不是你的领地。");
            return;
        }
        String uuidText = resolveUuid(who);
        if (uuidText == null) {
            msg.send(actor, "&c找不到玩家 &f" + who + "&c。");
            return;
        }
        UUID uuid = UUID.fromString(uuidText);
        String normalized = switch (level.toLowerCase(Locale.ROOT)) {
            case "admin", "管理" -> "ADMIN";
            case "member", "成员" -> "MEMBER";
            default -> "MEMBER";
        };
        zone.members.put(uuid, normalized);
        store.save();
        msg.send(actor, "&a已把 &f" + who + " &a加入领地 &f" + name + "&a（" + normalized + "）。");
    }

    public void removeMember(Player actor, String name, String who) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(actor, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!zone.owner.equals(actor.getUniqueId()) && !actor.hasPermission("auroraplus.residence.admin")) {
            msg.send(actor, "&c这不是你的领地。");
            return;
        }
        String uuidText = resolveUuid(who);
        if (uuidText == null) {
            msg.send(actor, "&c找不到玩家 &f" + who + "&c。");
            return;
        }
        UUID uuid = UUID.fromString(uuidText);
        if (uuid.equals(zone.owner)) {
            msg.send(actor, "&c不能移除领地主人。");
            return;
        }
        zone.members.remove(uuid);
        zone.perms.remove(uuidText);
        store.save();
        msg.send(actor, "&a已把 &f" + who + " &a移出领地 &f" + name + "&a。");
    }

    // ==================================================================
    //  租售
    // ==================================================================
    public void setSale(Player actor, String name, double price) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(actor, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!zone.owner.equals(actor.getUniqueId()) && !actor.hasPermission("auroraplus.residence.admin")) {
            msg.send(actor, "&c这不是你的领地。");
            return;
        }
        if (price <= 0) {
            zone.forSale = false;
            zone.price = 0;
            msg.send(actor, "&7已取消出售 &f" + name + "&7。");
        } else {
            zone.forSale = true;
            zone.price = price;
            msg.send(actor, "&a已把 &f" + name + " &a挂到市场，价格 &f" + plugin.economy().format(price) + "&a。");
        }
        store.save();
    }

    public boolean buy(Player buyer, String name) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(buyer, "&c找不到领地 &f" + name + "&c。");
            return false;
        }
        if (!zone.forSale) {
            msg.send(buyer, "&c这块地没有在出售。");
            return false;
        }
        if (zone.owner.equals(buyer.getUniqueId())) {
            msg.send(buyer, "&c这是你自己的地。");
            return false;
        }
        if (!plugin.economy().has(buyer.getUniqueId(), zone.price)) {
            msg.send(buyer, "&c余额不够，需要 &f" + plugin.economy().format(zone.price) + "&c。");
            return false;
        }
        plugin.economy().withdraw(buyer.getUniqueId(), zone.price);
        plugin.economy().deposit(zone.owner, zone.price);
        UUID oldOwner = zone.owner;
        zone.owner = buyer.getUniqueId();
        zone.ownerName = buyer.getName();
        zone.members.clear();
        zone.members.put(buyer.getUniqueId(), "OWNER");
        zone.perms.clear();
        zone.forSale = false;
        zone.price = 0;
        store.save();
        msg.send(buyer, "&a你买下了 &f" + name + "&a。");
        Player seller = Bukkit.getPlayer(oldOwner);
        if (seller != null) {
            msg.send(seller, "&a你的领地 &f" + name + " &a已卖出，收入 &f"
                    + plugin.economy().format(zone.price) + "&a。");
        }
        return true;
    }

    // ==================================================================
    //  传送点
    // ==================================================================
    public void setTeleport(Player player, String name) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!can(player, zone, "anchor")) {
            msg.send(player, "&c你没有权限设置这块地的传送点。");
            return;
        }
        zone.teleport = player.getLocation().clone();
        store.save();
        msg.send(player, "&a已把 &f" + name + " &a的传送点设在这里。");
    }

    public void teleport(Player player, String name) {
        ResZone zone = store.get(name);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        if (!can(player, zone, "tp") && !can(player, zone, "enter")) {
            msg.send(player, "&c你不能进入这块领地。");
            return;
        }
        Location target = zone.teleport;
        if (target == null) {
            org.bukkit.World world = zone.bukkitWorld();
            if (world == null) {
                msg.send(player, "&c这块地的世界没加载。");
                return;
            }
            target = new Location(world, (zone.minX + zone.maxX) / 2.0 + 0.5,
                    zone.maxY + 1, (zone.minZ + zone.maxZ) / 2.0 + 0.5);
            int highest = world.getHighestBlockYAt(target);
            if (highest > target.getBlockY()) {
                target.setY(highest + 1);
            }
        }
        player.teleport(target);
        msg.send(player, "&a已传送到 &f" + name + "&a。");
    }
}