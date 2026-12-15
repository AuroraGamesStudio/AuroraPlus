package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.material.Openable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 门锁：支持木门 / 铁门 / 栅栏门 / 活板门 / 栅栏大门的玩家级锁。
 * 三种解锁方式：FINGERPRINT（仅授权玩家）、PASSWORD（密码）、KEY（钥匙物品）。
 * 全部用箱子 GUI 管理，不依赖自定义 UI 资源包。
 */
public final class DoorLock implements Listener, CommandExecutor {

    private static final String TITLE_MAIN = ChatColor.DARK_AQUA + "门锁管理";
    /**
     * 用方块名动态解析，避免低版本服务端（1.16 没有 MANGROVE/BAMBOO/CHERRY）静态字段初始化时
     * 直接抛 NoSuchFieldError 把整个插件带崩。
     */
    private static final List<String> DOOR_TYPE_NAMES = Arrays.asList(
            "OAK_DOOR", "SPRUCE_DOOR", "BIRCH_DOOR", "JUNGLE_DOOR",
            "ACACIA_DOOR", "DARK_OAK_DOOR", "CRIMSON_DOOR", "WARPED_DOOR",
            "MANGROVE_DOOR", "CHERRY_DOOR", "BAMBOO_DOOR", "IRON_DOOR",
            "OAK_TRAPDOOR", "SPRUCE_TRAPDOOR", "BIRCH_TRAPDOOR", "JUNGLE_TRAPDOOR",
            "ACACIA_TRAPDOOR", "DARK_OAK_TRAPDOOR", "CRIMSON_TRAPDOOR", "WARPED_TRAPDOOR",
            "IRON_TRAPDOOR",
            "OAK_FENCE_GATE", "SPRUCE_FENCE_GATE", "BIRCH_FENCE_GATE",
            "JUNGLE_FENCE_GATE", "ACACIA_FENCE_GATE", "DARK_OAK_FENCE_GATE",
            "CRIMSON_FENCE_GATE", "WARPED_FENCE_GATE");

    private static final List<Material> DOOR_TYPES = buildDoorTypes();

    private static List<Material> buildDoorTypes() {
        List<Material> list = new ArrayList<>();
        for (String name : DOOR_TYPE_NAMES) {
            Material m = Material.matchMaterial(name);
            if (m != null) {
                list.add(m);
            }
        }
        return list;
    }

    public record DLock(String world, int x, int y, int z, UUID owner, String mode,
                        String secret, List<UUID> members, long created) {
    }

    private final AuroraPlusPlugin plugin;
    private final Map<UUID, String> pendingInput = new HashMap<>();

    public DoorLock(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        ensureTable();
    }

    // ---------------- 存储 ----------------

