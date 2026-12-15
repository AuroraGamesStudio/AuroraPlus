package com.aurora.studio.plus.economy;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 服务器国库：市场税、/pay 税都汇进这里，腐竹可以用 /treasury 查看与支出（活动奖励、建设基金）。
 */
public final class Treasury implements CommandExecutor {

    private static final UUID ACCOUNT = UUID.nameUUIDFromBytes("auroraplus-treasury".getBytes(StandardCharsets.UTF_8));

    private final AuroraPlusPlugin plugin;

    public Treasury(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        if (plugin.db().balance(ACCOUNT) <= 0.0D) {
            plugin.db().setBalance(ACCOUNT, 0.0D);
        }
    }

    public static UUID account() {
        return ACCOUNT;
    }

    public double balance() {
        return plugin.economy().balance(ACCOUNT);
    }

    public void collect(double amount, String reason) {
        if (amount <= 0.0D || !plugin.getConfig().getBoolean("treasury.enabled", true)) {
            return;
        }
        plugin.economy().deposit(ACCOUNT, amount);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.treasury")) {
            sender.sendMessage("§c没有权限。");
            return true;
        }
        var economy = plugin.economy();
        if (args.length == 0) {
            if (sender instanceof Player player) {
                plugin.menuGui().openTreasury(player);
            } else {
                sender.sendMessage("§b国库余额：§a" + economy.format(balance()));
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("pay") && args.length >= 3) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage("§c玩家不在线。");
                return true;
            }
            double amount;
            try {
                amount = Double.parseDouble(args[2]);
            } catch (NumberFormatException exception) {
                sender.sendMessage("§c金额格式不正确。");
                return true;
            }
            if (amount <= 0.0D || balance() + 1.0E-6D < amount) {
                sender.sendMessage("§c国库余额不足。");
                return true;
            }
            economy.withdraw(ACCOUNT, amount);
            economy.deposit(target.getUniqueId(), amount);

            sender.sendMessage("§a已从国库拨付 " + economy.format(amount) + " 给 " + target.getName());
            target.sendMessage("§a收到国库拨款：" + economy.format(amount));
            return true;
        }
        sender.sendMessage("§7用法：/treasury [pay <玩家> <金额>]");
        return true;
    }
}
