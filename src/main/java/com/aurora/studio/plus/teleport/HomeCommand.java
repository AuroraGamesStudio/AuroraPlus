package com.aurora.studio.plus.teleport;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Home;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /sethome /home /delhome /homes 四个命令共用一个执行器。 */
public final class HomeCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final HomeService homes;
    private final Msg msg;
    private final String mode;

    public HomeCommand(AuroraPlusPlugin plugin, String mode) {
        this.plugin = plugin;
        this.homes = plugin.homes();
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
            msg.send(player, "&c你没有家园权限。");
            return true;
        }
        switch (mode) {
            case "sethome" -> {
                String name = args.length >= 1 ? args[0] : "home";
                homes.setHome(player, name);
            }
            case "home" -> {
                List<Home> list = homes.homes(player);
                if (list.isEmpty()) {
                    msg.send(player, "&c你还没有设置家，用 &f/sethome <名字>&c。");
                    return true;
                }
                String name = args.length >= 1 ? args[0] : homes.defaultName(list);
                Home home = homes.home(player, name);
                if (home == null) {
                    msg.send(player, "&c没有叫 &f" + name + " &c的家，用 &f/homes &c查看。");
                    return true;
                }
                var location = homes.location(home);
                if (location == null) {
                    msg.send(player, "&c家所在世界未加载。");
                    return true;
                }
                plugin.teleports().teleport(player, location, "家 " + home.name);
            }
            case "delhome" -> {
                if (args.length < 1) {
                    msg.send(player, "&7用法：&f/delhome <名字>");
                    return true;
                }
                homes.deleteHome(player, args[0]);
            }
            case "homes" -> homes.list(player);
            default -> {
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (sender instanceof Player player && args.length == 1 && !mode.equals("sethome") && !mode.equals("homes")) {
            for (Home home : homes.homes(player)) {
                if (home.name.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(home.name);
                }
            }
        }
        return options;
    }
}
