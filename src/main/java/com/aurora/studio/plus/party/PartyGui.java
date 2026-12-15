package com.aurora.studio.plus.party;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.model.Party;
import com.aurora.studio.plus.model.PartyMember;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 队伍界面：成员列表、邀请、组队博彩选玩法、组队买股。 */
public final class PartyGui implements Listener {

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
    private final PartyService parties;
    private final Msg msg;

    public PartyGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.parties = plugin.parties();
        this.msg = plugin.msg();
    }

    public void openMain(Player player) {
        Party party = parties.partyOf(player.getUniqueId());
        if (party == null) {
            openNoParty(player);
            return;
        }
        MenuHolder holder = new MenuHolder("party", "MAIN");
        Inventory inventory = Ui.chest(holder, 54, "&8队伍 &7- &b" + party.name);
        holder.id(party.id);
        Ui.frame(inventory);
        List<PartyMember> members = parties.members(party);
        for (int i = 0; i < GRID.length && i < members.size(); i++) {
            PartyMember member = members.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6身份: " + (member.role.equals("OWNER") ? "&6队长" : "&a队员"));
            lore.add("  &f&l▶ &6状态: " + (Bukkit.getPlayer(member.uuid) != null ? "&a在线" : "&7离线"));
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(member.uuid),
                    "&e" + member.name, lore));
        }
        inventory.setItem(45, Ui.button(Material.NAME_TAG, "&a&l邀请玩家", "点击输入要邀请的名字"));
        inventory.setItem(46, Ui.button(Material.SLIME_BALL, "&6&l组队博彩", "10 种玩法，赢家通吃"));
        inventory.setItem(47, Ui.button(Material.GOLD_INGOT, "&b&l组队买股", "输入：代码 数量"));
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l退出队伍"));
        if (party.owner.equals(player.getUniqueId())) {
            inventory.setItem(49, Ui.button(Material.TNT, "&4&l解散队伍", "只有队长能解散"));
        } else {
            inventory.setItem(49, Ui.icon(Material.PAPER, "&7队伍信息", List.of(
                    Ui.SEP, "  &f&l▶ &6队长: &e" + party.ownerName, Ui.SEP)));
        }
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void openNoParty(Player player) {
        MenuHolder holder = new MenuHolder("party", "NONE");
        Inventory inventory = Ui.chest(holder, 54, "&8队伍 &7- &b极光Plus");
        Ui.frame(inventory);
        inventory.setItem(22, Ui.icon(Material.NETHER_STAR, "&b&l你还没有队伍", List.of(
                Ui.SEP,
                "  &f&l▶ &6建队后可一起博彩、一起买股",
                "  &f&l▶ &6队员共享队伍聊天 &f/party chat",
                Ui.SEP)));
        inventory.setItem(47, Ui.button(Material.NAME_TAG, "&a&l创建队伍", "输入 2~16 字的队伍名"));
        inventory.setItem(45, Ui.button(Material.WRITABLE_BOOK, "&b&l查看邀请", "别人邀请你时会出现在这里"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openInvites(Player player) {
        MenuHolder holder = new MenuHolder("party", "INVITES");
        Inventory inventory = Ui.chest(holder, 54, "&8队伍邀请 &7- &b极光Plus");
        Ui.frame(inventory);
        List<String[]> invites = parties.invites(player);
        for (int i = 0; i < GRID.length && i < invites.size(); i++) {
            String[] row = invites.get(i);
            inventory.setItem(GRID[i], Ui.button(Material.WRITABLE_BOOK, "&e" + row[1], "队长 " + row[2],
                    "左键接受邀请"));
        }
        if (invites.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.PAPER, "&7暂无队伍邀请"));
        }
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openGames(Player player) {
        MenuHolder holder = new MenuHolder("party", "GAMES");
        Inventory inventory = Ui.chest(holder, 54, "&8组队博彩 &7- &b极光Plus");
        Ui.frame(inventory);
        Material[] icons = {Material.SLIME_BALL, Material.TARGET, Material.GOLD_NUGGET, Material.JUKEBOX,
                Material.PAPER, Material.GOLD_INGOT, Material.COMPASS, Material.SADDLE,
                Material.PLAYER_HEAD, Material.FIRE_CHARGE};
        int index = 0;
        for (String key : PartyService.GAMES.keySet()) {
            String name = PartyService.GAMES.get(key);
            inventory.setItem(GRID[index], Ui.button(icons[index % icons.length],
                    "&6&l" + name, "玩法代码 " + key, "点击输入每人下注额"));
            index++;
        }
        inventory.setItem(49, Ui.icon(Material.BOOK, "&c&l温馨提示", java.util.List.of(
                Ui.SEP, "  &f&l▶ &c现实赌博违法", "  &f&l▶ &7仅限游戏内虚拟币娱乐", Ui.SEP)));
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回队伍"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)
                || !holder.owner().equals("party")) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        switch (holder.view()) {
            case "MAIN" -> handleMain(player, slot);
            case "NONE" -> handleNoParty(player, slot);
            case "INVITES" -> handleInvites(player, slot);
            case "GAMES" -> handleGames(player, slot);
            default -> {
            }
        }
    }

    private void handleMain(Player player, int slot) {
        switch (slot) {
            case 45 -> plugin.prompts().ask(player, "&7输入要邀请的玩家名字：", input -> {
                parties.invite(player, input.trim());
                openMain(player);
            });
            case 46 -> openGames(player);
            case 47 -> plugin.prompts().ask(player, "&7输入：&f股票代码 数量&7（例：TOY 10）", input -> {
                String[] parts = input.trim().split("\\s+");
                if (parts.length < 2) {
                    msg.send(player, "&c格式：代码 数量，例如 TOY 10");
                    return;
                }
                try {
                    parties.groupStock(player, "buy", parts[0].toUpperCase(Locale.ROOT),
                            Long.parseLong(parts[1]));
                } catch (NumberFormatException ex) {
                    msg.send(player, "&c数量格式不对。");
                }
                openMain(player);
            });
            case 48 -> {
                parties.leave(player);
                openNoParty(player);
            }
            case 49 -> {
                parties.disband(player);
                openNoParty(player);
            }
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleNoParty(Player player, int slot) {
        switch (slot) {
            case 47 -> plugin.prompts().ask(player, "&7输入队伍名（2~16 字）：", input -> {
                if (parties.create(player, input.trim())) {
                    openMain(player);
                }
            });
            case 45 -> openInvites(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleInvites(Player player, int slot) {
        if (slot == 48) {
            openMain(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<String[]> invites = parties.invites(player);
        int index = gridIndex(slot);
        if (index >= invites.size()) {
            return;
        }
        if (parties.accept(player, invites.get(index)[1])) {
            openMain(player);
        }
    }

    private void handleGames(Player player, int slot) {
        if (slot == 48) {
            openMain(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<String> keys = new ArrayList<>(PartyService.GAMES.keySet());
        int index = gridIndex(slot);
        if (index >= keys.size()) {
            return;
        }
        String key = keys.get(index);
        plugin.prompts().askAmount(player, "&7输入每人下注额（玩法 " + PartyService.GAMES.get(key) + "）：",
                amount -> {
                    parties.startBet(player, key, amount);
                    openMain(player);
                });
    }

    private boolean isGrid(int slot) {
        for (int grid : GRID) {
            if (grid == slot) {
                return true;
            }
        }
        return false;
    }

    private int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder && holder.owner().equals("party")) {
            event.setCancelled(true);
        }
    }
}
