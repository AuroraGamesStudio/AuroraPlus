package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 箱子锁：/lock 锁住看向的容器，别人打不开也拆不掉。 */
public final class ChestLock implements Listener, org.bukkit.command.CommandExecutor {

    private final AuroraPlusPlugin plugin;

    public ChestLock(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        ensureTable();
    }

    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS ap_locks (world VARCHAR(64), x INT, y INT, z INT, "
                + "owner VARCHAR(64), members TEXT, created BIGINT, PRIMARY KEY (world, x, y, z))";
        Connection connection = conn();
        try ( PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.executeUpdate();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("创建锁表失败：" + throwable.getMessage());
        }
    }

    public record Lock(String world, int x, int y, int z, UUID owner, List<UUID> members, long created) {
    }

    private Lock find(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT * FROM ap_locks WHERE world=? AND x=? AND y=? AND z=?")) {
            statement.setString(1, location.getWorld().getName());
            statement.setInt(2, location.getBlockX());
            statement.setInt(3, location.getBlockY());
            statement.setInt(4, location.getBlockZ());
            try (ResultSet set = statement.executeQuery()) {
                if (!set.next()) {
                    return null;
                }
                return read(set);
            }
        } catch (Throwable throwable) {
            return null;
        }
    }

    private Lock read(ResultSet set) throws Exception {
        List<UUID> members = new ArrayList<>();
        String raw = set.getString("members");
        if (raw != null && !raw.isBlank()) {
            for (String piece : raw.split(",")) {
                try {
                    members.add(UUID.fromString(piece.trim()));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return new Lock(set.getString("world"), set.getInt("x"), set.getInt("y"), set.getInt("z"),
                UUID.fromString(set.getString("owner")), members, set.getLong("created"));
    }

    private List<Lock> byOwner(UUID owner) {
        List<Lock> list = new ArrayList<>();
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT * FROM ap_locks WHERE owner=?")) {
            statement.setString(1, owner.toString());
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    list.add(read(set));
                }
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private void write(Lock lock) {
        StringBuilder members = new StringBuilder();
        for (UUID uuid : lock.members()) {
            if (members.length() > 0) {
                members.append(',');
            }
            members.append(uuid);
        }
        Connection connection = conn();
        try {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM ap_locks WHERE world=? AND x=? AND y=? AND z=?")) {
                delete.setString(1, lock.world());
                delete.setInt(2, lock.x());
                delete.setInt(3, lock.y());
                delete.setInt(4, lock.z());
                delete.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO ap_locks (world, x, y, z, owner, members, created) VALUES (?,?,?,?,?,?,?)")) {
                insert.setString(1, lock.world());
                insert.setInt(2, lock.x());
                insert.setInt(3, lock.y());
                insert.setInt(4, lock.z());
                insert.setString(5, lock.owner().toString());
                insert.setString(6, members.toString());
                insert.setLong(7, lock.created());
                insert.executeUpdate();
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("保存锁失败：" + throwable.getMessage());
        }
    }

    private void remove(Location location) {
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM ap_locks WHERE world=? AND x=? AND y=? AND z=?")) {
            statement.setString(1, location.getWorld().getName());
            statement.setInt(2, location.getBlockX());
            statement.setInt(3, location.getBlockY());
            statement.setInt(4, location.getBlockZ());
            statement.executeUpdate();
        } catch (Throwable ignored) {
        }
    }

    public boolean canOpen(Player player, Location location) {
        Lock lock = find(location);
        if (lock == null) {
            return true;
        }
        if (lock.owner().equals(player.getUniqueId()) || lock.members().contains(player.getUniqueId())) {
            return true;
        }
        return player.hasPermission("auroraplus.lock.bypass") || player.isOp();
    }

    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                             String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c只有玩家可以使用。");
            return true;
        }
        switch (command.getName().toLowerCase()) {
            case "lock" -> lock(player, args);
            case "unlock" -> unlock(player);
            case "locklist" -> openList(player, 0);
            default -> {
            }
        }
        return true;
    }

    private void lock(Player player, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("add") || args[0].equalsIgnoreCase("remove"))) {
            share(player, args);
            return;
        }
        Block block = player.getTargetBlockExact(6);
        if (block == null || !(block.getState() instanceof Container)) {
            plugin.msg().send(player, "&c请对着箱子、桶、熔炉这类容器使用 &e/lock");
            return;
        }
        Lock exist = find(block.getLocation());
        if (exist != null) {
            plugin.msg().send(player, exist.owner().equals(player.getUniqueId())
                    ? "&7这个容器已经锁上了。" : "&c这个容器是别人的。");
            return;
        }
        write(new Lock(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(),
                player.getUniqueId(), new ArrayList<>(), System.currentTimeMillis()));
        plugin.msg().send(player, "&a已上锁 &7(" + block.getX() + ", " + block.getY() + ", " + block.getZ()
                + ") &7用 &f/lock add <玩家> &7可以共享给朋友。");
    }

    private void share(Player player, String[] args) {
        if (args.length < 2) {
            plugin.msg().send(player, "&c用法：&e/lock add|remove <玩家>");
            return;
        }
        Block block = player.getTargetBlockExact(6);
        Lock lock = block == null ? null : find(block.getLocation());
        if (lock == null) {
            plugin.msg().send(player, "&c请对着已上锁的容器操作。");
            return;
        }
        if (!lock.owner().equals(player.getUniqueId()) && !player.isOp()) {
            plugin.msg().send(player, "&c只有主人能管理共享名单。");
            return;
        }
        UUID target = Bukkit.getOfflinePlayer(args[1]).getUniqueId();
        List<UUID> members = new ArrayList<>(lock.members());
        if (args[0].equalsIgnoreCase("add")) {
            if (members.contains(target) || target.equals(lock.owner())) {
                plugin.msg().send(player, "&7他已经在名单里了。");
                return;
            }
            members.add(target);
            plugin.msg().send(player, "&a已把 &f" + args[1] + " &a加入共享名单。");
        } else {
            members.remove(target);
            plugin.msg().send(player, "&a已把 &f" + args[1] + " &a移出共享名单。");
        }
        write(new Lock(lock.world(), lock.x(), lock.y(), lock.z(), lock.owner(), members, lock.created()));
    }

    private void unlock(Player player) {
        Block block = player.getTargetBlockExact(6);
        Lock lock = block == null ? null : find(block.getLocation());
        if (lock == null) {
            plugin.msg().send(player, "&c这里没有上锁的容器。");
            return;
        }
        if (!lock.owner().equals(player.getUniqueId()) && !player.isOp()) {
            plugin.msg().send(player, "&c这不是你的容器。");
            return;
        }
        remove(block.getLocation());
        plugin.msg().send(player, "&a已解锁。");
    }

    // ------------------------------------------------------------------
    //  锁列表界面
    // ------------------------------------------------------------------
    public void openList(Player player, int page) {
        List<Lock> locks = byOwner(player.getUniqueId());
        int perPage = 28;
        int maxPage = Math.max(0, (locks.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("lock", "LIST");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8我的锁 &7- &b" + locks.size() + " 个");
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= locks.size()) {
                break;
            }
            Lock lock = locks.get(index);
            int slot = 10 + (i / 7) * 9 + (i % 7);
            inventory.setItem(slot, Ui.icon(Material.CHEST, "&e&l" + lock.world() + " &7(" + lock.x() + ", "
                    + lock.y() + ", " + lock.z() + ")", List.of(
                    Ui.SEP,
                    "  &f&l▶ &6共享: &f" + (lock.members().isEmpty() ? "无" : lock.members().size() + " 人"),
                    "  &f&l▶ &7左键传送到附近",
                    "  &f&l▶ &cShift+左键解锁",
                    Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"lock".equals(holder.owner())) {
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
        if (slot == 45 || slot == 50) {
            openList(player, holder.page() + (slot == 45 ? -1 : 1));
            return;
        }
        int index = gridIndex(slot);
        List<Lock> locks = byOwner(player.getUniqueId());
        int target = holder.page() * 28 + index;
        if (index < 0 || target >= locks.size()) {
            return;
        }
        Lock lock = locks.get(target);
        if (event.isShiftClick()) {
            Location location = new Location(Bukkit.getWorld(lock.world()), lock.x(), lock.y(), lock.z());
            if (location.getWorld() != null) {
                remove(location);
                plugin.msg().send(player, "&a已解锁该容器。");
            }
            openList(player, holder.page());
            return;
        }
        org.bukkit.World world = Bukkit.getWorld(lock.world());
        if (world == null) {
            plugin.msg().send(player, "&c这个世界不存在了。");
            return;
        }
        player.teleport(new Location(world, lock.x() + 0.5, lock.y() + 1, lock.z() + 0.5));
        plugin.msg().send(player, "&a已传送到锁的位置。");
        player.closeInventory();
    }

    private static int gridIndex(int slot) {
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                if (10 + row * 9 + col == slot) {
                    return row * 7 + col;
                }
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------
    //  保护
    // ------------------------------------------------------------------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (!(event.getInventory().getHolder() instanceof Container container)) {
            return;
        }
        if (!canOpen(player, container.getLocation())) {
            event.setCancelled(true);
            plugin.msg().send(player, "&c这个容器上锁了。");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Lock lock = find(block.getLocation());
        if (lock == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!lock.owner().equals(player.getUniqueId()) && !player.isOp()
                && !player.hasPermission("auroraplus.lock.bypass")) {
            event.setCancelled(true);
            plugin.msg().send(player, "&c这是 &f" + Bukkit.getOfflinePlayer(lock.owner()).getName() + " &c上锁的容器。");
            return;
        }
        if (lock.owner().equals(player.getUniqueId())) {
            plugin.msg().send(player, "&7已拆除自己的锁。");
        }
        remove(block.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null || event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!(event.getClickedBlock().getState() instanceof Container)) {
            return;
        }
        Lock lock = find(event.getClickedBlock().getLocation());
        if (lock == null) {
            return;
        }
        if (!canOpen(event.getPlayer(), event.getClickedBlock().getLocation())) {
            plugin.msg().send(event.getPlayer(), "&c这个容器上锁了。");
        }
    }

    private Connection conn() {
        try {
            return plugin.db().connection();
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

}