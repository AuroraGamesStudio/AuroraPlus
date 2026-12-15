package com.aurora.studio.plus.command;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.BankAccount;
import com.aurora.studio.plus.model.GambleGame;
import com.aurora.studio.plus.model.Loan;
import com.aurora.studio.plus.model.LoanRequest;
import com.aurora.studio.plus.model.LotteryRound;
import com.aurora.studio.plus.model.LotteryTicket;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * /market bank|loan|lend|credit|debit|lottery|gamble|finance 子命令。
 */
public final class FinanceCommand {

    private final AuroraPlusPlugin plugin;

    public FinanceCommand(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean handle(CommandSender sender, String sub, String[] args) {
        if (!plugin.configs().financeEnabled()) {
            sender.sendMessage(plugin.messages().prefixed("finance.disabled"));
            return true;
        }
        if (sub.equals("finance") || sub.equals("金融")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(plugin.messages().prefixed("general.player-only"));
                return true;
            }
            if (args.length >= 2) {
                plugin.financeGui().openNamed(player, args[1]);
            } else {
                plugin.financeGui().openHub(player);
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.messages().prefixed("general.player-only"));
            return true;
        }
        switch (sub) {
            case "bank", "银行" -> bank(player, args);
            case "credit", "信用卡" -> credit(player, args);
            case "debit", "储蓄卡" -> debit(player, args);
            case "loan", "贷款" -> loan(player, args);
            case "lend", "借贷" -> lend(player, args);
            case "team", "团队" -> team(player, args);
            case "lottery", "彩票" -> lottery(player, args);
            case "gamble", "赌博", "博彩" -> gamble(player, args);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void bank(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "balance";
        switch (action) {
            case "deposit", "存", "存款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market bank deposit <金额>"));
                    return;
                }
                plugin.finance().deposit(player, parse(args[2]));
            }
            case "withdraw", "取", "取款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market bank withdraw <金额>"));
                    return;
                }
                plugin.finance().withdraw(player, parse(args[2]));
            }
            case "balance", "余额" -> {
                BankAccount account = plugin.finance().account(player);
                player.sendMessage(Text.color("&8&l▬▬▬ &6&l极光银行 &8&l▬▬▬"));
                player.sendMessage(Text.color("  &f&l▶ &6储蓄卡: &e"
                        + plugin.economy().format(account.balance())
                        + " &7(" + com.aurora.studio.plus.finance.FinanceService.maskCard(account.cardNumber()) + ")"));
                player.sendMessage(Text.color("  &f&l▶ &6钱包: &e"
                        + plugin.economy().format(plugin.economy().balance(player.getUniqueId()))));
            }
            default -> player.sendMessage(Text.color("&e/market bank deposit|withdraw <金额> | balance"));
        }
    }

    private void credit(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "info";
        switch (action) {
            case "cash", "取现" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market credit cash <金额>"));
                    return;
                }
                plugin.finance().creditCash(player, parse(args[2]));
            }
            case "repay", "还款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market credit repay <金额>"));
                    return;
                }
                plugin.finance().creditRepay(player, parse(args[2]));
            }
            case "info", "信息" -> {
                BankAccount account = plugin.finance().account(player);
                player.sendMessage(Text.color("&8&l▬▬▬ &e&l信用卡 &8&l▬▬▬"));
                player.sendMessage(Text.color("  &f&l▶ &6额度: &e" + plugin.economy().format(account.creditLimit())
                        + "  &6欠款: &e" + plugin.economy().format(account.creditDebt())
                        + "  &6可用: &e" + plugin.economy().format(account.availableCredit())));
                player.sendMessage(Text.color("  &f&l▶ &6信用分: &e" + account.creditScore()));
            }
            default -> player.sendMessage(Text.color("&e/market credit cash|repay <金额> | info"));
        }
    }

    private void debit(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "info";
        switch (action) {
            case "withdraw", "取款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market debit withdraw <金额>"));
                    return;
                }
                plugin.finance().withdraw(player, parse(args[2]));
            }
            case "deposit", "存款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market debit deposit <金额>"));
                    return;
                }
                plugin.finance().deposit(player, parse(args[2]));
            }
            case "info", "信息" -> bank(player, new String[]{"bank", "balance"});
            default -> player.sendMessage(Text.color("&e/market debit withdraw|deposit <金额>"));
        }
    }

    private void loan(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        switch (action) {
            case "borrow", "借" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market loan borrow <金额>"));
                    return;
                }
                plugin.finance().borrowBank(player, parse(args[2]));
            }
            case "repay", "还款" -> {
                if (args.length < 4) {
                    player.sendMessage(Text.color("&e用法：/market loan repay <编号> <金额>"));
                    return;
                }
                plugin.finance().repayLoan(player, parseLong(args[2]), parse(args[3]));
            }
            case "list", "列表" -> {
                List<Loan> loans = plugin.finance().loans(player);
                player.sendMessage(Text.color("&8&l▬▬▬ &6&l我的贷款 &8&l▬▬▬"));
                if (loans.isEmpty()) {
                    player.sendMessage(Text.color("  &7暂无贷款记录。"));
                }
                for (Loan loan : loans) {
                    player.sendMessage(Text.color("  &f&l▶ &e#" + loan.id() + " &7"
                            + (loan.bankLoan() ? "银行" : loan.lenderName())
                            + " &f本金 " + plugin.economy().format(loan.principal())
                            + " &7应还 &6" + plugin.economy().format(loan.remaining())
                            + " &7状态 " + loan.status()));
                }
            }
            default -> player.sendMessage(Text.color("&e/market loan borrow <金额> | repay <编号> <金额> | list"));
        }
    }

    private void lend(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        switch (action) {
            case "create", "发布" -> {
                if (args.length < 5) {
                    player.sendMessage(Text.color("&e用法：/market lend create <金额> <利率%> <天数>"));
                    return;
                }
                double rate = parse(args[3]);
                if (rate > 1.0D) {
                    rate = rate / 100.0D;
                }
                plugin.finance().createRequest(player, parse(args[2]), rate, (int) parseLong(args[4]));
            }
            case "fund", "放款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market lend fund <编号>"));
                    return;
                }
                plugin.finance().fundRequest(player, parseLong(args[2]));
            }
            case "repay", "还款" -> {
                if (args.length < 4) {
                    player.sendMessage(Text.color("&e用法：/market lend repay <编号> <金额>"));
                    return;
                }
                plugin.finance().repayLoan(player, parseLong(args[2]), parse(args[3]));
            }
            case "list", "列表" -> {
                List<LoanRequest> requests = plugin.finance().openRequests();
                player.sendMessage(Text.color("&8&l▬▬▬ &b&l玩家借款需求 &8&l▬▬▬"));
                if (requests.isEmpty()) {
                    player.sendMessage(Text.color("  &7暂无借款需求。"));
                }
                for (LoanRequest request : requests) {
                    player.sendMessage(Text.color("  &f&l▶ &e#" + request.id() + " &f"
                            + request.borrowerName() + " &7借 " + plugin.economy().format(request.amount())
                            + " &7利率 " + plugin.finance().percent(request.rate())
                            + " &7期限 " + request.days() + " 天"));
                }
            }
            default -> player.sendMessage(Text.color(
                    "&e/market lend create <金额> <利率%> <天数> | fund <编号> | repay <编号> <金额> | list"));
        }
    }

    private void team(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        switch (action) {
            case "list", "列表" -> {
                List<com.aurora.studio.plus.model.LoanTeam> teams = plugin.finance().teams();
                player.sendMessage(Text.color("&8&l▬▬▬ &c&l贷款团队 &8&l▬▬▬"));
                if (teams.isEmpty()) {
                    player.sendMessage(Text.color("  &7暂无团队，使用 /market team create <名称> <normal|shark> 创建。"));
                }
                for (com.aurora.studio.plus.model.LoanTeam team : teams) {
                    player.sendMessage(Text.color("  &f&l▶ &e#" + team.id() + " &f" + team.name()
                            + " &7" + team.typeName() + " &8| &7资金池 "
                            + plugin.economy().format(team.pool()) + " &8| &7利率 "
                            + plugin.finance().percent(team.rate()) + " &8| &7成员 "
                            + plugin.finance().teamMemberCount(team.id())));
                }
            }
            case "create", "创建" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market team create <名称> <normal|shark>"));
                    return;
                }
                plugin.finance().createTeam(player, args[2], args.length > 3 ? args[3] : "normal");
            }
            case "join", "加入" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market team join <编号>"));
                    return;
                }
                plugin.finance().joinTeam(player, parseLong(args[2]));
            }
            case "deposit", "注资" -> {
                if (args.length < 4) {
                    player.sendMessage(Text.color("&e用法：/market team deposit <编号> <金额>"));
                    return;
                }
                plugin.finance().depositTeam(player, parseLong(args[2]), parse(args[3]));
            }
            case "withdraw", "提取" -> {
                if (args.length < 4) {
                    player.sendMessage(Text.color("&e用法：/market team withdraw <编号> <金额>"));
                    return;
                }
                plugin.finance().withdrawTeam(player, parseLong(args[2]), parse(args[3]));
            }
            case "borrow", "借款" -> {
                if (args.length < 4) {
                    player.sendMessage(Text.color("&e用法：/market team borrow <编号> <金额>"));
                    return;
                }
                plugin.finance().borrowFromTeam(player, parseLong(args[2]), parse(args[3]));
            }
            case "loans", "贷款" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market team loans <编号>"));
                    return;
                }
                for (Loan loan : plugin.finance().teamLoans(parseLong(args[2]))) {
                    player.sendMessage(Text.color("  &f&l▶ &e#" + loan.id() + " &f" + loan.borrowerName()
                            + " &7应还 " + plugin.economy().format(loan.remaining())
                            + " &7状态 " + loan.status()));
                }
            }
            case "info", "信息" -> {
                if (args.length < 3) {
                    player.sendMessage(Text.color("&e用法：/market team info <编号>"));
                    return;
                }
                com.aurora.studio.plus.model.LoanTeam team = plugin.finance().team(parseLong(args[2]));
                if (team == null) {
                    player.sendMessage(Text.color("&c找不到该团队。"));
                    return;
                }
                player.sendMessage(Text.color("&8&l▬▬▬ &c&l" + team.name() + " &8&l▬▬▬"));
                player.sendMessage(Text.color("  &f&l▶ &6类型: &f" + team.typeName()
                        + " &6队长: &f" + team.ownerName()
                        + " &6资金池: &e" + plugin.economy().format(team.pool())));
                player.sendMessage(Text.color("  &f&l▶ &6利率: &e" + plugin.finance().percent(team.rate())
                        + " &6期限: &e" + team.days() + "天"
                        + " &6罚息: &c" + plugin.finance().percent(team.penaltyRate()) + "/天"
                        + " &6信用要求: &e" + team.minCredit()));
            }
            default -> player.sendMessage(Text.color(
                    "&e/market team list|create|join|deposit|withdraw|borrow|loans|info"));
        }
    }

    private void lottery(Player player, String[] args) {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "info";
        switch (action) {
            case "buy", "买" -> {
                int count = args.length > 2 ? (int) parseLong(args[2]) : 1;
                plugin.lottery().buy(player, count);
            }
            case "tickets", "我的" -> {
                for (LotteryTicket ticket : plugin.lottery().myTickets(player, 10)) {
                    player.sendMessage(Text.color("  &f&l▶ &e第 " + ticket.roundId() + " 期 &7"
                            + plugin.lottery().describeTicket(ticket)));
                }
            }
            case "info", "信息" -> {
                LotteryRound round = plugin.lottery().currentRound();
                player.sendMessage(Text.color("&8&l▬▬▬ &d&l极光彩票 &8&l▬▬▬"));
                player.sendMessage(Text.color("  &f&l▶ &6第 &e" + round.id() + " &6期 奖池 &e"
                        + plugin.economy().format(round.pot()) + " &7单价 "
                        + plugin.economy().format(plugin.configs().lotteryTicketPrice())));
                player.sendMessage(Text.color("  &f&l▶ &6开奖时间: &e"
                        + TimeUtil.date(plugin.lottery().nextDrawAt(round))));
            }
            default -> player.sendMessage(Text.color("&e/market lottery buy <数量> | tickets | info"));
        }
    }

    private void gamble(Player player, String[] args) {
        if (!plugin.gamble().enabled()) {
            player.sendMessage(plugin.messages().prefixed("finance.gamble.disabled"));
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        if (action.equals("list") || action.equals("列表")) {
            player.sendMessage(Text.color("&8&l▬▬▬ &c&l游戏博彩 &8&l▬▬▬"));
            for (GambleGame game : plugin.gamble().games()) {
                player.sendMessage(Text.color("  &f&l▶ &e" + game.id() + " &7" + game.displayName()
                        + " &8- &7" + game.rules()));
            }
            player.sendMessage(Text.color("  &4现实中禁止赌博，本功能仅为游戏内虚拟币娱乐。"));
            return;
        }
        GambleGame game = GambleGame.byId(action);
        if (game == null) {
            player.sendMessage(Text.color("&c未知玩法，输入 /market gamble list 查看。"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(Text.color("&e用法：/market gamble " + game.id() + " <金额> [选项]"));
            return;
        }
        String choice = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : "";
        plugin.gamble().play(player, game, parse(args[2]), choice);
    }

    private double parse(String text) {
        try {
            return Double.parseDouble(text.replace(",", "").replace("，", ""));
        } catch (Exception ex) {
            return -1.0D;
        }
    }

    private long parseLong(String text) {
        try {
            return Long.parseLong(text.replaceAll("[^0-9]", ""));
        } catch (Exception ex) {
            return -1L;
        }
    }
}
