package com.aurora.studio.plus.residence;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 领地图形界面：列表 → 管理 → 旗标 / 成员 / 权限 / 子区域。
 */
public final class ResGui implements Listener {

    private final AuroraPlusPlugin plugin;
    private final ResService res;
    private final Msg msg;

    public ResGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.res = plugin.residence();
        this.msg = plugin.msg();
    }

    // ==================================================================
    //  列表
    // ==================================================================
    public void openList(Player player) {
        MenuHolder holder = new MenuHolder("res", "LIST");
        Inventory inventory = Ui.chest(holder, 54, "&8我的领地");
        Ui.frame(inventory);
        List<ResZone> zones = res.ownedBy(player.getUniqueId());
        int slot = 10;
        for (ResZone zone : zones) {
            if (slot > 16 && slot < 19) {
                slot = 19;
            }
            if (slot > 25 && slot < 28) {
                slot = 28;
            }
            if (slot > 34) {
                break;
            }
            inventory.setItem(slot++, Ui.icon(Material.GRASS_BLOCK, "&a&l" + zone.name, List.of(
                    Ui.SEP,
                    "  &f&l▶ &6范围: &f" + zone.bounds(),
                    "  &f&l▶ &6体积: &f" + zone.volume() + " 格",
                    "  &f&l▶ &6成员: &f" + zone.members.size() + " 人",
                    "  &f&l▶ &7点击进入管理",
                    Ui.SEP)));
        }
        if (zones.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.BARRIER, "&7还没有领地", "&7先 /res select 拿木锄圈地"));
        }
        inventory.setItem(4, Ui.icon(Material.MAP, "&b&l领地总览", List.of(
                Ui.SEP,
                "  &f&l▶ &6拥有: &f" + zones.size() + " 块",
                "  &f&l▶ &6已用: &f" + res.usedArea(player.getUniqueId()) + " &7/ " + res.limit(player) + " 格",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.EMERALD, "&a&l创建领地", "点击后输入领地名字", "没选地会提示先用木锄圈地"));
        inventory.setItem(48, Ui.button(Material.WOODEN_HOE, "&a&l拿木锄圈地", "左键一个角、右键另一个角"));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    //  管理主页
    // ==================================================================
    public void openManage(Player player, String name) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + name + "&c。");
            return;
        }
        MenuHolder holder = new MenuHolder("res", "MANAGE:" + name);
        Inventory inventory = Ui.chest(holder, 54, "&8管理 &7- &a" + zone.name);
        Ui.frame(inventory);
        inventory.setItem(4, Ui.icon(Material.GRASS_BLOCK, "&a&l" + zone.name, List.of(
                Ui.SEP,
                "  &f&l▶ &6主人: &f" + zone.ownerName,
                "  &f&l▶ &6范围: &f" + zone.bounds(),
                "  &f&l▶ &6体积: &f" + zone.volume() + " 格",
                "  &f&l▶ &6成员: &f" + zone.members.size() + " 人",
                "  &f&l▶ &6子区域: &f" + res.childrenOf(zone.name).size() + " 个",
                Ui.SEP)));
        inventory.setItem(19, Ui.button(Material.ENDER_PEARL, "&b&l传送过去", "&7跳到这块领地"));
        inventory.setItem(20, Ui.button(Material.COMPASS, "&a&l设置传送点", "&7把当前位置设成落脚点"));
        inventory.setItem(21, Ui.button(Material.PLAYER_HEAD, "&e&l成员管理", "&7加人 / 踢人"));
        inventory.setItem(22, Ui.button(Material.WHITE_BANNER, "&6&l旗标设置", "&7PvP、爆炸、刷怪、火…"));
        inventory.setItem(23, Ui.button(Material.NETHER_STAR, "&d&l权限设置", "&7build / destroy / use / container…"));
        inventory.setItem(24, Ui.button(Material.STRUCTURE_VOID, "&5&l子区域", "&7划一小块单独管"));
        inventory.setItem(25, Ui.button(Material.GOLD_INGOT, "&6&l出售领地",
                zone.forSale ? "&7当前挂牌价: &6" + plugin.economy().format(zone.price) : "&7还没挂牌"));
        inventory.setItem(30, Ui.button(Material.ENDER_CHEST, "&b&l领地列表", "&7回到我的领地"));
        inventory.setItem(31, Ui.button(Material.BARRIER, "&c&l删除领地", "&7点了要再确认一次"));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    //  旗标
    // ==================================================================
    private static final List<String> GUI_FLAGS = List.of(
            "pvp", "damage", "mob-spawning", "mob-griefing", "explosion", "tnt",
            "fire", "ignite", "flow", "piston", "trample", "use", "build", "destroy",
            "animalkilling", "mobkilling", "shear", "leash", "itemdrop", "pickup");

    public void openFlags(Player player, String name, int page) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        int perPage = 21;
        int maxPage = Math.max(0, (GUI_FLAGS.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("res", "FLAGS:" + name + ":" + current);
        Inventory inventory = Ui.chest(holder, 54, "&8旗标 &7- &a" + zone.name);
        Ui.frame(inventory);
        int slot = 10;
        for (int i = current * perPage; i < Math.min(GUI_FLAGS.size(), (current + 1) * perPage); i++) {
            String flag = GUI_FLAGS.get(i);
            boolean value = zone.flag(flag);
            String label = ResService.FLAGS.getOrDefault(flag, flag);
            Material material = value ? Material.LIME_DYE : Material.GRAY_DYE;
            if (slot % 9 == 8 || slot % 9 == 0) {
                slot++;
            }
            inventory.setItem(slot++, Ui.icon(material, (value ? "&a&l" : "&7&l") + flag, List.of(
                    Ui.SEP,
                    "  &f&l▶ &6作用: &f" + label,
                    "  &f&l▶ &6状态: " + (value ? "&a允许" : "&c禁止"),
                    "  &f&l▶ &7点击切换",
                    Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "第 " + current + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "第 " + (current + 2) + " 页"));
        inventory.setItem(48, Ui.button(Material.SLIME_BALL, "&a&l全部允许", "把所有旗标打开"));
        inventory.setItem(49, Ui.button(Material.BARRIER, "&c&l全部禁止", "把所有旗标关掉"));
        inventory.setItem(53, Ui.button(Material.ARROW, "&7&l返回领地", "回到管理界面"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    //  成员
    // ==================================================================
    public void openMembers(Player player, String name) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        MenuHolder holder = new MenuHolder("res", "MEMBERS:" + name);
        Inventory inventory = Ui.chest(holder, 54, "&8成员 &7- &a" + zone.name);
        Ui.frame(inventory);
        int slot = 10;
        for (Map.Entry<java.util.UUID, String> entry : zone.members.entrySet()) {
            if (slot > 25) {
                break;
            }
            OfflinePlayer offline = Bukkit.getOfflinePlayer(entry.getKey());
            String display = offline.getName() == null ? entry.getKey().toString().substring(0, 8) : offline.getName();
            inventory.setItem(slot++, Ui.head(offline, "&e&l" + display, List.of(
                    Ui.SEP,
                    "  &f&l▶ &6身份: &f" + entry.getValue(),
                    "  &f&l▶ &7点一下把他移出领地",
                    Ui.SEP)));
        }
        inventory.setItem(4, Ui.icon(Material.PLAYER_HEAD, "&b&l成员", List.of(
                Ui.SEP,
                "  &f&l▶ &6人数: &f" + zone.members.size(),
                "  &f&l▶ &7加人用 &f/res add " + zone.name + " <玩家>",
                Ui.SEP)));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回管理", "回到领地管理"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    //  权限
    // ==================================================================
    public void openPerms(Player player, String name) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        MenuHolder holder = new MenuHolder("res", "PERMS:" + name);
        Inventory inventory = Ui.chest(holder, 54, "&8权限 &7- &a" + zone.name);
        Ui.frame(inventory);
        int slot = 10;
        for (String permission : ResService.PERMISSIONS) {
            boolean allowed = groupDefault(zone, permission);
            inventory.setItem(slot++, Ui.icon(allowed ? Material.LIME_DYE : Material.RED_DYE,
                    "&f&l" + permission, List.of(
                            Ui.SEP,
                            "  &f&l▶ &6成员默认: " + (allowed ? "&a允许" : "&c禁止"),
                            "  &f&l▶ &7点击切换（相当于 /res gset " + zone.name + " MEMBER " + permission + "）",
                            Ui.SEP)));
        }
        inventory.setItem(4, Ui.icon(Material.WRITABLE_BOOK, "&b&l权限说明", List.of(
                Ui.SEP,
                "  &f&l▶ &6build &7放方块",
                "  &f&l▶ &6destroy &7破坏方块",
                "  &f&l▶ &6use &7按钮/门/拉杆",
                "  &f&l▶ &6container &7开箱子",
                "  &f&l▶ &6enter &7进入",
                "  &f&l▶ &6move &7移动",
                "  &f&l▶ &6tp &7传送进来",
                "  &f&l▶ &6anchor &7设置落脚点",
                Ui.SEP)));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回管理", "回到领地管理"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    //  点击
    // ==================================================================
    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!holder.owner().equals("res")) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String view = holder.view();
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        String viewName = view.contains(":") ? view.split(":")[1] : "";
        if (slot == 53) {
            // 旗标 / 成员 / 权限界面的 53 是"返回上一级"，不是关闭
            if (view.startsWith("FLAGS") || view.startsWith("MEMBERS") || view.startsWith("PERMS")) {
                if (!viewName.isEmpty()) {
                    openManage(player, viewName);
                    return;
                }
            }
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            if (view.equals("LIST")) {
                player.closeInventory();
                plugin.menuGui().openHub(player);
            } else if (view.startsWith("FLAGS") || view.startsWith("MEMBERS") || view.startsWith("PERMS")) {
                if (!viewName.isEmpty()) {
                    openManage(player, viewName);
                    return;
                }
                openList(player);
            } else {
                openList(player);
            }
            return;
        }
        if (view.equals("LIST")) {
            handleList(player, slot);
            return;
        }
        String[] parts = view.split(":");
        String kind = parts[0];
        String name = parts.length > 1 ? parts[1] : "";
        switch (kind) {
            case "MANAGE" -> handleManage(player, name, slot);
            case "FLAGS" -> handleFlags(player, name, slot, parts.length > 2 ? parseInt(parts[2]) : 0);
            case "MEMBERS" -> handleMembers(player, name, slot);
            case "PERMS" -> handlePerms(player, name, slot);
            default -> { }
        }
    }

    private boolean groupDefault(ResZone zone, String permission) {
        Map<String, Boolean> group = zone.perms.get("MEMBER");
        if (group != null && group.containsKey(permission)) {
            return Boolean.TRUE.equals(group.get(permission));
        }
        return ResZone.defaultPermission("MEMBER", permission);
    }

    private void handlePerms(Player player, String name, int slot) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        int index = slot - 10;
        if (index < 0 || index >= ResService.PERMISSIONS.size()) {
            return;
        }
        String permission = ResService.PERMISSIONS.get(index);
        boolean value = !groupDefault(zone, permission);
        zone.perms.computeIfAbsent("MEMBER", key -> new java.util.LinkedHashMap<>()).put(permission, value);
        res.store().save();
        msg.send(player, "&a成员默认 &f" + permission + " &a→ " + (value ? "&a允许" : "&c禁止"));
        openPerms(player, name);
    }

    private int parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private void handleList(Player player, int slot) {
        if (slot == 45) {
            Location[] selection = res.selection(player);
            if (selection == null || selection.length < 2 || selection[0] == null || selection[1] == null) {
                player.closeInventory();
                msg.send(player, "&c还没有选区：先用 &f/res select &c或点下面的木锄选两个角。");
                return;
            }
            plugin.prompts().ask(player, "&7输入领地名字（2~20 位字母/数字/下划线）：", input -> {
                if (res.create(player, input.trim()) != null) {
                    openList(player);
                }
            });
            return;
        }
        if (slot == 48) {
            player.closeInventory();
            res.giveWand(player);
            return;
        }
        List<ResZone> zones = res.ownedBy(player.getUniqueId());
        int index = 0;
        for (int probe = 10; probe <= 34; probe++) {
            if (probe > 16 && probe < 19) {
                continue;
            }
            if (probe > 25 && probe < 28) {
                continue;
            }
            if (probe == slot) {
                if (index < zones.size()) {
                    player.closeInventory();
                    openManage(player, zones.get(index).name);
                }
                return;
            }
            index++;
        }
    }

    private void handleManage(Player player, String name, int slot) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        switch (slot) {
            case 19 -> {
                player.closeInventory();
                res.teleport(player, name);
            }
            case 20 -> {
                res.setTeleport(player, name);
                player.closeInventory();
            }
            case 21 -> openMembers(player, name);
            case 22 -> openFlags(player, name, 0);
            case 23 -> openPerms(player, name);
            case 24 -> {
                plugin.prompts().ask(player, "&7先在木锄圈好的小地上输入子区域名字（2~20 位）：", input -> {
                    if (res.create(player, input.trim(), name) != null) {
                        openManage(player, name);
                    }
                });
            }
            case 25 -> {
                plugin.prompts().askAmount(player, "&7输入挂牌价格（0 = 取消挂牌）：", amount -> {
                    double price = amount == null ? 0.0D : amount;
                    res.setSale(player, name, price);
                    openManage(player, name);
                });
            }
            case 30 -> openList(player);
            case 31 -> {
                player.closeInventory();
                res.remove(player, name);
            }
            default -> { }
        }
    }

    private void handleFlags(Player player, String name, int slot, int page) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        if (slot == 45) {
            openFlags(player, name, Math.max(0, page - 1));
            return;
        }
        if (slot == 50) {
            openFlags(player, name, page + 1);
            return;
        }
        if (slot == 48 || slot == 49) {
            boolean value = slot == 48;
            for (String flag : GUI_FLAGS) {
                zone.flags.put(flag, value);
            }
            res.store().save();
            msg.send(player, value ? "&a已把常用旗标全部设为允许。" : "&7已把常用旗标全部设为禁止。");
            openFlags(player, name, page);
            return;
        }
        int perPage = 21;
        int index = -1;
        int cursor = 10;
        for (int i = page * perPage; i < Math.min(GUI_FLAGS.size(), (page + 1) * perPage); i++) {
            if (cursor % 9 == 8 || cursor % 9 == 0) {
                cursor++;
            }
            if (cursor == slot) {
                index = i;
                break;
            }
            cursor++;
        }
        if (index < 0) {
            return;
        }
        String flag = GUI_FLAGS.get(index);
        boolean next = !zone.flag(flag);
        zone.flags.put(flag, next);
        res.store().save();
        openFlags(player, name, page);
    }

    private void handleMembers(Player player, String name, int slot) {
        ResZone zone = res.store().get(name);
        if (zone == null) {
            return;
        }
        if (slot < 10 || slot > 25) {
            return;
        }
        List<java.util.UUID> list = new ArrayList<>(zone.members.keySet());
        int index = slot - 10;
        if (index >= list.size()) {
            return;
        }
        java.util.UUID target = list.get(index);
        if (target.equals(zone.owner)) {
            msg.send(player, "&c不能移除领地主人。");
            return;
        }
        zone.members.remove(target);
        res.store().save();
        msg.send(player, "&a已移出成员。");
        openMembers(player, name);
    }
}