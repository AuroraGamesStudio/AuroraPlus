package com.aurora.studio.plus.claim;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Claim;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** /claim：圈地（Residence 风格）。 */
public final class ClaimCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final ClaimService claims;
    private final Msg msg;

    public ClaimCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.claims = plugin.claims();
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.claim")) {
            msg.send(player, "&c你没有圈地权限。");
            return true;
        }
        if (args.length == 0) {
            plugin.claimGui().openList(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> help(player);
            case "wand", "tool", "木棍" -> claims.giveWand(player);
            case "create", "new", "创建" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/claim create <名字>");
                    return true;
                }
                claims.create(player, args[1]);
            }
            case "delete", "del", "remove", "删除" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/claim delete <名字>");
                    return true;
                }
                claims.delete(player, args[1]);
            }
            case "list", "列表" -> list(player);
            case "info", "信息" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/claim info <名字>");
                    return true;
                }
                Claim claim = claims.byName(args[1]);
                if (claim == null) {
                    msg.send(player, "&c找不到领地 &f" + args[1] + "。");
                    return true;
                }
                for (String line : claims.describe(claim).split("\n")) {
                    msg.raw(player, line);
                }
            }
            case "trust", "信任" -> {
                if (args.length < 3) {
                    msg.send(player, "&7用法：&f/claim trust <领地> <玩家>");
                    return true;
                }
                claims.trust(player, args[1], args[2]);
            }
            case "untrust", "取消信任" -> {
                if (args.length < 3) {
                    msg.send(player, "&7用法：&f/claim untrust <领地> <玩家>");
                    return true;
                }
                claims.untrust(player, args[1], args[2]);
            }
            case "flag", "旗帜" -> {
                if (args.length < 4) {
                    msg.send(player, "&7用法：&f/claim flag <领地> <pvp|explosion|fire|use|container|enter> <on|off>");
                    return true;
                }
                boolean value = args[3].equalsIgnoreCase("on") || args[3].equalsIgnoreCase("true")
                        || args[3].equalsIgnoreCase("开");
                claims.flag(player, args[1], args[2], value);
            }
            case "tp", "teleport", "传送" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/claim tp <名字>");
                    return true;
                }
                Claim claim = claims.byName(args[1]);
                if (claim == null) {
                    msg.send(player, "&c找不到领地 &f" + args[1] + "。");
                    return true;
                }
                if (!claims.isMember(claim, player) && !player.hasPermission("auroraplus.claim.admin")) {
                    msg.send(player, "&c你不被这块领地信任，无法传送。");
                    return true;
                }
                plugin.teleports().teleport(player, claim.center(), "领地 " + claim.name);
            }
            case "quota", "额度" -> msg.send(player, "&7圈地额度：&e" + claims.used(player) + " &7/ &e"
                    + claims.limit(player) + " &7方块。");
            default -> msg.send(player, "&c未知子命令，输入 &f/claim help");
        }
        return true;
    }

    private void help(Player player) {
        msg.raw(player, msg.head("圈地系统"));
        msg.raw(player, "&f/claim&7 - 打开领地界面");
        msg.raw(player, "&f/claim wand&7 - 领取圈地金铲子");
        msg.raw(player, "&7  左键方块 = 角1，右键方块 = 角2");
        msg.raw(player, "&f/claim create <名字>&7 - 创建领地（2~16 字）");
        msg.raw(player, "&f/claim delete <名字>&7 - 删除自己的领地");
        msg.raw(player, "&f/claim list&7 - 我的领地与额度");
        msg.raw(player, "&f/claim info <名字>&7 - 查看领地详情");
        msg.raw(player, "&f/claim trust <领地> <玩家>&7 - 信任某人建造/用容器");
        msg.raw(player, "&f/claim untrust <领地> <玩家>&7 - 取消信任");
        msg.raw(player, "&f/claim flag <领地> <旗帜> <on|off>&7 - 开关 pvp/爆炸/火焰/使用/容器/进入");
        msg.raw(player, "&f/claim tp <名字>&7 - 传送到自己或被信任的领地");
        msg.raw(player, "&7额度：&e" + claims.used(player) + "&7/&e" + claims.limit(player)
                + "&7 方块；默认每边至少 3 格，不能与他人领地重叠。");
    }

    private void list(Player player) {
        List<Claim> mine = claims.claimsOf(player);
        msg.raw(player, msg.head("我的领地 &7(" + mine.size() + ")"));
        if (mine.isEmpty()) {
            msg.raw(player, "&7还没有领地，&f/claim wand &7拿铲子选两个角再 &f/claim create <名字>。");
        }
        for (Claim claim : mine) {
            msg.raw(player, "  &f&l▶ &e" + claim.name + " &7- &f" + claim.sizeText() + " &7- &f"
                    + claim.world);
        }
        msg.raw(player, "&7额度：&e" + claims.used(player) + "&7/&e" + claims.limit(player) + "&7 方块");
        List<Claim> trusted = claims.trustedClaims(player);
        if (!trusted.isEmpty()) {
            msg.raw(player, msg.head("被信任的领地 &7(" + trusted.size() + ")"));
            for (Claim claim : trusted) {
                msg.raw(player, "  &f&l▶ &e" + claim.name + " &7（主人 " + claim.ownerName + "）");
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (!(sender instanceof Player player)) {
            return options;
        }
        if (args.length == 1) {
            for (String sub : Arrays.asList("help", "wand", "create", "delete", "list", "info", "trust", "untrust",
                    "flag", "tp", "quota")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(sub);
                }
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (Arrays.asList("delete", "info", "trust", "untrust", "flag", "tp").contains(sub)) {
                for (Claim claim : claims.claimsOf(player)) {
                    if (claim.name.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        options.add(claim.name);
                    }
                }
            }
        } else if (args.length == 3 && Arrays.asList("trust", "untrust").contains(args[0].toLowerCase(Locale.ROOT))) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) {
                    options.add(online.getName());
                }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("flag")) {
            options.addAll(ClaimService.flagNames().keySet());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("flag")) {
            options.addAll(Arrays.asList("on", "off"));
        }
        return options;
    }
}
