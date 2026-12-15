package com.aurora.studio.plus.party;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Party;
import com.aurora.studio.plus.util.Msg;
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

/** /party：组队、组队聊天、组队博彩、组队买股。 */
public final class PartyCommand implements CommandExecutor, TabCompleter {

    private final AuroraPlusPlugin plugin;
    private final PartyService parties;
    private final Msg msg;

    public PartyCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.parties = plugin.parties();
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        if (!player.hasPermission("auroraplus.party")) {
            msg.send(player, "&c你没有组队权限。");
            return true;
        }
        if (args.length == 0) {
            plugin.partyGui().openMain(player);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> help(player);
            case "create", "new", "建队" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/party create <队伍名>");
                    return true;
                }
                parties.create(player, args[1]);
            }
            case "invite", "邀请" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/party invite <玩家>");
                    return true;
                }
                parties.invite(player, args[1]);
            }
            case "accept", "加入" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/party accept <队伍名>");
                    return true;
                }
                parties.accept(player, args[1]);
            }
            case "leave", "quit", "退出" -> parties.leave(player);
            case "kick", "踢" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/party kick <玩家>");
                    return true;
                }
                parties.kick(player, args[1]);
            }
            case "disband", "解散" -> parties.disband(player);
            case "list", "info", "信息" -> info(player);
            case "chat", "talk", "聊天" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/party chat <消息>");
                    return true;
                }
                parties.chat(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }
            case "invites", "邀请列表" -> invites(player);
            case "bet", "joinbet", "押注" -> parties.joinBet(player);
            case "gamble", "博彩" -> {
                if (args.length < 3) {
                    msg.send(player, "&7用法：&f/party gamble <玩法> <下注>");
                    return true;
                }
                double bet;
                try {
                    bet = Double.parseDouble(args[2]);
                } catch (NumberFormatException ex) {
                    msg.send(player, "&c下注金额格式不对。");
                    return true;
                }
                parties.startBet(player, args[1], bet);
            }
            case "stock", "股市", "买股" -> {
                if (args.length < 4) {
                    msg.send(player, "&7用法：&f/party stock <buy|sell> <代码> <数量>");
                    return true;
                }
                long shares;
                try {
                    shares = Long.parseLong(args[3]);
                } catch (NumberFormatException ex) {
                    msg.send(player, "&c数量格式不对。");
                    return true;
                }
                parties.groupStock(player, args[1], args[2].toUpperCase(Locale.ROOT), shares);
            }
            default -> msg.send(player, "&c未知子命令，输入 &f/party help");
        }
        return true;
    }

    private void help(Player player) {
        msg.raw(player, msg.head("组队系统"));
        msg.raw(player, "&f/party&7 - 打开队伍界面");
        msg.raw(player, "&f/party create <名字>&7 - 建队（2~16 字）");
        msg.raw(player, "&f/party invite <玩家>&7 - 邀请玩家");
        msg.raw(player, "&f/party accept <队伍名>&7 - 接受邀请");
        msg.raw(player, "&f/party leave&7 - 退出队伍");
        msg.raw(player, "&f/party kick <玩家>&7 - 队长踢人");
        msg.raw(player, "&f/party disband&7 - 解散队伍");
        msg.raw(player, "&f/party chat <消息>&7 - 队伍频道聊天");
        msg.raw(player, "&f/party gamble <玩法> <下注>&7 - 队长发起组队博彩");
        msg.raw(player, "&f/party bet&7 - 队员参与当前博彩");
        msg.raw(player, "&f/party stock <buy|sell> <代码> <数量>&7 - 全队一起买卖同一只股票");
        msg.raw(player, "&7博彩玩法：" + String.join("/", PartyService.GAMES.keySet()));
        msg.raw(player, "&c提示：现实中的赌博属于违法行为，本功能仅为服务器内虚拟币娱乐。");
    }

    private void invites(Player player) {
        List<String[]> invites = parties.invites(player);
        msg.raw(player, msg.head("队伍邀请 &7(" + invites.size() + ")"));
        if (invites.isEmpty()) {
            msg.raw(player, "&7暂无队伍邀请。");
            return;
        }
        for (String[] row : invites) {
            msg.raw(player, "  &f&l▶ &e" + row[1] + " &7（队长 " + row[2] + "）&7 - &f/party accept " + row[1]);
        }
    }

    private void info(Player player) {
        Party party = parties.partyOf(player.getUniqueId());
        if (party == null) {
            msg.send(player, "&c你不在任何队伍里，用 &f/party create <名字>&c 建队。");
            return;
        }
        msg.raw(player, msg.head("队伍 " + party.name));
        msg.raw(player, "  &f&l▶ &6队长：&e" + party.ownerName);
        msg.raw(player, "  &f&l▶ &6成员：&f" + parties.memberNames(party));
        msg.raw(player, "  &f&l▶ &6人数：&e" + parties.members(party).size() + "&7/&e" + parties.maxMembers());
        if (parties.betRunning(player.getUniqueId())) {
            msg.raw(player, "  &f&l▶ &6正在博彩，下注 &e" + msg.money(parties.currentBet(player.getUniqueId()))
                    + "&6，输入 &f/party bet &6参与。");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : Arrays.asList("help", "create", "invite", "accept", "leave", "kick", "disband",
                    "info", "chat", "invites", "gamble", "bet", "stock")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    options.add(sub);
                }
            }
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("invite") || sub.equals("kick")) {
                for (Player online : Bukkit.getOnlinePlayers()) {
                    if (online.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        options.add(online.getName());
                    }
                }
            } else if (sub.equals("gamble")) {
                for (String game : PartyService.GAMES.keySet()) {
                    if (game.startsWith(args[1].toLowerCase(Locale.ROOT))) {
                        options.add(game);
                    }
                }
            } else if (sub.equals("stock")) {
                options.addAll(Arrays.asList("buy", "sell"));
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("stock")) {
            for (com.aurora.studio.plus.model.Stock stock : plugin.stocks().all()) {
                if (stock.symbol().toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) {
                    options.add(stock.symbol());
                }
            }
        }
        return options;
    }
}
