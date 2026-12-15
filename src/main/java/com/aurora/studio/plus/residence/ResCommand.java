package com.aurora.studio.plus.residence;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /res 全家族命令，尽量对齐 Residence 的用法：
 * create / remove / info / list / tp / set / pset / gset / flag / add / remove /
 * subzone / rename / resize / sale / buy / limits / market / gui / help。
 */
public final class ResCommand implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final ResService res;
    private final Msg msg;

    public ResCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.res = plugin.residence();
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            help(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help", "?" -> { help(sender); return true; }
            case "flags", "flaglist" -> { flagList(sender, args); return true; }
            case "market", "市场" -> { market(sender, args); return true; }
            case "buy", "购买" -> { buy(sender, args); return true; }
            case "admin" -> { admin(sender, args); return true; }
            case "version", "ver" -> {
                msg.send(sender, "&b极光Plus 领地系统 &7v1.9.0 &8| &7风格对齐 Residence");
                return true;
            }
            default -> { }
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用这个命令。");
            return true;
        }
        switch (sub) {
            case "select", "sel", "选择" -> select(player, args);
            case "wand", "tool", "木锄" -> res.giveWand(player);
            case "create", "new", "创建" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/res create <名字>");
                    return true;
                }
                res.create(player, args[1], null);
            }
            case "remove", "delete", "del", "删除" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/res remove <名字>");
                    return true;
                }
                res.remove(player, args[1]);
            }
            case "info", "信息" -> info(player, args);
            case "list", "列表" -> list(player, args);
            case "tp", "teleport", "传送" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/res tp <名字>");
                    return true;
                }
                res.teleport(player, args[1]);
            }
            case "set" -> set(player, args);
            case "pset" -> pset(player, args);
            case "gset" -> gset(player, args);
            case "flag", "旗标" -> flag(player, args);
            case "add", "trust", "加成员" -> add(player, args);
            case "kick", "untrust", "移除成员" -> kick(player, args);
            case "subzone", "sub", "子区域" -> subzone(player, args);
            case "rename", "改名" -> rename(player, args);
            case "resize", "扩容" -> resize(player, args);
            case "sale", "sell", "出售" -> sale(player, args);
            case "limits", "limit", "额度" -> limits(player);
            case "gui", "menu", "界面" -> plugin.resGui().openList(player);
            default -> help(sender);
        }
        return true;
    }

    // ==================================================================
    private void help(CommandSender sender) {
        msg.lines(sender,
                "&8&l▬▬▬ &b领地系统 &8&l▬▬▬",
                "  &f&l▶ &6/res select &7- 拿木锄选地（左键一个角、右键另一个角）",
                "  &f&l▶ &6/res create &f<名字> &7- 创建领地",
                "  &f&l▶ &6/res remove &f<名字> &7- 删除领地",
                "  &f&l▶ &6/res info &f[名字] &7- 看领地信息",
                "  &f&l▶ &6/res list &f[玩家] &7- 看领地列表",
                "  &f&l▶ &6/res tp &f<名字> &7- 传送到领地",
                "  &f&l▶ &6/res set &f<名字> tp &7- 把当前位置设成传送点",
                "  &f&l▶ &6/res pset &f<名字> <玩家|组> <权限> [true|false]",
                "  &f&l▶ &6/res flag &f<名字> <旗标> [true|false]",
                "  &f&l▶ &6/res add &f<名字> <玩家> [admin] &7- 加成员",
                "  &f&l▶ &6/res kick &f<名字> <玩家> &7- 踢成员",
                "  &f&l▶ &6/res subzone create &f<父领地> <名字> &7- 划子区域",
                "  &f&l▶ &6/res sale &f<名字> <价格> &7- 挂到市场",
                "  &f&l▶ &6/res gui &7- 图形化管理界面",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void select(Player player, String[] args) {
        res.giveWand(player);
        if (args.length >= 2) {
            int radius;
            try {
                radius = Math.max(1, Math.min(64, Integer.parseInt(args[1])));
            } catch (NumberFormatException exception) {
                radius = 8;
            }
            Location center = player.getLocation();
            res.setPoint(player, center.clone().add(radius, radius, radius), 0);
            res.setPoint(player, center.clone().add(-radius, -radius, -radius), 1);
        }
    }

    private void info(Player player, String[] args) {
        ResZone zone = args.length >= 2 ? res.store().get(args[1]) : res.at(player.getLocation());
        if (zone == null) {
            msg.send(player, "&7脚下没有领地，用法 &f/res info <名字>");
            return;
        }
        List<ResZone> children = res.childrenOf(zone.name);
        long days = zone.expireAt <= 0 ? -1 : Math.max(0, (zone.expireAt - System.currentTimeMillis()) / 86400000L);
        msg.lines(player,
                "&8&l▬▬▬ &b" + zone.name + " &8&l▬▬▬",
                "  &f&l▶ &6主人: &f" + zone.ownerName,
                "  &f&l▶ &6范围: &f" + zone.bounds(),
                "  &f&l▶ &6体积: &f" + zone.volume() + " &6格",
                "  &f&l▶ &6成员: &f" + zone.members.size() + " 人"
                        + (children.isEmpty() ? "" : " &6子区域: &f" + children.size() + " 个"),
                "  &f&l▶ &6出租: &f" + (zone.forSale ? plugin.economy().format(zone.price) : "未出售"),
                "  &f&l▶ &6到期: &f" + (days < 0 ? "永久" : days + " 天后"),
                "  &f&l▶ &7/res gui " + zone.name + " &7打开图形管理",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void list(Player player, String[] args) {
        List<ResZone> zones;
        String title;
        if (args.length >= 2) {
            org.bukkit.OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            zones = res.ownedBy(target.getUniqueId());
            title = args[1];
        } else {
            zones = res.ownedBy(player.getUniqueId());
            title = player.getName();
        }
        msg.send(player, "&8&l▬▬▬ &b" + title + " 的领地（" + zones.size() + "） &8&l▬▬▬");
        if (zones.isEmpty()) {
            msg.send(player, "&7还没有领地，用 &f/res create <名字> &7创建。");
            return;
        }
        for (ResZone zone : zones) {
            msg.send(player, "  &f▶ &e" + zone.name + " &7- &f" + zone.volume() + " 格 &7· "
                    + zone.world + " &8[" + zone.minX + "," + zone.minZ + "]");
        }
        msg.send(player, "&7额度：&f" + res.usedArea(player.getUniqueId()) + " &7/ &f"
                + res.limit(player) + " &7格");
    }

    private void set(Player player, String[] args) {
        if (args.length < 3) {
            msg.send(player, "&7用法：&f/res set <名字> tp");
            return;
        }
        if (args[2].equalsIgnoreCase("tp")) {
            res.setTeleport(player, args[1]);
        } else {
            msg.send(player, "&7只支持 &f/res set <名字> tp");
        }
    }

    private void pset(Player player, String[] args) {
        if (args.length < 4) {
            msg.send(player, "&7用法：&f/res pset <名字> <玩家|owner|admin|member|default> <权限> [true|false]");
            msg.send(player, "&7权限：&f" + String.join(", ", ResService.PERMISSIONS));
            return;
        }
        Boolean value = args.length >= 5 ? parseBool(args[4]) : Boolean.TRUE;
        res.setPermission(player, args[1], args[2], args[3], value);
    }

    private void gset(Player player, String[] args) {
        if (args.length < 4) {
            msg.send(player, "&7用法：&f/res gset <名字> <owner|admin|member|default> <权限> [true|false]");
            return;
        }
        Boolean value = args.length >= 5 ? parseBool(args[4]) : Boolean.TRUE;
        res.setPermission(player, args[1], args[2], args[3], value);
    }

    private Boolean parseBool(String text) {
        String value = text.toLowerCase(Locale.ROOT);
        if (value.equals("true") || value.equals("yes") || value.equals("on") || value.equals("1") || value.equals("开")) {
            return Boolean.TRUE;
        }
        if (value.equals("false") || value.equals("no") || value.equals("off") || value.equals("0") || value.equals("关")) {
            return Boolean.FALSE;
        }
        return Boolean.TRUE;
    }

    private void flag(Player player, String[] args) {
        if (args.length < 3) {
            msg.send(player, "&7用法：&f/res flag <名字> <旗标> [true|false]");
            msg.send(player, "&7用 &f/res flags &7查看所有旗标");
            return;
        }
        Boolean value = args.length >= 4 ? parseBool(args[3]) : null;
        if (value == null) {
            ResZone zone = res.store().get(args[1]);
            if (zone != null) {
                Boolean current = zone.flags.get(args[2].toLowerCase(Locale.ROOT));
                msg.send(player, "&7旗标 &f" + args[2] + " &7当前：&f"
                        + (current == null ? "默认" : current));
            }
            return;
        }
        res.setFlag(player, args[1], args[2], value);
    }

    private void flagList(CommandSender sender, String[] args) {
        msg.send(sender, "&8&l▬▬▬ &b可用旗标 &8&l▬▬▬");
        StringBuilder builder = new StringBuilder();
        int count = 0;
        for (Map.Entry<String, String> entry : ResService.FLAGS.entrySet()) {
            builder.append("&f").append(entry.getKey()).append("&7(").append(entry.getValue()).append(")  ");
            if (++count % 2 == 0) {
                msg.send(sender, "  " + builder);
                builder.setLength(0);
            }
        }
        if (builder.length() > 0) {
            msg.send(sender, "  " + builder);
        }
    }

    private void add(Player player, String[] args) {
        if (args.length < 3) {
            msg.send(player, "&7用法：&f/res add <名字> <玩家> [admin|member]");
            return;
        }
        res.addMember(player, args[1], args[2], args.length >= 4 ? args[3] : "member");
    }

    private void kick(Player player, String[] args) {
        if (args.length < 3) {
            msg.send(player, "&7用法：&f/res kick <名字> <玩家>");
            return;
        }
        res.removeMember(player, args[1], args[2]);
    }

    private void subzone(Player player, String[] args) {
        if (args.length >= 4 && args[1].equalsIgnoreCase("create")) {
            res.create(player, args[3], args[2]);
            return;
        }
        msg.lines(player,
                "&8&l▬▬▬ &b子区域 &8&l▬▬▬",
                "  &f&l1. &7先拿木锄（&f/res wand&7）圈出子区域的两个角",
                "  &f&l2. &7输入 &f/res subzone create <父领地> <子区域名>",
                "  &f&l3. &7子区域自动继承父领地的权限设置",
                "  &f&l▶ &7例：&f/res subzone create home shop",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void rename(Player player, String[] args) {
        if (args.length < 3) {
            msg.send(player, "&7用法：&f/res rename <旧名字> <新名字>");
            return;
        }
        ResZone zone = res.store().get(args[1]);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + args[1] + "&c。");
            return;
        }
        if (!zone.owner.equals(player.getUniqueId()) && !player.hasPermission("auroraplus.residence.admin")) {
            msg.send(player, "&c这不是你的领地。");
            return;
        }
        String newName = args[2].toLowerCase(Locale.ROOT);
        if (res.store().get(newName) != null) {
            msg.send(player, "&c已经有叫 &f" + newName + " &c的领地了。");
            return;
        }
        String oldName = zone.name;
        res.store().remove(oldName);
        zone.name = args[2];
        res.store().put(zone);
        msg.send(player, "&a已把 &f" + oldName + " &a改名成 &f" + args[2] + "&a。");
    }

    private void resize(Player player, String[] args) {
        if (args.length < 4) {
            msg.send(player, "&7用法：&f/res resize <名字> <north|south|east|west|up|down> <格数>");
            return;
        }
        ResZone zone = res.store().get(args[1]);
        if (zone == null) {
            msg.send(player, "&c找不到领地 &f" + args[1] + "&c。");
            return;
        }
        if (!zone.owner.equals(player.getUniqueId()) && !player.hasPermission("auroraplus.residence.admin")) {
            msg.send(player, "&c这不是你的领地。");
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
        } catch (NumberFormatException exception) {
            msg.send(player, "&c格数要填数字。");
            return;
        }
        switch (args[2].toLowerCase(Locale.ROOT)) {
            case "north" -> zone.minZ -= amount;
            case "south" -> zone.maxZ += amount;
            case "east" -> zone.maxX += amount;
            case "west" -> zone.minX -= amount;
            case "up" -> zone.maxY += amount;
            case "down" -> zone.minY -= amount;
            default -> {
                msg.send(player, "&7方向只能填 north/south/east/west/up/down。");
                return;
            }
        }
        res.store().put(zone);
        msg.send(player, "&a已调整 &f" + zone.name + " &a，现在是 &f" + zone.volume() + " &a格。");
    }

    private void sale(Player player, String[] args) {
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/res sale <名字> <价格> &7（价格 0 = 取消出售）");
            return;
        }
        double price = 0;
        if (args.length >= 3) {
            try {
                price = Double.parseDouble(args[2]);
            } catch (NumberFormatException exception) {
                price = 0;
            }
        }
        res.setSale(player, args[1], price);
    }

    private void buy(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以买地。");
            return;
        }
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/res buy <名字>");
            return;
        }
        res.buy(player, args[1]);
    }

    private void market(CommandSender sender, String[] args) {
        List<ResZone> list = new ArrayList<>();
        for (ResZone zone : res.store().all()) {
            if (zone.forSale) {
                list.add(zone);
            }
        }
        msg.send(sender, "&8&l▬▬▬ &b领地市场 &8&l▬▬▬ &7共 " + list.size() + " 块");
        if (list.isEmpty()) {
            msg.send(sender, "&7现在没有人在卖地。");
            return;
        }
        for (ResZone zone : list) {
            msg.send(sender, "  &f▶ &e" + zone.name + " &7- &6" + plugin.economy().format(zone.price)
                    + " &7· " + zone.volume() + " 格 · 主人 " + zone.ownerName);
        }
        msg.send(sender, "&7用 &f/res buy <名字> &7买下来。");
    }

    private void limits(Player player) {
        msg.lines(player,
                "&8&l▬▬▬ &b圈地额度 &8&l▬▬▬",
                "  &f&l▶ &6已用面积: &f" + res.usedArea(player.getUniqueId()) + " &7/ &f" + res.limit(player) + " 格",
                "  &f&l▶ &6领地数量: &f" + res.ownedCount(player.getUniqueId()) + " &7/ &f" + res.countLimit(player),
                "  &f&l▶ &7(权限 auroraplus.residence.large / huge / vip 可以扩容)",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.residence.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (args.length >= 3 && args[1].equalsIgnoreCase("remove")) {
            ResZone zone = res.store().get(args[2]);
            if (zone == null) {
                msg.send(sender, "&c找不到领地 &f" + args[2] + "&c。");
                return;
            }
            res.store().remove(zone.name);
            msg.send(sender, "&a已强制删除领地 &f" + zone.name + "&a。");
            return;
        }
        msg.lines(sender,
                "&8&l▬▬▬ &b领地管理 &8&l▬▬▬",
                "  &f&l▶ &6/res admin remove <名字> &7- 强制删地",
                "  &f&l▶ &7全部领地数量：&f" + res.store().size(),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }
}