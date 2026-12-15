package com.aurora.studio.plus.teleport;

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

/** /tpa /tpahere /tpaccept /tpdeny。 */
public final class TeleportCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final TeleportService teleports;
    private final Msg msg;
    private final String mode;

    public TeleportCommand(AuroraPlusPlugin plugin, String mode) {
        this.plugin = plugin;
        this.teleports = plugin.teleports();
        this.msg = plugin.msg();
        this.mode = mode;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.home")) {
            msg.send(player, "&c你没有传送权限。");
            return true;
        }
        switch (mode) {
            case "tpa" -> {
                if (args.length < 1) {
                    msg.send(player, "&7用法：&f/tpa <玩家>");
                    return true;
                }
                teleports.request(player, args[0], TeleportService.TYPE_TPA);
            }
            case "tpahere" -> {
                if (args.length < 1) {
                    msg.send(player, "&7用法：&f/tpahere <玩家>");
                    return true;
                }
                teleports.request(player, args[0], TeleportService.TYPE_TPAHERE);
            }
            case "tpaccept" -> teleports.accept(player, args.length >= 1 ? args[0] : null);
            case "tpdeny" -> teleports.deny(player, args.length >= 1 ? args[0] : null);
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (!(sender instanceof Player player)) {
            return options;
        }
        if ((mode.equals("tpa") || mode.equals("tpahere")) && args.length == 1) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(online.getName());
                }
            }
        } else if ((mode.equals("tpaccept") || mode.equals("tpdeny")) && args.length == 1) {
            for (TeleportService.Request request : teleports.requests(player)) {
                if (request.fromName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(request.fromName());
                }
            }
        }
        return options;
    }
}
