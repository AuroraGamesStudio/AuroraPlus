package com.aurora.studio.plus.util;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 通用命令补全兜底：为没有专属 TabCompleter 的命令提供在线玩家名补全，
 * 并为主要聚合命令补齐一级子命令。已有专属 completer 的命令不受影响。
 */
public final class UniversalCompleter implements TabCompleter {

    /** 一级就是子命令的聚合命令：命令名 -> 子命令清单。 */
    private static final Map<String, List<String>> SUBCOMMANDS = Map.ofEntries(
            Map.entry("guild", List.of("create", "invite", "accept", "leave", "info", "gui", "deposit", "kick", "list", "disband")),
            Map.entry("party", List.of("create", "invite", "accept", "leave", "kick", "list", "info", "chat", "talk", "help", "disband", "gamble", "bet", "joinbet", "buy", "stock", "quit")),
            Map.entry("res", List.of("create", "add", "remove", "trust", "untrust", "kick", "rename", "resize", "info", "list", "flags", "flag", "set", "gui", "menu", "sel", "select", "wand", "tool", "market", "sale", "sell", "buy", "subzone", "sub", "teleport", "tp", "north", "south", "east", "west", "up", "down", "limit", "limits", "version", "help")),
            Map.entry("mg", List.of("join", "leave", "list", "maps", "shop", "start", "stop", "export", "generate", "reload", "zipall")),
            Map.entry("treasury", List.of("pay"))
    );

    /** 一级参数就是玩家名的命令。 */
    private static final Set<String> FIRST_ARG_PLAYER = Set.of(
            "ban", "tempban", "unban", "kick", "warn", "mute", "unmute", "mutes",
            "tphere", "invsee", "pay", "msg", "reply", "tpa", "tpahere", "tpaccept",
            "freeze", "healall", "feedall", "feed", "heal"
    );

    /** 子命令里带玩家参数的关键词：二级起补玩家名。 */
    private static final Set<String> PLAYER_SUBS = Set.of(
            "invite", "kick", "add", "accept", "deny", "remove", "trust", "untrust",
            "loan", "approve", "decline", "repay", "seize", "tp", "teleport"
    );

    private final String commandName;

    public UniversalCompleter(String commandName) {
        this.commandName = commandName == null ? "" : commandName.toLowerCase(Locale.ROOT);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        String current = args[args.length - 1].toLowerCase(Locale.ROOT);

        if (args.length == 1) {
            List<String> subs = SUBCOMMANDS.get(commandName);
            if (subs != null) {
                for (String sub : subs) {
                    if (sub.startsWith(current)) {
                        out.add(sub);
                    }
                }
                return out;
            }
            if (FIRST_ARG_PLAYER.contains(commandName)) {
                return matchPlayers(current, out);
            }
            return out;
        }

        // 聚合命令：二级参数按子命令类型决定
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (SUBCOMMANDS.containsKey(commandName) && PLAYER_SUBS.contains(sub)) {
            return matchPlayers(current, out);
        }
        // 其余命令：后续参数默认补玩家名
        return matchPlayers(current, out);
    }

    private List<String> matchPlayers(String current, List<String> out) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().toLowerCase(Locale.ROOT).startsWith(current)) {
                out.add(online.getName());
            }
        }
        return out;
    }
}