    private Connection conn() {
        try {
            return plugin.db().connection();
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private void ensureTable() {
        try (PreparedStatement ps = conn().prepareStatement(
                "CREATE TABLE IF NOT EXISTS ap_door_lock ("
                        + "world VARCHAR(64), x INT, y INT, z INT, owner VARCHAR(64), mode VARCHAR(16),"
                        + "secret VARCHAR(128), members TEXT, created BIGINT,"
                        + "PRIMARY KEY (world, x, y, z))")) {
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("门锁表创建失败: " + e.getMessage());
        }
    }

    private DLock find(Location loc) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM ap_door_lock WHERE world=? AND x=? AND y=? AND z=?")) {
            ps.setString(1, loc.getWorld().getName());
            ps.setInt(2, loc.getBlockX());
            ps.setInt(3, loc.getBlockY());
            ps.setInt(4, loc.getBlockZ());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private DLock read(ResultSet rs) throws Exception {
        List<UUID> members = new ArrayList<>();
        String raw = rs.getString("members");
        if (raw != null && !raw.isBlank()) {
            for (String s : raw.split(",")) {
                if (!s.isBlank()) members.add(UUID.fromString(s.trim()));
            }
        }
        return new DLock(rs.getString("world"), rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                UUID.fromString(rs.getString("owner")), rs.getString("mode"),
                rs.getString("secret"), members, rs.getLong("created"));
    }

    private void write(DLock lock) {
        try (PreparedStatement ps = conn().prepareStatement(
                "REPLACE INTO ap_door_lock (world,x,y,z,owner,mode,secret,members,created) VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setString(1, lock.world());
            ps.setInt(2, lock.x());
            ps.setInt(3, lock.y());
            ps.setInt(4, lock.z());
            ps.setString(5, lock.owner().toString());
            ps.setString(6, lock.mode());
            ps.setString(7, lock.secret());
            StringBuilder sb = new StringBuilder();
            for (UUID id : lock.members()) {
                if (sb.length() > 0) sb.append(',');
                sb.append(id);
            }
            ps.setString(8, sb.toString());
            ps.setLong(9, lock.created());
            ps.executeUpdate();
        } catch (Exception e) {
            plugin.getLogger().warning("门锁写入失败: " + e.getMessage());
        }
    }

    private void remove(Location loc) {
        try (PreparedStatement ps = conn().prepareStatement(
                "DELETE FROM ap_door_lock WHERE world=? AND x=? AND y=? AND z=?")) {
            ps.setString(1, loc.getWorld().getName());
            ps.setInt(2, loc.getBlockX());
            ps.setInt(3, loc.getBlockY());
            ps.setInt(4, loc.getBlockZ());
            ps.executeUpdate();
        } catch (Exception ignored) {
        }
    }

    private List<DLock> byOwner(UUID owner) {
        List<DLock> out = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM ap_door_lock WHERE owner=? ORDER BY created DESC LIMIT 45")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(read(rs));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ---------------- 判定 ----------------

    public boolean canOpen(Player player, Block block) {
        if (block == null || !isDoorLike(block.getType())) {
            return true;
        }
        DLock lock = find(block.getLocation());
        if (lock == null) return true;
        if (lock.owner().equals(player.getUniqueId())) return true;
        if (lock.members().contains(player.getUniqueId())) return true;
        switch (lock.mode() == null ? "FINGERPRINT" : lock.mode()) {
            case "PASSWORD":
                pendingInput.put(player.getUniqueId(), "PASSWORD:" + key(block.getLocation()));
                player.sendMessage(ChatColor.YELLOW + "[门锁] 该门已加密，请在聊天栏输入密码。");
                return false;
            case "KEY":
                if (hasKey(player, lock.secret())) return true;
                player.sendMessage(ChatColor.RED + "[门锁] 需要对应的钥匙才能打开。");
                return false;
            default:
                player.sendMessage(ChatColor.RED + "[门锁] 这把锁属于 " + ownerName(lock.owner()) + "。");
                return false;
        }
    }

    private boolean hasKey(Player player, String keyId) {
        ItemStack inHand = player.getInventory().getItemInMainHand();
        if (inHand == null || !inHand.hasItemMeta()) return false;
        ItemMeta meta = inHand.getItemMeta();
        if (!meta.hasDisplayName() || !meta.hasLore()) return false;
        List<String> lore = meta.getLore();
        return lore != null && lore.contains(ChatColor.GRAY + "钥匙ID: " + keyId);
    }

    private static boolean isDoorLike(Material type) {
        return DOOR_TYPES.contains(type);
    }

    private static String key(Location loc) {
        return loc.getWorld().getName() + ":" + loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
    }

    private String ownerName(UUID id) {
        String name = Bukkit.getOfflinePlayer(id).getName();
        return name == null ? id.toString().substring(0, 8) : name;
    }

    // ---------------- 事件 ----------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (block == null || event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isDoorLike(block.getType())) return;
        Player player = event.getPlayer();

        // Shift + 右键：上锁 / 不满足条件时提示
        if (player.isSneaking()) {
            DLock existing = find(block.getLocation());
            if (existing != null) {
                if (existing.owner().equals(player.getUniqueId())) {
                    openGui(player, block);
                    event.setCancelled(true);
                }
                return;
            }
            lockBlock(player, block);
            event.setCancelled(true);
            return;
        }
        if (!canOpen(player, block)) {
            event.setCancelled(true);
        }
    }

    private void lockBlock(Player player, Block block) {
        long owned = byOwner(player.getUniqueId()).size();
        int limit = player.hasPermission("auroraplus.doorlock.unlimited") ? 999 : 10;
        if (owned >= limit) {
            player.sendMessage(ChatColor.RED + "[门锁] 最多只能上 " + limit + " 把锁。");
            return;
        }
        List<Block> chain = chainOf(block);
        long now = System.currentTimeMillis();
        for (Block b : chain) {
            write(new DLock(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(),
                    player.getUniqueId(), "FINGERPRINT", "", new ArrayList<>(), now));
        }
        player.sendMessage(ChatColor.GREEN + "[门锁] 已上锁" + (chain.size() > 1 ? "（连锁 " + chain.size() + " 格）" : "")
                + "，Shift+右键 可设置解锁方式。");
    }

    /** 双格门 + 3x3x3 内同类门方块一起锁 */
    private List<Block> chainOf(Block origin) {
        List<Block> out = new ArrayList<>();
        out.add(origin);
        if (origin.getBlockData() instanceof Openable) {
            Block below = origin.getRelative(0, -1, 0);
            Block above = origin.getRelative(0, 1, 0);
            if (below.getType() == origin.getType()) out.add(below);
            if (above.getType() == origin.getType()) out.add(above);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Block b = origin.getRelative(dx, dy, dz);
                    if (b.getType() == origin.getType() && !out.contains(b)) out.add(b);
                }
            }
        }
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        DLock lock = find(event.getBlock().getLocation());
        if (lock == null) return;
        Player player = event.getPlayer();
        if (!lock.owner().equals(player.getUniqueId()) && !player.hasPermission("auroraplus.doorlock.admin")) {
            event.setCancelled(true);
            player.sendMessage(ChatColor.RED + "[门锁] 这不是你的锁。");
            return;
        }
        remove(event.getBlock().getLocation());
        player.sendMessage(ChatColor.GRAY + "[门锁] 锁已移除。");
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String pending = pendingInput.get(player.getUniqueId());
        if (pending == null) return;
        if (!pending.startsWith("PASSWORD:") && !pending.startsWith("SETPASS:")) return;
        event.setCancelled(true);
        String text = event.getMessage().trim();
        pendingInput.remove(player.getUniqueId());
        if (!text.matches("\\d{4,8}")) {
            player.sendMessage(ChatColor.RED + "[门锁] 密码必须是 4-8 位数字。");
            return;
        }
        int sep = pending.indexOf(':');
        String op = pending.substring(0, sep);
        String[] parts = pending.substring(sep + 1).split(":");
        Location loc = new Location(Bukkit.getWorld(parts[0]),
                Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        DLock lock = find(loc);
        if (lock == null) return;
        if (op.equals("SETPASS")) {
            if (!lock.owner().equals(player.getUniqueId())) return;
            write(new DLock(lock.world(), lock.x(), lock.y(), lock.z(), lock.owner(),
                    "PASSWORD", text, lock.members(), lock.created()));
            player.sendMessage(ChatColor.GREEN + "[门锁] 密码已设置。");
        } else {
            if (lock.secret() != null && lock.secret().equals(text)) {
                player.sendMessage(ChatColor.GREEN + "[门锁] 密码正确，门已打开。");
            } else {
                player.sendMessage(ChatColor.RED + "[门锁] 密码错误。");
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pendingInput.remove(event.getPlayer().getUniqueId());
    }

    // ---------------- 命令 ----------------

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("只能在游戏内使用。");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("list")) {
            openList(player);
            return true;
        }
        player.sendMessage(ChatColor.AQUA + "[门锁] 对准木门/活板门/栅栏门 Shift+右键 上锁，再 Shift+右键 管理。");
        openList(player);
        return true;
    }

    private void openList(Player player) {
        List<DLock> locks = byOwner(player.getUniqueId());
        int rows = Math.max(1, Math.min(5, (locks.size() + 8) / 9));
        Inventory inv = Bukkit.createInventory(null, rows * 9, ChatColor.DARK_AQUA + "我的门锁 " + locks.size());
        for (int i = 0; i < Math.min(locks.size(), rows * 9); i++) {
            DLock lock = locks.get(i);
            ItemStack icon = new ItemStack(Material.IRON_DOOR);
            ItemMeta meta = icon.getItemMeta();
            meta.setDisplayName(ChatColor.YELLOW + lock.world() + " " + lock.x() + "," + lock.y() + "," + lock.z());
            meta.setLore(Arrays.asList(
                    ChatColor.GRAY + "方式: " + ChatColor.WHITE + modeName(lock.mode()),
                    ChatColor.GRAY + "成员: " + ChatColor.WHITE + (lock.members().size() + 1) + " 人",
                    ChatColor.DARK_GRAY + "点击传送到门口"));
            icon.setItemMeta(meta);
            inv.setItem(i, icon);
        }
        player.openInventory(inv);
    }

    private void openGui(Player player, Block block) {
        DLock lock = find(block.getLocation());
        if (lock == null) return;
        Inventory inv = Bukkit.createInventory(null, 27, TITLE_MAIN);
        inv.setItem(10, button(Material.PAPER, ChatColor.YELLOW + "密码锁",
                ChatColor.GRAY + "当前: " + modeName(lock.mode()),
                ChatColor.GRAY + "点击后聊天栏输入 4-8 位数字"));
        inv.setItem(12, button(Material.PLAYER_HEAD, ChatColor.AQUA + "指纹锁",
                ChatColor.GRAY + "仅自己与成员可开",
                ChatColor.GRAY + "点击切换"));
        inv.setItem(14, button(Material.TRIPWIRE_HOOK, ChatColor.GOLD + "钥匙锁",
                ChatColor.GRAY + "生成一把钥匙物品",
                ChatColor.GRAY + "持有钥匙的人都能开"));
        inv.setItem(16, button(Material.NAME_TAG, ChatColor.GREEN + "添加成员",
                ChatColor.GRAY + "点击后聊天栏输入玩家名"));
        inv.setItem(22, button(Material.BARRIER, ChatColor.RED + "删除这把锁"));
        player.openInventory(inv);
        pendingInput.put(player.getUniqueId(), "GUI:" + key(block.getLocation()));
    }

    private ItemStack button(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    private static String modeName(String mode) {
        if (mode == null) return "指纹锁";
        switch (mode.toUpperCase(Locale.ROOT)) {
            case "PASSWORD": return "密码锁";
            case "KEY": return "钥匙锁";
            default: return "指纹锁";
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (title.equals(TITLE_MAIN)) {
            event.setCancelled(true);
            String pending = pendingInput.get(player.getUniqueId());
            if (pending == null || !pending.startsWith("GUI:")) return;
            String[] parts = pending.substring(4).split(":");
            Location loc = new Location(Bukkit.getWorld(parts[0]),
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            DLock lock = find(loc);
            if (lock == null) {
                player.closeInventory();
                return;
            }
            int slot = event.getRawSlot();
            if (slot == 10) {
                pendingInput.put(player.getUniqueId(), "SETPASS:" + pending.substring(4));
                player.closeInventory();
                player.sendMessage(ChatColor.YELLOW + "[门锁] 请在聊天栏输入新密码（4-8 位数字）。");
            } else if (slot == 12) {
                write(new DLock(lock.world(), lock.x(), lock.y(), lock.z(), lock.owner(),
                        "FINGERPRINT", "", lock.members(), lock.created()));
                player.sendMessage(ChatColor.GREEN + "[门锁] 已切换为指纹锁。");
                player.closeInventory();
            } else if (slot == 14) {
                String keyId = Long.toHexString(System.nanoTime());
                write(new DLock(lock.world(), lock.x(), lock.y(), lock.z(), lock.owner(),
                        "KEY", keyId, lock.members(), lock.created()));
                ItemStack key = new ItemStack(Material.TRIPWIRE_HOOK);
                ItemMeta meta = key.getItemMeta();
                meta.setDisplayName(ChatColor.GOLD + "门钥匙");
                meta.setLore(Arrays.asList(ChatColor.GRAY + "钥匙ID: " + keyId,
                        ChatColor.DARK_GRAY + "手持右键门即可开启"));
                key.setItemMeta(meta);
                player.getInventory().addItem(key);
                player.sendMessage(ChatColor.GREEN + "[门锁] 已切换为钥匙锁，钥匙已放入背包。");
                player.closeInventory();
            } else if (slot == 16) {
                pendingInput.put(player.getUniqueId(), "ADD:" + pending.substring(4));
                player.closeInventory();
                player.sendMessage(ChatColor.YELLOW + "[门锁] 请在聊天栏输入要添加的玩家名。");
            } else if (slot == 22) {
                remove(loc);
                pendingInput.remove(player.getUniqueId());
                player.sendMessage(ChatColor.RED + "[门锁] 这把锁已删除。");
                player.closeInventory();
            }
            return;
        }
        if (title.startsWith(ChatColor.DARK_AQUA + "我的门锁")) {
            event.setCancelled(true);
        }
    }
}