package com.aurora.studio.plus.finance;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.LotteryRound;
import com.aurora.studio.plus.model.LotteryTicket;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 三位数彩票：每期开奖，按命中位数分配奖池。
 * 一等奖（三位全中）拿奖池 60%，二等奖（后两位）10%，三等奖（末位）5%，剩余滚入下一期。
 */
public final class LotteryService {

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase database;

    public LotteryService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.db();
    }

    public void ensureRound() {
        if (database.openLotteryRound() == null) {
            database.createLotteryRound(0.0D);
            plugin.getLogger().info("已开启新一期彩票。");
        }
    }

    public LotteryRound currentRound() {
        LotteryRound round = database.openLotteryRound();
        if (round == null) {
            long id = database.createLotteryRound(0.0D);
            round = database.openLotteryRound();
        }
        return round;
    }

    public long nextDrawAt(LotteryRound round) {
        return round.createdAt() + plugin.configs().lotteryDrawMinutes() * 60_000L;
    }

    public List<LotteryTicket> buy(Player player, int count) {
        List<LotteryTicket> bought = new ArrayList<>();
        if (count <= 0 || count > 50) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return bought;
        }
        LotteryRound round = currentRound();
        if (round == null) {
            player.sendMessage(plugin.messages().prefixed("finance.lottery.no-round"));
            return bought;
        }
        double cost = round2(plugin.configs().lotteryTicketPrice() * count);
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), cost)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(cost),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return bought;
        }
        if (!economy.withdraw(player.getUniqueId(), cost)) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return bought;
        }
        long now = System.currentTimeMillis();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<String> numbers = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            LotteryTicket ticket = new LotteryTicket();
            ticket.owner(player.getUniqueId());
            ticket.ownerName(player.getName());
            ticket.number(random.nextInt(1000));
            ticket.roundId(round.id());
            ticket.createdAt(now);
            database.insertLotteryTicket(ticket);
            bought.add(ticket);
            numbers.add(String.format("%03d", ticket.number()));
        }
        database.addLotteryPot(round.id(), cost);
        plugin.records().log(RecordType.LOTTERY_BUY, player.getUniqueId(), player.getName(),
                null, null, "", count, cost, plugin.economies().defaultCurrency().id(),
                "第 " + round.id() + " 期彩票 " + String.join(",", numbers));
        player.sendMessage(plugin.messages().prefixed("finance.lottery.bought",
                "count", count,
                "cost", economy.format(cost),
                "numbers", String.join("、", numbers),
                "pot", economy.format(round.pot() + cost)));
        return bought;
    }

    public List<LotteryTicket> myTickets(Player player, int limit) {
        return database.ticketsByOwner(player.getUniqueId(), limit);
    }

    public void tick() {
        LotteryRound round = database.openLotteryRound();
        if (round == null) {
            ensureRound();
            return;
        }
        if (System.currentTimeMillis() < nextDrawAt(round)) {
            return;
        }
        draw(round);
    }

    public void draw(LotteryRound round) {
        int winning = ThreadLocalRandom.current().nextInt(1000);
        List<LotteryTicket> tickets = database.ticketsByRound(round.id());
        Map<String, Double> prizes = new LinkedHashMap<>();
        List<LotteryTicket> first = new ArrayList<>();
        List<LotteryTicket> second = new ArrayList<>();
        List<LotteryTicket> third = new ArrayList<>();
        for (LotteryTicket ticket : tickets) {
            if (ticket.number() == winning) {
                first.add(ticket);
            } else if (ticket.number() % 100 == winning % 100) {
                second.add(ticket);
            } else if (ticket.number() % 10 == winning % 10) {
                third.add(ticket);
            }
        }
        double pot = round.pot();
        double paid = 0.0D;
        paid += payTier(first, pot * 0.60D, "一等奖", winning, prizes);
        paid += payTier(second, pot * 0.10D, "二等奖", winning, prizes);
        paid += payTier(third, pot * 0.05D, "三等奖", winning, prizes);
        paid = round2(paid);
        double carry = Math.max(0.0D, round2(pot - paid));

        long now = System.currentTimeMillis();
        database.updateLotteryRound(round.id(), winning, now, LotteryRound.DRAWN);
        database.createLotteryRound(carry);

        StringBuilder broadcast = new StringBuilder();
        broadcast.append("&8[&6&l极光彩票&8] &f第 ").append(round.id()).append(" 期开奖：&e")
                .append(String.format("%03d", winning)).append(" &7| &6奖池 ")
                .append(plugin.economy().format(pot));
        Bukkit.broadcastMessage(Text.color(broadcast.toString()));
        if (prizes.isEmpty()) {
            Bukkit.broadcastMessage(Text.color("&7本期无人中奖，奖池 &6" + plugin.economy().format(carry)
                    + " &7滚入下一期。"));
        } else {
            for (Map.Entry<String, Double> entry : prizes.entrySet()) {
                Bukkit.broadcastMessage(Text.color("  &f&l▶ &6" + entry.getKey() + "：&e"
                        + plugin.economy().format(entry.getValue())));
            }
        }
        if (!tickets.isEmpty()) {
            plugin.getLogger().info("彩票第 " + round.id() + " 期开奖号码 " + winning
                    + "，参与 " + tickets.size() + " 张，派出 " + paid + "，滚存 " + carry);
        }
    }

    private double payTier(List<LotteryTicket> winners, double pool, String tier, int winning,
                           Map<String, Double> prizes) {
        if (winners.isEmpty() || pool <= 0.0D) {
            return 0.0D;
        }
        double each = round2(pool / winners.size());
        if (each <= 0.0D) {
            return 0.0D;
        }
        double total = 0.0D;
        for (LotteryTicket ticket : winners) {
            plugin.economy().deposit(ticket.owner(), each);
            total += each;
            plugin.records().log(RecordType.LOTTERY_WIN, ticket.owner(), ticket.ownerName(),
                    null, null, String.format("%03d", ticket.number()), 1, each,
                    plugin.economies().defaultCurrency().id(),
                    "第 " + ticket.roundId() + " 期" + tier + "，开奖号 " + String.format("%03d", winning));
            Player online = Bukkit.getPlayer(ticket.owner());
            if (online != null) {
                online.sendMessage(plugin.messages().prefixed("finance.lottery.win",
                        "tier", tier,
                        "number", String.format("%03d", winning),
                        "amount", plugin.economy().format(each)));
            }
        }
        prizes.merge(tier + "（" + winners.size() + " 注）", each * winners.size(), Double::sum);
        return total;
    }

    public String describeTicket(LotteryTicket ticket) {
        return String.format("%03d", ticket.number());
    }

    public UUID ownerOf(LotteryTicket ticket) {
        return ticket.owner();
    }

    private double round2(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }
}
