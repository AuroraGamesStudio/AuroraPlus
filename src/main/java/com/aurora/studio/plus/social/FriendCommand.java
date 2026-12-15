package com.aurora.studio.plus.social;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.FriendBorrowRequest;
import com.aurora.studio.plus.model.FriendLoan;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.TimeUtil;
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

/** /friend：好友与好友借贷。 */
public final class FriendCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final FriendService friends;
    private final Msg msg;

    public FriendCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.friends = plugin.friends();
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.friend")) {
            msg.send(player, "&c你没有使用好友系统的权限。");
            return true;
        }
        if (args.length == 0) {
            plugin.friendGui().openList(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> help(player);
            case "add" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend add <玩家>");
                    return true;
                }
                friends.addFriend(player, args[1]);
            }
            case "accept", "同意" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend accept <玩家>&7 或 &f/friend accept all");
                    return true;
                }
                if (args[1].equalsIgnoreCase("all") || args[1].equals("全部")) {
                    friends.acceptAll(player);
                } else {
                    friends.accept(player, args[1]);
                }
            }
            case "deny", "拒绝" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend deny <玩家>");
                    return true;
                }
                friends.deny(player, args[1]);
            }
            case "remove", "del", "删除" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend remove <玩家>");
                    return true;
                }
                friends.remove(player, args[1]);
            }
            case "list", "列表" -> list(player);
            case "requests", "申请" -> pending(player);
            case "loan", "borrow", "借" -> {
                if (args.length < 4) {
                    msg.send(player, "&7用法：&f/friend loan <好友> <金额> <天数>");
                    return true;
                }
                double amount;
                int days;
                try {
                    amount = Double.parseDouble(args[2]);
                    days = Integer.parseInt(args[3]);
                } catch (NumberFormatException ex) {
                    msg.send(player, "&c金额或天数格式不对。");
                    return true;
                }
                friends.requestBorrow(player, args[1], amount, days);
            }
            case "approve", "放款" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend approve <申请编号>");
                    return true;
                }
                friends.approve(player, parseId(player, args[1]));
            }
            case "decline", "拒绝放款" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend decline <申请编号>");
                    return true;
                }
                friends.decline(player, parseId(player, args[1]));
            }
            case "loans", "记录" -> loans(player);
            case "repay", "还款" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend repay <编号> [金额]");
                    return true;
                }
                long id = parseId(player, args[1]);
                if (id <= 0) {
                    return true;
                }
                FriendLoan loan = plugin.social().friendLoan(id);
                if (loan == null) {
                    msg.send(player, "&c借款 #" + id + " 不存在。");
                    return true;
                }
                double amount = loan.remaining;
                if (args.length >= 3) {
                    try {
                        amount = Double.parseDouble(args[2]);
                    } catch (NumberFormatException ex) {
                        msg.send(player, "&c金额格式不对。");
                        return true;
                    }
                }
                friends.repay(player, id, amount);
            }
            case "seize", "强制扣款" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/friend seize <编号>");
                    return true;
                }
                friends.seize(player, parseId(player, args[1]));
            }
            default -> msg.send(player, "&c未知子命令，输入 &f/friend help");
        }
        return true;
    }

    private long parseId(Player player, String raw) {
        try {
            return Long.parseLong(raw.replace("#", ""));
        } catch (NumberFormatException ex) {
            msg.send(player, "&c编号格式不对：&f" + raw);
            return 0;
        }
    }

    private void help(Player player) {
        msg.raw(player, msg.head("好友系统"));
        msg.raw(player, "&f/friend&7 - 打开好友界面");
        msg.raw(player, "&f/friend add <玩家>&7 - 发送好友申请");
        msg.raw(player, "&f/friend accept <玩家|all>&7 - 接受申请");
        msg.raw(player, "&f/friend deny <玩家>&7 - 忽略申请");
        msg.raw(player, "&f/friend remove <玩家>&7 - 删除好友");
        msg.raw(player, "&f/friend list&7 - 好友列表");
        msg.raw(player, "&f/friend loan <好友> <金额> <天数>&7 - 向好友借钱");
        msg.raw(player, "&f/friend approve <编号>&7 - 好友批准放款");
        msg.raw(player, "&f/friend decline <编号>&7 - 拒绝放款");
        msg.raw(player, "&f/friend loans&7 - 借款记录与待处理申请");
        msg.raw(player, "&f/friend repay <编号> [金额]&7 - 还款");
        msg.raw(player, "&f/friend seize <编号>&7 - 逾期强制扣款");
        msg.raw(player, "&7好友借款利息 &e" + String.format(Locale.ROOT, "%.0f%%", friends.rate() * 100)
                + "&7，逾期罚息 &e" + String.format(Locale.ROOT, "%.0f%%", friends.penaltyRate() * 100)
                + "&7，宽限期 &e" + friends.graceDays() + " &7天。");
    }

    private void list(Player player) {
        List<FriendService.FriendInfo> list = friends.friends(player);
        msg.raw(player, msg.head("好友列表 &7(" + list.size() + ")"));
        if (list.isEmpty()) {
            msg.raw(player, "&7还没有好友，用 &f/friend add <玩家> &7添加。");
            return;
        }
        for (FriendService.FriendInfo info : list) {
            msg.raw(player, "  &f&l▶ &e" + info.name() + (info.online() ? " &a[在线]" : " &7[离线]")
                    + " &7- 钱包 " + msg.money(info.balance()));
        }
    }

    private void pending(Player player) {
        List<FriendService.FriendRequestInfo> requests = friends.requests(player);
        msg.raw(player, msg.head("待处理好友申请 &7(" + requests.size() + ")"));
        for (FriendService.FriendRequestInfo request : requests) {
            msg.raw(player, "  &f&l▶ &e" + request.name() + " &7- &f/friend accept " + request.name());
        }
        List<FriendBorrowRequest> borrows = friends.borrowRequests(player);
        msg.raw(player, msg.head("待处理借款申请 &7(" + borrows.size() + ")"));
        if (borrows.isEmpty()) {
            msg.raw(player, "&7暂无。");
        }
        for (FriendBorrowRequest request : borrows) {
            msg.raw(player, "  &f&l▶ &7#" + request.id + " &e" + request.borrowerName + " &7借 "
                    + msg.money(request.amount) + " &7/ " + request.days + " 天 &7- &f/friend approve " + request.id
                    + " &7或 &f/friend decline " + request.id);
        }
    }

    private void loans(Player player) {
        List<FriendLoan> loans = friends.loans(player);
        msg.raw(player, msg.head("好友借款记录 &7(" + loans.size() + ")"));
        if (loans.isEmpty()) {
            msg.raw(player, "&7暂无好友借款。");
            return;
        }
        for (FriendLoan loan : loans) {
            boolean lend = loan.lender.equals(player.getUniqueId());
            msg.raw(player, "  &f&l▶ &7#" + loan.id + " " + (lend ? "&a借出给 &f" + loan.borrowerName
                            : "&c向 &f" + loan.lenderName + " &c借")
                    + " &7- 本金 " + msg.money(loan.principal) + " &7剩余 " + msg.money(loan.remaining)
                    + " &7- " + friends.statusName(loan.status));
            msg.raw(player, "      &7到期：&f" + TimeUtil.dateTime(loan.dueAt)
                    + (loan.active() ? " &7- " + (lend ? "&f/friend seize " + loan.id
                    : "&f/friend repay " + loan.id) : ""));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : Arrays.asList("help", "add", "accept", "deny", "remove", "list", "requests",
                    "loan", "approve", "decline", "loans", "repay", "seize")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(sub);
                }
            }
            return options;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (Arrays.asList("add", "accept", "deny", "remove", "loan").contains(sub)) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        options.add(online.getName());
                    }
                }
            }
        }
        return options;
    }
}
