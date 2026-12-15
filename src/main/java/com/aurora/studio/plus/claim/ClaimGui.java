package com.aurora.studio.plus.claim;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.model.Claim;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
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
import java.util.Map;

/** 领地界面：列表、详情、旗帜开关、信任。 */
public final class ClaimGui implements Listener {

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
    private final ClaimService claims;
    private final Msg msg;

    public ClaimGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.claims = plugin.claims();
        this.msg = plugin.msg();
    }

    public void openList(Player player) {
        openList(player, 0);
    }

    private void openList(Player player, int page) {
        List<Claim> mine = claims.claimsOf(player);
        int maxPage = Math.max(0, (mine.size() - 1) / GRID.length);
        MenuHolder holder = new MenuHolder("claim", "LIST");
        Inventory inventory = Ui.chest(holder, 54, "&8我的领地 &7- &b极光Plus");
        holder.page(page);
        Ui.frame(inventory);
        int from = page * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= mine.size()) {
                break;
            }
            Claim claim = mine.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6范围: &f" + claim.sizeText());
            lore.add("  &f&l▶ &6世界: &f" + claim.world);
            lore.add("  &f&l▶ &6坐标: &f" + claim.minX + "~" + claim.maxX + " / "
                    + claim.minY + "~" + claim.maxY + " / " + claim.minZ + "~" + claim.maxZ);
            lore.add("  &f&l▶ &6点击查看旗帜与信任");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(Material.GRASS_BLOCK, "&a&l" + claim.name, lore));
        }
        if (mine.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.GOLDEN_SHOVEL, "&7还没有领地",
                    "点下面领取圈地铲子", "选两个角后 /claim create <名字>"));
        }
        List<Claim> trusted = claims.trustedClaims(player);
        inventory.setItem(45, Ui.button(Material.GOLDEN_SHOVEL, "&b&l领取圈地铲子", "左键角1 / 右键角2"));
        inventory.setItem(46, Ui.button(Material.EMERALD, "&a&l创建领地", "点击输入领地名字"));
        inventory.setItem(47, Ui.button(Material.IRON_DOOR, "&e&l被信任的领地 &7(" + trusted.size() + ")",
                "点击查看你被信任的地方"));
        inventory.setItem(48, Ui.button(Material.ARROW, "&e&l上一页"));
        inventory.setItem(49, Ui.icon(Material.PAPER, "&f&l额度 &e" + claims.used(player) + "&7/&e"
                + claims.limit(player), List.of(Ui.SEP,
                "  &f&l▶ &6已用: &e" + claims.used(player),
                "  &f&l▶ &6上限: &e" + claims.limit(player), Ui.SEP)));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openTrusted(Player player) {
        MenuHolder holder = new MenuHolder("claim", "TRUSTED");
        Inventory inventory = Ui.chest(holder, 54, "&8被信任的领地 &7- &b极光Plus");
        Ui.frame(inventory);
        List<Claim> trusted = claims.trustedClaims(player);
        for (int i = 0; i < GRID.length && i < trusted.size(); i++) {
            Claim claim = trusted.get(i);
            inventory.setItem(GRID[i], Ui.button(Material.IRON_DOOR, "&e" + claim.name,
                    "主人 " + claim.ownerName, "左键传送到领地"));
        }
        if (trusted.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.PAPER, "&7没有被信任的领地"));
        }
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openDetail(Player player, Claim claim) {
        MenuHolder holder = new MenuHolder("claim", "DETAIL");
        Inventory inventory = Ui.chest(holder, 54, "&8领地 &7- &a" + claim.name);
        holder.id(claim.id);
        Ui.frame(inventory);
        inventory.setItem(4, Ui.icon(Material.GRASS_BLOCK, "&a&l" + claim.name, List.of(
                Ui.SEP,
                "  &f&l▶ &6主人: &f" + claim.ownerName,
                "  &f&l▶ &6范围: &f" + claim.sizeText(),
                "  &f&l▶ &6坐标: &f" + claim.minX + "~" + claim.maxX + " / " + claim.minY + "~"
                        + claim.maxY + " / " + claim.minZ + "~" + claim.maxZ,
                Ui.SEP)));
        Map<String, Boolean> flags = claim.flagMap();
        int slot = 28;
        for (Map.Entry<String, String> entry : ClaimService.flagNames().entrySet()) {
            boolean value = Boolean.TRUE.equals(flags.get(entry.getKey()));
            inventory.setItem(slot++, Ui.icon(value ? Material.LIME_DYE : Material.GRAY_DYE,
                    (value ? "&a" : "&c") + entry.getValue() + " &7[" + (value ? "开" : "关") + "]",
                    List.of(Ui.SEP, "  &f&l▶ &6点击切换", Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.NAME_TAG, "&a&l信任玩家", "点击输入玩家名字"));
        inventory.setItem(46, Ui.button(Material.ENDER_PEARL, "&b&l传送到领地", "走到领地中心"));
        inventory.setItem(47, Ui.button(Material.BARRIER, "&c&l删除领地", "不可恢复（shift 点击）"));
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回列表"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)
                || !holder.owner().equals("claim")) {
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
            case "LIST" -> handleList(player, holder, slot);
            case "TRUSTED" -> handleTrusted(player, slot);
            case "DETAIL" -> handleDetail(player, holder, slot, event.isShiftClick());
            default -> {
            }
        }
    }

    private void handleList(Player player, MenuHolder holder, int slot) {
        if (slot == 45) {
            claims.giveWand(player);
            return;
        }
        if (slot == 46) {
            plugin.prompts().ask(player, "&7输入领地名字（2~16 字）：", input -> {
                if (claims.create(player, input.trim())) {
                    openList(player);
                }
            });
            return;
        }
        if (slot == 47) {
            openTrusted(player);
            return;
        }
        if (slot == 48) {
            if (holder.page() > 0) {
                openList(player, holder.page() - 1);
            }
            return;
        }
        if (slot == 50) {
            openList(player, holder.page() + 1);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<Claim> mine = claims.claimsOf(player);
        int index = holder.page() * GRID.length + gridIndex(slot);
        if (index >= 0 && index < mine.size()) {
            openDetail(player, mine.get(index));
        }
    }

    private void handleTrusted(Player player, int slot) {
        if (slot == 48) {
            openList(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<Claim> trusted = claims.trustedClaims(player);
        int index = gridIndex(slot);
        if (index >= trusted.size()) {
            return;
        }
        Claim claim = trusted.get(index);
        plugin.teleports().teleport(player, claim.center(), "领地 " + claim.name);
    }

    private void handleDetail(Player player, MenuHolder holder, int slot, boolean shift) {
        Claim claim = claims.byId(holder.id());
        if (claim == null) {
            msg.send(player, "&c这块领地已经不在了。");
            openList(player);
            return;
        }
        if (slot >= 28 && slot <= 33) {
            List<String> keys = new ArrayList<>(ClaimService.flagNames().keySet());
            int index = slot - 28;
            if (index < keys.size()) {
                String key = keys.get(index);
                boolean current = claim.flag(key);
                claims.flag(player, claim.name, key, !current);
                openDetail(player, claim);
            }
            return;
        }
        switch (slot) {
            case 45 -> plugin.prompts().ask(player, "&7输入要信任的玩家名字：", input -> {
                claims.trust(player, claim.name, input.trim());
                openDetail(player, claim);
            });
            case 46 -> plugin.teleports().teleport(player, claim.center(), "领地 " + claim.name);
            case 47 -> {
                if (shift) {
                    claims.delete(player, claim.name);
                    openList(player);
                } else {
                    msg.send(player, "&c按住 Shift 再点一次才会删除领地。");
                }
            }
            case 48 -> openList(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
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
        if (event.getInventory().getHolder() instanceof MenuHolder holder && holder.owner().equals("claim")) {
            event.setCancelled(true);
        }
    }
}
