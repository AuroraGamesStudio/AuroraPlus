package com.aurora.studio.plus.command;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 插件主命令 /ap：查看状态、重载配置、触发备份、查看开关。
 * 别名 /auroraplus。
 */
public final class ApCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;

    public ApCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof org.bukkit.entity.Player player) {
                plugin.menuGui().openHub(player);
            } else {
                help(sender);
            }
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                if (!allowed(sender)) {
                    return true;
                }
                plugin.reloadAll();
                sender.sendMessage(ChatColor.AQUA + "[AuroraPlus] 配置已重载（公告/计分板/备份间隔需重启才生效）。");
            }
            case "status", "info" -> status(sender);
            case "backup" -> {
                if (!allowed(sender)) {
                    return true;
                }
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "backup");
                sender.sendMessage(ChatColor.AQUA + "[AuroraPlus] 已触发备份，完成后会在聊天/控制台输出文件名。");
            }
            case "features" -> features(sender);
            case "help", "?" -> help(sender);
            default -> help(sender);
        }
        return true;
    }

    private boolean allowed(CommandSender sender) {
        if (sender.isOp() || sender.hasPermission("auroraplus.admin")) {
            return true;
        }
        sender.sendMessage(ChatColor.RED + "没有权限，需要 auroraplus.admin。");
        return false;
    }

    private void help(CommandSender sender) {
        sender.sendMessage(ChatColor.AQUA + "AuroraPlus " + ChatColor.WHITE + plugin.getDescription().getVersion());
        sender.sendMessage(ChatColor.GRAY + "/ap status    " + ChatColor.WHITE + "运行状态、存储方式、在线人数");
        sender.sendMessage(ChatColor.GRAY + "/ap features  " + ChatColor.WHITE + "所有功能开关");
        sender.sendMessage(ChatColor.GRAY + "/ap reload    " + ChatColor.WHITE + "重载配置（部分模块需重启）");
        sender.sendMessage(ChatColor.GRAY + "/ap backup    " + ChatColor.WHITE + "立即备份世界与插件数据");
        sender.sendMessage(ChatColor.GRAY + "玩家入口：" + ChatColor.WHITE
                + "/daily /mail /kit /achievements /warps /baltop /rules /sell");
        sender.sendMessage(ChatColor.GRAY + "管理工具：" + ChatColor.WHITE
                + "/mute /warn /kick /reports /eclog /clearlag /aptps /broadcast /history");
    }

    private void status(CommandSender sender) {
        sender.sendMessage(ChatColor.AQUA + "=== AuroraPlus 状态 ===");
        sender.sendMessage(ChatColor.GRAY + "版本：" + ChatColor.WHITE + plugin.getDescription().getVersion());
        sender.sendMessage(ChatColor.GRAY + "存储：" + ChatColor.WHITE + plugin.db().dialect());
        sender.sendMessage(ChatColor.GRAY + "在线：" + ChatColor.WHITE + Bukkit.getOnlinePlayers().size()
                + "/" + Bukkit.getMaxPlayers());
        sender.sendMessage(ChatColor.GRAY + "经济：" + ChatColor.WHITE + plugin.economy().name());
        sender.sendMessage(ChatColor.GRAY + "维护模式：" + ChatColor.WHITE
                + (plugin.getConfig().getBoolean("ops.maintenance.enabled", false) ? "开启" : "关闭"));

    }

    private void features(CommandSender sender) {
        sender.sendMessage(ChatColor.AQUA + "=== 功能开关 ===");
        sender.sendMessage(line("市场", plugin.features().market()) + "  " + line("拍卖", plugin.features().auction())
                + "  " + line("股市", plugin.features().stock()));
        sender.sendMessage(line("银行", plugin.features().bank()) + "  " + line("贷款", plugin.features().loan())
                + "  " + line("彩票", plugin.features().lottery()));
        sender.sendMessage(line("好友", plugin.features().friend()) + "  " + line("组队", plugin.features().party())
                + "  " + line("领地", plugin.features().claim()));
        sender.sendMessage(line("传送", plugin.features().teleport()) + "  " + line("公会", plugin.features().guild())
                + "  " + line("成就", plugin.features().achievements()));
        sender.sendMessage(line("运维", plugin.features().ops()) + "  " + line("辅助", plugin.features().auxiliary())
                + "  " + line("玩家工具", plugin.features().playerExtras()));
    }

    private static String line(String name, boolean enabled) {
        return ChatColor.GRAY + name + (enabled ? ChatColor.GREEN + " ✓" : ChatColor.RED + " ✘");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1) {
            return new ArrayList<>();
        }
        List<String> options = new ArrayList<>();
        for (String option : new String[]{"status", "features", "reload", "backup", "help"}) {
            if (option.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                options.add(option);
            }
        }
        return options;
    }
}
