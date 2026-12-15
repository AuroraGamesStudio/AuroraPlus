package com.aurora.studio.plus.social;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /msg 与 /reply 共用一个执行器，构造时指定是否为回复模式。 */
public final class ChatCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final ChatService service;
    private final Msg msg;
    private final boolean replyMode;

    public ChatCommand(AuroraPlusPlugin plugin, boolean replyMode) {
        this.plugin = plugin;
        this.service = plugin.chat();
        this.msg = plugin.msg();
        this.replyMode = replyMode;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.msg")) {
            msg.send(player, "&c你没有私聊权限。");
            return true;
        }
        if (args.length == 0) {
            msg.send(player, replyMode ? "&7用法：&f/reply <消息>" : "&7用法：&f/msg <玩家> <消息>");
            return true;
        }
        if (replyMode) {
            service.reply(player, String.join(" ", args));
        } else {
            if (args.length < 2) {
                msg.send(player, "&7用法：&f/msg <玩家> <消息>");
                return true;
            }
            String target = args[0];
            String message = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
            service.send(player, target, message);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (!replyMode && args.length == 1) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(online.getName());
                }
            }
        }
        return options;
    }
}
