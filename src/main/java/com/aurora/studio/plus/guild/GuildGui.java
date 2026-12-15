package com.aurora.studio.plus.guild;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 公会界面：成员头像墙 + 邀请/存款/退出/解散按钮。
 * 复杂操作复用 /guild 子命令，界面只负责展示与快捷入口。
 */
public final class GuildGui implements Listener {

    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                GRID[index++] = 10 + row * 9 + col;
            }
        }
    }

    private final AuroraPlusPlugin plugin;

    public GuildGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    private long guildOf(UUID uuid) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT guild_id FROM ap_guild_members WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet set = statement.executeQuery()) {
                return set.next() ? set.getLong(1) : -1L;
            }
        } catch (Throwable throwable) {
            return -1L;
        }
    }

    public void open(Player player) {
        long id = guildOf(player.getUniqueId());
        if (id <= 0L) {
            MenuHolder holder = new MenuHolder("guild", "NONE");
            Inventory inventory = Ui.chest(holder, 27, "&8公会 &7- &c尚未加入");
            Ui.frame(inventory);
            inventory.setItem(13, Ui.button(Material.WRITABLE_BOOK, "&a&l创建公会",
                    "&7点击后输入公会名字"));
            inventory.setItem(26, Ui.button(Material.BARRIER, "&c&l关闭"));
            com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
            return;
        }
        String name = "";
        double balance = 0.0D;
        UUID leader = null;
        List<UUID> members = new ArrayList<>();
        List<String> memberNames = new ArrayList<>();
        List<String> roles = new ArrayList<>();
        try (Connection connection = plugin.db().connection()) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT name, balance, leader_uuid FROM ap_guilds WHERE id = ?")) {
                statement.setLong(1, id);
                try (ResultSet set = statement.executeQuery()) {
                    if (set.next()) {
                        name = set.getString(1);
                        balance = set.getDouble(2);
                        try {
                            leader = UUID.fromString(set.getString(3));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT uuid, name, role FROM ap_guild_members WHERE guild_id = ? ORDER BY role")) {
                statement.setLong(1, id);
                try (ResultSet set = statement.executeQuery()) {
                    while (set.next()) {
                        try {
                            members.add(UUID.fromString(set.getString(1)));
                            memberNames.add(set.getString(2));
                            roles.add(set.getString(3));
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("读取公会界面数据失败：" + throwable.getMessage());
        }
        MenuHolder holder = new MenuHolder("guild", "MAIN");
        holder.id(id);
        Inventory inventory = Ui.chest(holder, 54, "&8公会 &7- &b" + name);
        Ui.frame(inventory);
        for (int i = 0; i < GRID.length && i < members.size(); i++) {
            String role = roles.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6身份: " + ("LEADER".equals(role) ? "&6会长" : "&a成员"));
            lore.add("  &f&l▶ &6状态: " + (Bukkit.getPlayer(members.get(i)) != null ? "&a在线" : "&7离线"));
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(members.get(i)),
                    (leader != null && leader.equals(members.get(i)) ? "&6" : "&e") + memberNames.get(i), lore));
        }
        inventory.setItem(45, Ui.button(Material.NAME_TAG, "&a&l邀请玩家", "&7输入：&f/guild invite <玩家>"));
        inventory.setItem(46, Ui.button(Material.GOLD_INGOT, "&6&l存入金库", "&7输入：&f/guild deposit <金额>"));
        inventory.setItem(47, Ui.button(Material.CHEST, "&b&l金库余额", "&7当前：&a" + plugin.economy().format(balance),
                "&7存钱后全公会可用"));
        inventory.setItem(49, Ui.button(Material.OAK_DOOR, "&c&l退出公会", "&7会长需先解散"));
        if (leader != null && leader.equals(player.getUniqueId())) {
            inventory.setItem(53, Ui.button(Material.BARRIER, "&4&l解散公会", "&7会删除所有成员关系"));
        }
        inventory.setItem(48, Ui.button(Material.PLAYER_HEAD, "&e&l成员列表", "&7成员共 " + members.size() + " 人"));
        inventory.setItem(51, Ui.button(Material.CHEST, "&b&l返回主菜单", "回到 /menu 功能总览"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder) || !"guild".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        switch (holder.view()) {
            case "MAIN" -> {
                switch (event.getRawSlot()) {
                    case 45 -> plugin.prompts().ask(player, "&7输入要邀请的玩家名字：", input -> {
                        player.performCommand("guild invite " + input.trim());
                        open(player);
                    });
                    case 46 -> plugin.prompts().askAmount(player, "&7输入要存入公会金库的金额：", amount -> {
                        if (amount != null && amount > 0) {
                            player.performCommand("guild deposit " + amount);
                        }
                        open(player);
                    });
                    case 49 -> {
                        player.closeInventory();
                        player.performCommand("guild leave");
                    }
                    case 53 -> {
                        player.closeInventory();
                        player.performCommand("guild disband");
                    }
                    case 48 -> player.performCommand("guild info");
                    case 51 -> plugin.menuGui().openHub(player);
                    default -> {
                    }
                }
            }
            case "NONE" -> {
                if (event.getRawSlot() == 26) {
                    player.closeInventory();
                    return;
                }
                plugin.prompts().ask(player, "&7输入公会名字（最长 16 字）：", input -> {
                    String name = input.trim();
                    if (!name.isEmpty()) {
                        player.performCommand("guild create " + name);
                    }
                    open(player);
                });
            }
            default -> {
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder && "guild".equals(holder.owner())) {
            event.setCancelled(true);
        }
    }
}
