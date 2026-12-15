package com.aurora.studio.plus.command;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.BankAccount;
import com.aurora.studio.plus.model.FriendLoan;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** /money：余额总览、转账、财富排行；/pay 复用同一套转账逻辑。 */
public final class MoneyCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public MoneyCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.money")) {
            msg.send(player, "&c你没有使用经济指令的权限。");
            return true;
        }
        if (args.length == 0) {
            summary(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> help(player);
            case "top", "排行" -> top(player);
            case "pay", "payto", "转" -> {
                if (args.length < 3) {
                    msg.send(player, "&7用法：&f/money pay <玩家> <金额>");
                    return true;
                }
                pay(player, args[1], args[2]);
            }
            default -> {
                if (args.length >= 2) {
                    pay(player, args[0], args[1]);
                } else {
                    msg.send(player, "&c未知子命令，输入 &f/money help");
                }
            }
        }
        return true;
    }

    public boolean pay(Player player, String targetName, String rawAmount) {
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(player, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            msg.send(player, "&c不能给自己转账。");
            return false;
        }
        double amount;
        try {
            amount = Double.parseDouble(rawAmount);
        } catch (NumberFormatException ex) {
            msg.send(player, "&c金额格式不对：&f" + rawAmount);
            return false;
        }
        if (amount <= 0) {
            msg.send(player, "&c金额必须大于 0。");
            return false;
        }
        if (!plugin.economy().has(player.getUniqueId(), amount)) {
            msg.send(player, "&c余额不足，你有 &e" + msg.money(plugin.economy().balance(player.getUniqueId())) + "&c。");
            return false;
        }
        double tax = Math.round(amount * plugin.getConfig().getDouble("economy-pay.tax", 0D) * 100D) / 100D;
        double receive = amount - tax;
        if (tax > 0.0D) {
            plugin.treasury().collect(tax, "转账税 " + player.getName());
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), amount)) {
            msg.send(player, "&c扣款失败，请稍后再试。");
            return false;
        }
        plugin.economy().deposit(target.getUniqueId(), receive);
        String currency = plugin.economies().defaultCurrency().id();
        plugin.records().log(RecordType.PAY, player.getUniqueId(), player.getName(), target.getUniqueId(),
                Players.name(target), "", 0, amount, currency, "转账");
        plugin.records().log(RecordType.PAY, target.getUniqueId(), Players.name(target), player.getUniqueId(),
                player.getName(), "", 0, receive, currency, "收到转账");
        msg.send(player, "&a已转账 &e" + msg.money(amount)
                + (tax > 0 ? " &7(扣税 " + msg.money(tax) + ")" : "")
                + " &a给 &f" + Players.name(target) + "&a。");
        if (target.isOnline() && target.getPlayer() != null) {
            msg.send(target.getPlayer(), "&a收到 &f" + player.getName() + " &a的转账 &e" + msg.money(receive) + "&a。");
        }
        return true;
    }

    private void summary(Player player) {
        double wallet = plugin.economy().balance(player.getUniqueId());
        msg.raw(player, msg.head("我的钱包"));
        msg.raw(player, "  &f&l▶ &6钱包余额：&e" + msg.money(wallet) + " &7(" + plugin.economy().name() + ")");
        BankAccount account = plugin.finance().account(player);
        if (account != null) {
            msg.raw(player, "  &f&l▶ &6储蓄卡：&e" + msg.money(account.balance())
                    + " &7(" + com.aurora.studio.plus.finance.FinanceService.maskCard(account.cardNumber()) + ")");
            msg.raw(player, "  &f&l▶ &6信用卡：&c欠款 " + msg.money(account.creditDebt())
                    + " &7/ 额度 " + msg.money(account.creditLimit()) + " &7信用分 " + account.creditScore());
        }
        double owed = 0;
        double lent = 0;
        for (FriendLoan loan : plugin.social().friendLoans(player.getUniqueId())) {
            if (!loan.active()) {
                continue;
            }
            if (loan.borrower.equals(player.getUniqueId())) {
                owed += loan.remaining;
            } else {
                lent += loan.remaining;
            }
        }
        msg.raw(player, "  &f&l▶ &6好友欠款：&c" + msg.money(owed) + " &7别人欠你：&a" + msg.money(lent));
        msg.raw(player, "&7转账：&f/money pay <玩家> <金额> &7| 排行：&f/money top");
    }

    private void top(Player player) {
        List<Object[]> rows = plugin.db().topBalances(10);
        msg.raw(player, msg.head("财富排行 Top 10"));
        int index = 1;
        for (Object[] row : rows) {
            String name = (String) row[1];
            if (name == null && row[0] != null) {
                name = Bukkit.getOfflinePlayer((UUID) row[0]).getName();
            }
            msg.raw(player, "  &f&l" + index++ + ". &e" + (name == null ? "未知" : name)
                    + " &7- &f" + msg.money((Double) row[2]));
        }
        if (rows.isEmpty()) {
            msg.raw(player, "&7暂无数据。");
        }
    }

    private void help(Player player) {
        msg.raw(player, msg.head("经济快捷指令"));
        msg.raw(player, "&f/money&7 - 钱包总览（现金、储蓄卡、信用卡、好友欠款）");
        msg.raw(player, "&f/money pay <玩家> <金额>&7 - 转账，也可用 &f/pay");
        msg.raw(player, "&f/money top&7 - 财富排行");
        msg.raw(player, "&7银行/贷款/股市请用 &f/market bank&7、&f/market stock&7。");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : Arrays.asList("help", "top", "pay")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(sub);
                }
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("pay")) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    options.add(online.getName());
                }
            }
        }
        return options;
    }
}
