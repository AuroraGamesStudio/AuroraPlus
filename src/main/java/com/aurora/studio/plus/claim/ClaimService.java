package com.aurora.studio.plus.claim;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SocialStore;
import com.aurora.studio.plus.model.Claim;
import com.aurora.studio.plus.model.ClaimMember;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 类似 Residence 的圈地系统。
 *
 * 用金铲子左键选第一个角、右键选第二个角，然后 /claim create <名字> 建领地。
 * 领地按立方体计算体积，默认上限 3 万方块（可用权限扩容），互不重叠。
 */
public final class ClaimService {

    public static final String WAND_NAME = "&b&l圈地木棍";
    private static final Map<String, String> FLAG_NAMES = new LinkedHashMap<>();

    static {
        FLAG_NAMES.put("pvp", "玩家互殴");
        FLAG_NAMES.put("explosion", "爆炸破坏");
        FLAG_NAMES.put("fire", "火焰蔓延");
        FLAG_NAMES.put("use", "外人使用按钮/门");
        FLAG_NAMES.put("container", "外人打开箱子");
        FLAG_NAMES.put("enter", "允许外人进入");
    }

    public record Selection(String world, Location first, Location second) {
        public boolean complete() {
            return first != null && second != null;
        }
    }

    private final AuroraPlusPlugin plugin;
    private final SocialStore store;
    private final Msg msg;
    private final Map<UUID, Selection> selections = new HashMap<>();
    private final Map<String, List<Claim>> cache = new HashMap<>();
    private final Map<Long, Map<UUID, String>> memberCache = new HashMap<>();

