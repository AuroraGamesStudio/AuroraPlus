package com.aurora.studio.plus.web;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /web —— 查看网页后台状态、重载、重置登录密码。
 */
public final class WebCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;

    public WebCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.web.admin")) {
            sender.sendMessage("§c没有权限，需要 auroraplus.web.admin。");
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status": {
                WebServer web = plugin.webServer();
                if (web == null || !web.running()) {
                    sender.sendMessage("§7网页后台：§c未运行§7（检查 config.yml → web.enabled / web.port）。");
                    return true;
                }
                sender.sendMessage("§b网页后台：§a运行中 §7→ §f" + web.url());
                sender.sendMessage("§7登录密码：§f" + web.password() + " §8（config.yml → web.password）");
                sender.sendMessage("§7网页充值：" + (web.paymentsAvailable() ? "§a已接入 WebShopX-Payments"
                        : "§c未检测到 WebShopX-Payments"));
                return true;
            }
            case "reload": {
                WebServer web = plugin.webServer();
                if (web == null) {
                    sender.sendMessage("§c网页后台对象不存在。");
                    return true;
                }
                boolean started = web.reload();
                sender.sendMessage(started ? "§a网页后台已重载：" + web.url()
                        : "§c重载后未启动，请检查 config.yml → web 段。");
                return true;
            }
            case "password":
            case "reset-password": {
                WebServer web = plugin.webServer();
                if (web == null) {
                    sender.sendMessage("§c网页后台对象不存在。");
                    return true;
                }
                String fresh = web.resetPassword();
                sender.sendMessage("§a网页后台登录密码已重置为：§f" + fresh);
                sender.sendMessage("§7已写入 config.yml → web.password，旧登录会话全部失效。");
                return true;
            }
            case "help":
            default: {
                sender.sendMessage("§8§m                    ");
                sender.sendMessage("§b/web status §7- 查看网页后台地址与登录密码");
                sender.sendMessage("§b/web reload §7- 重载网页后台（改端口/开关后使用）");
                sender.sendMessage("§b/web password §7- 重置登录密码");
                sender.sendMessage("§8§m                    ");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : Arrays.asList("status", "reload", "password", "help")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    out.add(sub);
                }
            }
        }
        return out;
    }
}