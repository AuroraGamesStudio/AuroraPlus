package com.aurora.studio.plus.shop;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/** /shop：打开系统商店界面。 */
public final class ShopCommand implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public ShopCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c只有玩家可以打开商店。");
            return true;
        }
        if (!player.isOp() && !player.hasPermission("auroraplus.util.shop")) {
            msg.send(player, "&c没有权限。");
            return true;
        }
        if (args.length >= 1) {
            String category = args[0].toLowerCase();
            List<ShopGui.Offer> offers = plugin.shopGui().offers(category);
            if (offers.isEmpty()) {
                msg.send(player, "&c没有这个分类：&f" + args[0]);
                return true;
            }
            plugin.shopGui().openItems(player, category, 0);
            return true;
        }
        plugin.shopGui().openCategories(player);
        return true;
    }
}