    public ClaimService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.store = plugin.social();
        this.msg = plugin.msg();
        reload();
    }

    public void reload() {
        cache.clear();
        memberCache.clear();
        for (Claim claim : store.claims()) {
            cache.computeIfAbsent(claim.world, key -> new ArrayList<>()).add(claim);
            Map<UUID, String> members = new HashMap<>();
            for (ClaimMember member : store.claimMembers(claim.id)) {
                members.put(member.uuid, member.level);
            }
            memberCache.put(claim.id, members);
        }
    }

    public static Map<String, String> flagNames() {
        return FLAG_NAMES;
    }

    public long limit(Player player) {
        long limit = plugin.getConfig().getLong("claims.limit.default", 30000L);
        if (player.hasPermission("auroraplus.claim.huge")) {
            limit = Math.max(limit, plugin.getConfig().getLong("claims.limit.huge", 300000L));
        } else if (player.hasPermission("auroraplus.claim.large")) {
            limit = Math.max(limit, plugin.getConfig().getLong("claims.limit.large", 100000L));
        }
        return limit;
    }

    public long used(Player player) {
        long total = 0;
        for (Claim claim : store.claimsOf(player.getUniqueId())) {
            total += claim.volume();
        }
        return total;
    }

    public List<Claim> claimsOf(Player player) {
        return store.claimsOf(player.getUniqueId());
    }

    /** 玩家被信任的领地（不是自己拥有的）。 */
    public List<Claim> trustedClaims(Player player) {
        List<Claim> result = new ArrayList<>();
        for (ClaimMember membership : store.claimMemberships(player.getUniqueId())) {
            Claim claim = byId(membership.claimId);
            if (claim != null && claim.owner != null && !claim.owner.equals(player.getUniqueId())) {
                result.add(claim);
            }
        }
        return result;
    }

    public Claim byId(long id) {
        for (List<Claim> list : cache.values()) {
            for (Claim claim : list) {
                if (claim.id == id) {
                    return claim;
                }
            }
        }
        return null;
    }

    public Claim byName(String name) {
        if (name == null) {
            return null;
        }
        String key = name.toLowerCase(Locale.ROOT);
        for (List<Claim> list : cache.values()) {
            for (Claim claim : list) {
                if (claim.nameKey != null && claim.nameKey.toLowerCase(Locale.ROOT).equals(key)) {
                    return claim;
                }
            }
        }
        return byKey(key);
    }

    private Claim byKey(String key) {
        for (Claim claim : store.claims()) {
            if (claim.nameKey != null && claim.nameKey.equalsIgnoreCase(key)) {
                return claim;
            }
        }
        return null;
    }

    public Claim claimAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        List<Claim> list = cache.get(location.getWorld().getName());
        if (list == null) {
            return null;
        }
        for (Claim claim : list) {
            if (claim.contains(location)) {
                return claim;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // 选区
    // ------------------------------------------------------------------

    public Selection selection(Player player) {
        return selections.get(player.getUniqueId());
    }

    public void clearSelection(Player player) {
        selections.remove(player.getUniqueId());
    }

    public void giveWand(Player player) {
        ItemStack wand = new ItemStack(Material.GOLDEN_SHOVEL);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(org.bukkit.ChatColor.translateAlternateColorCodes('&', WAND_NAME));
            meta.setLore(List.of(
                    org.bukkit.ChatColor.GRAY + "左键方块：选择第一个角",
                    org.bukkit.ChatColor.GRAY + "右键方块：选择第二个角"));
            wand.setItemMeta(meta);
        }
        player.getInventory().addItem(wand);
        msg.send(player, "&a已给你一把圈地木棍：&f左键选角1，右键选角2，然后 &f/claim create <名字>");
    }

    public boolean isWand(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_SHOVEL) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.hasDisplayName()
                && org.bukkit.ChatColor.stripColor(meta.getDisplayName()).equals("圈地木棍");
    }

    public void select(Player player, Block block, boolean first) {
        String world = block.getWorld().getName();
        Selection current = selections.get(player.getUniqueId());
        Location point = block.getLocation();
        if (current == null || !current.world().equals(world)) {
            current = new Selection(world, null, null);
        }
        Selection updated = first
                ? new Selection(world, point, current.second())
                : new Selection(world, current.first(), point);
        selections.put(player.getUniqueId(), updated);
        String corner = first ? "角1" : "角2";
        msg.send(player, "&a已选" + corner + "：&f" + point.getBlockX() + ", "
                + point.getBlockY() + ", " + point.getBlockZ()
                + (updated.complete() ? " &7（两点已选好，输入 &f/claim create <名字>）" : ""));
    }

    // ------------------------------------------------------------------
    // 创建 / 删除
    // ------------------------------------------------------------------

    public boolean create(Player player, String name) {
        Selection selection = selections.get(player.getUniqueId());
        if (selection == null || !selection.complete()) {
            msg.send(player, "&c还没选好两个角。拿 &f/claim wand &c的金铲子左键、右键各点一个方块。");
            return false;
        }
        if (!name.matches("[A-Za-z0-9_\\u4e00-\\u9fa5]{2,16}")) {
            msg.send(player, "&c领地名为 2~16 位中文、字母、数字或下划线。");
            return false;
        }
        World world = Bukkit.getWorld(selection.world());
        if (world == null) {
            msg.send(player, "&c选区所在世界未加载。");
            return false;
        }
        Location first = selection.first();
        Location second = selection.second();
        int minX = Math.min(first.getBlockX(), second.getBlockX());
        int maxX = Math.max(first.getBlockX(), second.getBlockX());
        int minZ = Math.min(first.getBlockZ(), second.getBlockZ());
        int maxZ = Math.max(first.getBlockZ(), second.getBlockZ());
        int minY;
        int maxY;
        if (first.getBlockY() == second.getBlockY()) {
            int down = plugin.getConfig().getInt("claims.auto-expand-down", 10);
            int up = plugin.getConfig().getInt("claims.auto-expand-up", 30);
            minY = Math.max(world.getMinHeight(), first.getBlockY() - down);
            maxY = Math.min(world.getMaxHeight() - 1, first.getBlockY() + up);
            msg.send(player, "&7两个角在同一高度，已自动向上 " + up + " 格、向下 " + down + " 格扩展。");
        } else {
            minY = Math.min(first.getBlockY(), second.getBlockY());
            maxY = Math.max(first.getBlockY(), second.getBlockY());
        }
        Claim claim = new Claim();
        claim.name = name;
        claim.nameKey = name.toLowerCase(Locale.ROOT);
        claim.owner = player.getUniqueId();
        claim.ownerName = player.getName();
        claim.world = world.getName();
        claim.minX = minX;
        claim.maxX = maxX;
        claim.minY = minY;
        claim.maxY = maxY;
        claim.minZ = minZ;
        claim.maxZ = maxZ;
        claim.createdAt = System.currentTimeMillis();

        if (byName(name) != null) {
            msg.send(player, "&c名字 &f" + name + " &c已被其他领地占用。");
            return false;
        }
        for (Claim other : cache.getOrDefault(world.getName(), List.of())) {
            if (claim.intersects(other)) {
                msg.send(player, "&c和领地 &f" + other.name + " &c（主人 " + other.ownerName + "）重叠了。");
                return false;
            }
        }
        long volume = claim.volume();
        long limit = limit(player);
        long used = used(player);
        if (used + volume > limit) {
            msg.send(player, "&c圈地额度不够：已用 &e" + used + " &c/ &e" + limit
                    + "&c，这次需要 &e" + volume + "&c。");
            return false;
        }
        int minSide = plugin.getConfig().getInt("claims.min-side", 3);
        if ((maxX - minX + 1) < minSide || (maxZ - minZ + 1) < minSide) {
            msg.send(player, "&c领地每边至少 " + minSide + " 格。");
            return false;
        }
        long id = store.insertClaim(claim);
        if (id <= 0) {
            msg.send(player, "&c创建失败，请稍后再试。");
            return false;
        }
        claim.id = id;
        cache.computeIfAbsent(claim.world, key -> new ArrayList<>()).add(claim);
        memberCache.put(id, new HashMap<>());
        clearSelection(player);
        msg.send(player, "&a领地 &f" + name + " &a创建成功：&7" + claim.sizeText()
                + "，已用 &e" + (used + volume) + "&7/&e" + limit + "&a。");
        return true;
    }

    public boolean delete(Player player, String name) {
        Claim claim = byName(name);
        if (claim == null) {
            msg.send(player, "&c找不到领地 &f" + name + "。");
            return false;
        }
        if (!claim.owner.equals(player.getUniqueId()) && !player.hasPermission("auroraplus.claim.admin")) {
            msg.send(player, "&c你不是这块领地的主人。");
            return false;
        }
        store.deleteClaim(claim.id);
        cache.getOrDefault(claim.world, new ArrayList<>()).remove(claim);
        memberCache.remove(claim.id);
        msg.send(player, "&7领地 &f" + claim.name + " &7已删除。");
        return true;
    }

    // ------------------------------------------------------------------
    // 信任与旗帜
    // ------------------------------------------------------------------

    public boolean trust(Player owner, String claimName, String targetName) {
        Claim claim = byName(claimName);
        if (claim == null) {
            msg.send(owner, "&c找不到领地 &f" + claimName + "。");
            return false;
        }
        if (!claim.owner.equals(owner.getUniqueId()) && !owner.hasPermission("auroraplus.claim.admin")) {
            msg.send(owner, "&c只有领地主人能添加信任成员。");
            return false;
        }
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(owner, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (target.getUniqueId().equals(claim.owner)) {
            msg.send(owner, "&e这是你自己。");
            return false;
        }
        Map<UUID, String> members = memberCache.computeIfAbsent(claim.id, key -> new HashMap<>());
        if (members.containsKey(target.getUniqueId())) {
            msg.send(owner, "&e" + Players.name(target) + " 已经被信任了。");
            return false;
        }
        store.addClaimMember(claim.id, target.getUniqueId(), Players.name(target), "TRUSTED");
        members.put(target.getUniqueId(), "TRUSTED");
        msg.send(owner, "&a已信任 &f" + Players.name(target) + "&a，他可自由建造与使用容器。");
        if (target.isOnline() && target.getPlayer() != null) {
            msg.send(target.getPlayer(), "&a你被信任进入领地 &f" + claim.name
                    + " &a（主人 " + claim.ownerName + "）。");
        }
        return true;
    }

    public boolean untrust(Player owner, String claimName, String targetName) {
        Claim claim = byName(claimName);
        if (claim == null) {
            msg.send(owner, "&c找不到领地 &f" + claimName + "。");
            return false;
        }
        if (!claim.owner.equals(owner.getUniqueId()) && !owner.hasPermission("auroraplus.claim.admin")) {
            msg.send(owner, "&c只有领地主人能移除信任。");
            return false;
        }
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(owner, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        store.removeClaimMember(claim.id, target.getUniqueId());
        Map<UUID, String> members = memberCache.get(claim.id);
        if (members != null) {
            members.remove(target.getUniqueId());
        }
        msg.send(owner, "&7已取消信任 &f" + Players.name(target) + "&7。");
        return true;
    }

    public boolean flag(Player owner, String claimName, String flag, boolean value) {
        Claim claim = byName(claimName);
        if (claim == null) {
            msg.send(owner, "&c找不到领地 &f" + claimName + "。");
            return false;
        }
        if (!claim.owner.equals(owner.getUniqueId()) && !owner.hasPermission("auroraplus.claim.admin")) {
            msg.send(owner, "&c只有领地主人能改旗帜。");
            return false;
        }
        String key = flag.toLowerCase(Locale.ROOT);
        if (!FLAG_NAMES.containsKey(key)) {
            msg.send(owner, "&c未知旗帜 &f" + flag + "&c，可选：" + String.join("/", FLAG_NAMES.keySet()));
            return false;
        }
        claim.flag(key, value);
        store.updateClaimFlags(claim);
        msg.send(owner, "&a领地 &f" + claim.name + " &a的旗帜 &f" + FLAG_NAMES.get(key)
                + " &a已设为 " + (value ? "&a开启" : "&c关闭") + "&a。");
        return true;
    }

    // ------------------------------------------------------------------
    // 权限判断
    // ------------------------------------------------------------------

    public boolean isMember(Claim claim, Player player) {
        if (claim.owner.equals(player.getUniqueId())) {
            return true;
        }
        Map<UUID, String> members = memberCache.get(claim.id);
        return members != null && members.containsKey(player.getUniqueId());
    }

    public boolean canBuild(Player player, Location location) {
        if (player.hasPermission("auroraplus.claim.admin")) {
            return true;
        }
        Claim claim = claimAt(location);
        return claim == null || isMember(claim, player);
    }

    public boolean canUse(Player player, Location location) {
        Claim claim = claimAt(location);
        if (claim == null || isMember(claim, player) || player.hasPermission("auroraplus.claim.admin")) {
            return true;
        }
        return claim.flag("use");
    }

    public boolean canContainer(Player player, Location location) {
        Claim claim = claimAt(location);
        if (claim == null || isMember(claim, player) || player.hasPermission("auroraplus.claim.admin")) {
            return true;
        }
        return claim.flag("container");
    }

    public boolean canEnter(Player player, Location location) {
        Claim claim = claimAt(location);
        if (claim == null || isMember(claim, player) || player.hasPermission("auroraplus.claim.admin")) {
            return true;
        }
        return claim.flag("enter");
    }

    public boolean pvpAllowed(Location location) {
        Claim claim = claimAt(location);
        return claim == null || claim.flag("pvp");
    }

    public boolean explosionAllowed(Location location) {
        Claim claim = claimAt(location);
        return claim == null || claim.flag("explosion");
    }

    public boolean fireAllowed(Location location) {
        Claim claim = claimAt(location);
        return claim == null || claim.flag("fire");
    }

    public String describe(Claim claim) {
        StringBuilder builder = new StringBuilder();
        builder.append("&8&l▬▬▬ &b&l领地 ").append(claim.name).append(" &8&l▬▬▬\n");
        builder.append("&7主人：&f").append(claim.ownerName).append("\n");
        builder.append("&7范围：&f").append(claim.sizeText()).append("\n");
        builder.append("&7坐标：&f").append(claim.minX).append("~").append(claim.maxX).append(" / ")
                .append(claim.minY).append("~").append(claim.maxY).append(" / ")
                .append(claim.minZ).append("~").append(claim.maxZ).append("\n");
        builder.append("&7旗帜：&f");
        Map<String, Boolean> flags = claim.flagMap();
        int index = 0;
        for (Map.Entry<String, String> entry : FLAG_NAMES.entrySet()) {
            boolean value = Boolean.TRUE.equals(flags.get(entry.getKey()));
            if (index++ > 0) {
                builder.append("&7, ");
            }
            builder.append(value ? "&a" : "&c").append(entry.getValue())
                    .append(value ? "&7[开]" : "&7[关]");
        }
        builder.append("\n&7信任成员：&f");
        Map<UUID, String> members = memberCache.get(claim.id);
        if (members == null || members.isEmpty()) {
            builder.append("无");
        } else {
            int count = 0;
            for (UUID uuid : members.keySet()) {
                if (count++ > 0) {
                    builder.append("&7, ");
                }
                OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
                builder.append(offline.getName() == null ? uuid.toString().substring(0, 8) : offline.getName());
            }
        }
        return builder.toString();
    }

    public void forget(Player player) {
        selections.remove(player.getUniqueId());
    }
}
