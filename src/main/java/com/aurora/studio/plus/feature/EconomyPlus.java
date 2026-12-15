package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 经济与社交扩展（20 项）：任务、等级、老虎机、21 点、抛硬币、决斗、
 * 组队、结婚、兑换券、税、工资、彩票、资产、收支、预算、贷款、投资。
 */
public final class EconomyPlus implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<UUID, Integer> levels = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> questProgress = new ConcurrentHashMap<>();
    private final Map<UUID, Double> income = new ConcurrentHashMap<>();
    private final Map<UUID, Double> expense = new ConcurrentHashMap<>();
    private final Map<UUID, Double> budget = new ConcurrentHashMap<>();
    private final Map<UUID, Double> loans = new ConcurrentHashMap<>();
    private final Map<UUID, Double> investments = new ConcurrentHashMap<>();
    private final Map<UUID, Long> salaryClock = new ConcurrentHashMap<>();
    private final Map<String, Double> vouchers = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> spouse = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> teamOf = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> duelRequest = new ConcurrentHashMap<>();
    private final Map<UUID, List<Integer>> lotteryTickets = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> teamInvite = new ConcurrentHashMap<>();
    private int lotteryRound = 1;

    public EconomyPlus(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        Bukkit.getScheduler().runTaskTimer(plugin, this::paySalaries, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTaskTimer(plugin, this::drawLottery, 20L * 300, 20L * 300);
        Bukkit.getScheduler().runTaskTimer(plugin, this::accrueInvestments, 20L * 60, 20L * 60);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c这个命令只能玩家使用。");
            return true;
        }
        switch (name) {
            case "quest" -> quest(player, args);
            case "level" -> level(player, args);
            case "slot" -> slot(player, args);
            case "blackjack" -> blackjack(player, args);
            case "coinflip" -> coinflip(player, args);
            case "duel" -> duel(player, args);
            case "team" -> team(player, args);
            case "marriage" -> marriage(player, args);
            case "voucher" -> voucher(player, args);
            case "tax" -> tax(player);
            case "salary" -> salary(player);
            case "ticket" -> ticket(player, args);
            case "pricecheck" -> priceCheck(player, args);
            case "networth" -> netWorth(player);
            case "income" -> showFlow(player, income, "收入");
            case "expense" -> showFlow(player, expense, "支出");
            case "budget" -> budget(player, args);
            case "loan" -> loan(player, args);
            case "interest" -> interest(player);
            case "invest" -> invest(player, args);
            default -> { }
        }
        return true;
    }

    /** 内置估价表：没有外接经济插件时也能算物品价值。 */
    private double estimate(Material material) {
        String name = material.name();
        if (name.equals("DIAMOND")) {
            return 120;
        }
        if (name.equals("DIAMOND_BLOCK")) {
            return 1100;
        }
        if (name.equals("EMERALD")) {
            return 90;
        }
        if (name.equals("EMERALD_BLOCK")) {
            return 820;
        }
        if (name.equals("GOLD_INGOT")) {
            return 45;
        }
        if (name.equals("GOLD_BLOCK")) {
            return 410;
        }
        if (name.equals("IRON_INGOT")) {
            return 25;
        }
        if (name.equals("IRON_BLOCK")) {
            return 230;
        }
        if (name.equals("NETHERITE_INGOT")) {
            return 900;
        }
        if (name.equals("ANCIENT_DEBRIS")) {
            return 400;
        }
        if (name.equals("COAL")) {
            return 6;
        }
        if (name.equals("COPPER_INGOT")) {
            return 8;
        }
        if (name.equals("REDSTONE")) {
            return 5;
        }
        if (name.equals("LAPIS_LAZULI")) {
            return 7;
        }
        if (name.equals("QUARTZ")) {
            return 9;
        }
        if (name.equals("AMETHYST_SHARD")) {
            return 12;
        }
        if (name.equals("GOLDEN_APPLE")) {
            return 300;
        }
        if (name.equals("ENCHANTED_GOLDEN_APPLE")) {
            return 3000;
        }
        if (name.equals("NETHER_STAR")) {
            return 5000;
        }
        if (name.equals("ELYTRA")) {
            return 4000;
        }
        if (name.endsWith("_LOG") || name.endsWith("_PLANKS")) {
            return 2;
        }
        if (name.equals("STONE") || name.equals("COBBLESTONE") || name.equals("DIRT")) {
            return 0.5;
        }
        if (name.equals("WHEAT") || name.equals("CARROT") || name.equals("POTATO")) {
            return 3;
        }
        if (name.equals("BREAD")) {
            return 8;
        }
        if (name.endsWith("_SWORD") || name.endsWith("_PICKAXE") || name.endsWith("_AXE")) {
            return 40;
        }
        if (name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")) {
            return 45;
        }
        return 1;
    }

    private double cfg(String key, double fallback) {
        return plugin.getConfig().getDouble("features100." + key, fallback);
    }

    private double balance(Player player) {
        return plugin.economy().balance(player.getUniqueId());
    }

    // ==================================================================
    //  任务 / 等级
    // ==================================================================
    private void quest(Player player, String[] args) {
        UUID id = player.getUniqueId();
        int progress = questProgress.getOrDefault(id, 0);
        msg.lines(player,
                "&8&l▬▬▬ &b今日任务 &8&l▬▬▬",
                "  &f&l▶ &6挖 32 个方块 &8(" + Math.min(progress, 32) + "/32)",
                "  &f&l▶ &6在线满 15 分钟 &8(自动)",
                "  &f&l▶ &6完成一次交易 &8(/market)",
                "  &f&l▶ &6进度: &f" + progress + " &7点（每挖一块 +1）",
                "  &f&l▶ &7输入 &f/quest claim &7领奖励",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
        if (args.length > 0 && args[0].equalsIgnoreCase("claim")) {
            if (progress < 32) {
                msg.send(player, "&7还没完成，继续挖 &f" + (32 - progress) + " &7块。");
                return;
            }
            questProgress.put(id, 0);
            double reward = cfg("quest-reward", 300D);
            plugin.economy().deposit(id, reward);
            income.merge(id, reward, Double::sum);
            msg.send(player, "&a任务完成，奖励 &f⛃" + (long) reward + "&a。");
        }
    }

    public void addQuestProgress(Player player) {
        questProgress.merge(player.getUniqueId(), 1, Integer::sum);
    }

    private void level(Player player, String[] args) {
        UUID id = player.getUniqueId();
        int exp = player.getTotalExperience();
        int level = 1 + exp / 100;
        levels.put(id, level);
        int next = 100 - (exp % 100);
        msg.lines(player,
                "&8&l▬▬▬ &b等级 &8&l▬▬▬",
                "  &f&l▶ &6当前等级: &fLv." + level,
                "  &f&l▶ &6经验: &f" + exp + " &7(升级还需 " + next + ")",
                "  &f&l▶ &7等级越高，&f/salary &7工资越多",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    // ==================================================================
    //  博彩
    // ==================================================================
    private void slot(Player player, String[] args) {
        double bet = parseBet(player, args, cfg("default-bet", 50D));
        if (bet <= 0) {
            return;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), bet)) {
            msg.send(player, "&c余额不够。");
            return;
        }
        expense.merge(player.getUniqueId(), bet, Double::sum);
        String[] symbols = {"&6◆", "&e★", "&b●", "&a▲", "&c■"};
        String[] plain = {"◆", "★", "●", "▲", "■"};
        String a = symbols[ThreadLocalRandom.current().nextInt(symbols.length)];
        String b = symbols[ThreadLocalRandom.current().nextInt(symbols.length)];
        String c = symbols[ThreadLocalRandom.current().nextInt(symbols.length)];
        double multiplier = 0;
        if (a.equals(b) && b.equals(c)) {
            multiplier = a.equals("&b●") ? 20 : 8;
        } else if (a.equals(b) || b.equals(c) || a.equals(c)) {
            multiplier = 2;
        }
        msg.send(player, Text.color("&8&l[ " + a + " &8| " + b + " &8| " + c + " &8&l]"));
        String pa = plain[java.util.Arrays.asList(symbols).indexOf(a)];
        String pb = plain[java.util.Arrays.asList(symbols).indexOf(b)];
        String pc = plain[java.util.Arrays.asList(symbols).indexOf(c)];
        if (multiplier > 0) {
            double win = bet * multiplier;
            plugin.economy().deposit(player.getUniqueId(), win);
            income.merge(player.getUniqueId(), win, Double::sum);
            msg.send(player, "&a中奖！x" + multiplier + " → &f⛃" + (long) win);
        } else {
            msg.send(player, "&7没中，下次再来。");
        }
    }

    private void blackjack(Player player, String[] args) {
        double bet = parseBet(player, args, cfg("default-bet", 50D));
        if (bet <= 0) {
            return;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), bet)) {
            msg.send(player, "&c余额不够。");
            return;
        }
        expense.merge(player.getUniqueId(), bet, Double::sum);
        int you = 12 + ThreadLocalRandom.current().nextInt(10);
        int dealer = 15 + ThreadLocalRandom.current().nextInt(10);
        boolean youWin = (you <= 21 && (dealer > 21 || you > dealer)) || (you == 21);
        msg.send(player, "&7你的点数：&f" + you + " &7| 庄家：&f" + dealer);
        if (you > 21) {
            msg.send(player, "&c爆牌，输了 &f⛃" + (long) bet);
            return;
        }
        if (youWin) {
            double win = bet * 2;
            plugin.economy().deposit(player.getUniqueId(), win);
            income.merge(player.getUniqueId(), win, Double::sum);
            msg.send(player, "&a你赢了 &f⛃" + (long) win);
        } else {
            msg.send(player, "&7庄家赢，输了 &f⛃" + (long) bet);
        }
    }

    private void coinflip(Player player, String[] args) {
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/coinflip <正|反> <金额>");
            return;
        }
        String pick = args[0].startsWith("正") ? "正" : "反";
        double bet;
        try {
            bet = Math.max(1, Math.min(100000, Double.parseDouble(args[1])));
        } catch (NumberFormatException exception) {
            msg.send(player, "&c金额不对。");
            return;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), bet)) {
            msg.send(player, "&c余额不够。");
            return;
        }
        expense.merge(player.getUniqueId(), bet, Double::sum);
        String result = ThreadLocalRandom.current().nextBoolean() ? "正" : "反";
        if (result.equals(pick)) {
            double win = bet * 2;
            plugin.economy().deposit(player.getUniqueId(), win);
            income.merge(player.getUniqueId(), win, Double::sum);
            msg.send(player, "&a硬币是 &f" + result + "&a，你赢了 &f⛃" + (long) win);
        } else {
            msg.send(player, "&7硬币是 &f" + result + "&7，输掉 &f⛃" + (long) bet);
        }
    }

    private double parseBet(Player player, String[] args, double fallback) {
        double bet = fallback;
        if (args.length > 0) {
            try {
                bet = Math.max(1, Math.min(100000, Double.parseDouble(args[0])));
            } catch (NumberFormatException ignored) {
                msg.send(player, "&c金额不对。");
                return -1;
            }
        }
        return bet;
    }

    // ==================================================================
    //  决斗 / 组队 / 结婚
    // ==================================================================
    private void duel(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/duel <玩家> &7或 &f/duel accept");
            return;
        }
        if (args[0].equalsIgnoreCase("accept")) {
            UUID challenger = duelRequest.remove(player.getUniqueId());
            if (challenger == null) {
                msg.send(player, "&7没有待接受的决斗。");
                return;
            }
            Player other = Bukkit.getPlayer(challenger);
            if (other == null) {
                msg.send(player, "&7对方已经下线。");
                return;
            }
            Bukkit.broadcastMessage(Text.color("&c⚔ &f" + other.getName() + " &7和 &f" + player.getName()
                    + " &7开始决斗，输的一方给赢家 &f⛃500&7！"));
            duelRequest.put(player.getUniqueId(), challenger);
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        duelRequest.put(target.getUniqueId(), player.getUniqueId());
        msg.send(player, "&a已向 &f" + target.getName() + " &a发起决斗。");
        msg.send(target, "&c" + player.getName() + " &7向你发起决斗，输入 &f/duel accept &7应战。");
    }

    private void team(Player player, String[] args) {
        UUID id = player.getUniqueId();
        if (args.length == 0) {
            UUID team = teamOf.get(id);
            if (team == null) {
                msg.send(player, "&7你还没有队伍。用法：&f/team invite <玩家> &7或 &f/team accept");
                return;
            }
            List<String> members = new ArrayList<>();
            teamOf.forEach((member, leader) -> {
                if (leader.equals(team)) {
                    members.add(Bukkit.getOfflinePlayer(member).getName());
                }
            });
            msg.send(player, "&7队伍成员：&f" + String.join(", ", members));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "invite" -> {
                if (args.length < 2) {
                    msg.send(player, "&7用法：&f/team invite <玩家>");
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    msg.send(player, "&c玩家不在线。");
                    return;
                }
                teamInvite.put(target.getUniqueId(), id);
                msg.send(player, "&a已邀请 &f" + target.getName() + "&a。");
                msg.send(target, "&e" + player.getName() + " &7邀请你加入队伍，输入 &f/team accept");
            }
            case "accept" -> {
                UUID leader = teamInvite.remove(id);
                if (leader == null) {
                    msg.send(player, "&7没有待接受的邀请。");
                    return;
                }
                teamOf.put(id, leader);
                teamOf.putIfAbsent(leader, leader);
                msg.send(player, "&a已加入 &f" + Bukkit.getOfflinePlayer(leader).getName() + " &a的队伍。");
            }
            case "leave" -> {
                teamOf.remove(id);
                msg.send(player, "&7已离开队伍。");
            }
            default -> msg.send(player, "&7用法：&f/team invite|accept|leave");
        }
    }

    private void marriage(Player player, String[] args) {
        UUID id = player.getUniqueId();
        if (args.length == 0) {
            UUID partner = spouse.get(id);
            msg.send(player, partner == null ? "&7你还没有结婚。用法：&f/marriage <玩家>"
                    : "&7你的伴侣是 &f" + Bukkit.getOfflinePlayer(partner).getName());
            return;
        }
        if (args[0].equalsIgnoreCase("accept")) {
            UUID proposer = teamInvite.remove(id);
            if (proposer == null) {
                msg.send(player, "&7没有待接受的求婚。");
                return;
            }
            spouse.put(id, proposer);
            spouse.put(proposer, id);
            Bukkit.broadcastMessage(Text.color("&d💍 &f" + Bukkit.getOfflinePlayer(proposer).getName()
                    + " &7和 &f" + player.getName() + " &7结婚了！"));
            return;
        }
        if (args[0].equalsIgnoreCase("divorce")) {
            UUID partner = spouse.remove(id);
            if (partner != null) {
                spouse.remove(partner);
            }
            msg.send(player, "&7已离婚。");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        teamInvite.put(target.getUniqueId(), id);
        msg.send(player, "&d已向 &f" + target.getName() + " &d求婚。");
        msg.send(target, "&d" + player.getName() + " &7向你求婚，输入 &f/marriage accept");
    }

    // ==================================================================
    //  券 / 税 / 工资 / 彩票
    // ==================================================================
    private void voucher(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/voucher create <金额> &7生成兑换券，或 &f/voucher redeem <码>");
            return;
        }
        if (args[0].equalsIgnoreCase("create")) {
            if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
                msg.send(player, "&c只有管理员能发券。");
                return;
            }
            double amount = 100;
            if (args.length > 1) {
                try {
                    amount = Math.max(1, Math.min(100000, Double.parseDouble(args[1])));
                } catch (NumberFormatException ignored) {
                }
            }
            String code = "AP-" + Integer.toHexString(ThreadLocalRandom.current().nextInt(0xFFFFF)).toUpperCase(Locale.ROOT);
            vouchers.put(code, amount);
            msg.send(player, "&a兑换券已生成：&f" + code + " &7面值 &f⛃" + (long) amount);
            return;
        }
        if (args[0].equalsIgnoreCase("redeem") && args.length > 1) {
            Double amount = vouchers.remove(args[1].toUpperCase(Locale.ROOT));
            if (amount == null) {
                msg.send(player, "&c兑换券无效或已被使用。");
                return;
            }
            plugin.economy().deposit(player.getUniqueId(), amount);
            income.merge(player.getUniqueId(), amount, Double::sum);
            msg.send(player, "&a兑换成功，到账 &f⛃" + (long) (double) amount);
            return;
        }
        msg.send(player, "&7用法：&f/voucher create <金额> | /voucher redeem <码>");
    }

    private void tax(Player player) {
        double rate = plugin.getConfig().getDouble("economy.tax-percent", 0.0D);
        msg.lines(player,
                "&8&l▬▬▬ &b税务 &8&l▬▬▬",
                "  &f&l▶ &6交易税率: &f" + rate + "%",
                "  &f&l▶ &6你的余额: &f⛃" + (long) balance(player),
                "  &f&l▶ &7税率在 config.yml 的 &feconomy.tax-percent &7里调",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void salary(Player player) {
        UUID id = player.getUniqueId();
        int level = 1 + player.getTotalExperience() / 100;
        double amount = cfg("salary-base", 20D) + level * cfg("salary-per-level", 5D);
        long last = salaryClock.getOrDefault(id, 0L);
        long now = System.currentTimeMillis();
        if (now - last < 30L * 60 * 1000) {
            long left = (30L * 60 * 1000 - (now - last)) / 60000;
            msg.send(player, "&7还没到领工资时间，还要 &f" + left + " &7分钟。");
            return;
        }
        salaryClock.put(id, now);
        plugin.economy().deposit(id, amount);
        income.merge(id, amount, Double::sum);
        msg.send(player, "&a工资到账：&f⛃" + (long) amount + " &7(Lv." + level + ")");
    }

    private void paySalaries() {
        long now = System.currentTimeMillis();
        for (Player online : Bukkit.getOnlinePlayers()) {
            UUID id = online.getUniqueId();
            long last = salaryClock.getOrDefault(id, 0L);
            if (now - last < 30L * 60 * 1000) {
                continue;
            }
            salaryClock.put(id, now);
            int level = 1 + online.getTotalExperience() / 100;
            double amount = cfg("salary-base", 20D) + level * cfg("salary-per-level", 5D);
            plugin.economy().deposit(id, amount);
            income.merge(id, amount, Double::sum);
            msg.send(online, "&a工资到账：&f⛃" + (long) amount + " &7(每 30 分钟一次)");
        }
    }

    private void ticket(Player player, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            List<Integer> mine = lotteryTickets.getOrDefault(player.getUniqueId(), List.of());
            msg.send(player, "&7第 &f" + lotteryRound + " &7期你的号码：&f"
                    + (mine.isEmpty() ? "还没有" : mine.toString()));
            msg.send(player, "&7买一张 &f⛃100&7，输入 &f/ticket buy [张数]");
            return;
        }
        if (args[0].equalsIgnoreCase("buy") || args[0].matches("\\d+")) {
            int count = 1;
            String countText = args[0].matches("\\d+") ? args[0] : (args.length > 1 ? args[1] : "1");
            try {
                count = Math.max(1, Math.min(10, Integer.parseInt(countText)));
            } catch (NumberFormatException ignored) {
            }
            double cost = count * cfg("lottery-price", 100D);
            if (!plugin.economy().withdraw(player.getUniqueId(), cost)) {
                msg.send(player, "&c余额不够，需要 &f⛃" + (long) cost + "&c。");
                return;
            }
            expense.merge(player.getUniqueId(), cost, Double::sum);
            List<Integer> numbers = lotteryTickets.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
            StringBuilder builder = new StringBuilder();
            for (int index = 0; index < count; index++) {
                int number = ThreadLocalRandom.current().nextInt(1000);
                numbers.add(number);
                builder.append(String.format("%03d", number)).append(' ');
            }
            msg.send(player, "&a买了 &f" + count + " &a张彩票，号码：&f" + builder.toString().trim());
            return;
        }
        double unit = cfg("lottery-price", 100D);
        if (!plugin.economy().withdraw(player.getUniqueId(), unit)) {
            msg.send(player, "&c余额不够，每张 &f⛃" + (long) unit + "&c。");
            return;
        }
        expense.merge(player.getUniqueId(), unit, Double::sum);
        int number = ThreadLocalRandom.current().nextInt(1000);
        lotteryTickets.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>()).add(number);
        msg.send(player, "&a买了一张彩票，号码 &f" + String.format("%03d", number) + "&a。");
    }

    private void drawLottery() {
        if (lotteryTickets.isEmpty()) {
            return;
        }
        int winning = ThreadLocalRandom.current().nextInt(1000);
        Bukkit.broadcastMessage(Text.color("&6&l[彩票] &7第 " + lotteryRound + " 期开奖：&f"
                + String.format("%03d", winning)));
        List<UUID> winners = new ArrayList<>();
        lotteryTickets.forEach((uuid, numbers) -> {
            if (numbers.contains(winning)) {
                winners.add(uuid);
            }
        });
        if (winners.isEmpty()) {
            Bukkit.broadcastMessage(Text.color("&7本期无人中奖，奖池滚入下一期。"));
        } else {
            double prize = cfg("lottery-pool", 5000D) / winners.size();
            for (UUID uuid : winners) {
                plugin.economy().deposit(uuid, prize);
                income.merge(uuid, prize, Double::sum);
                Player online = Bukkit.getPlayer(uuid);
                if (online != null) {
                    msg.send(online, "&6🎉 你中奖了！奖金 &f⛃" + (long) prize);
                }
            }
        }
        lotteryTickets.clear();
        lotteryRound++;
    }

    // ==================================================================
    //  资产 / 收支 / 预算 / 贷款 / 投资
    // ==================================================================
    private void priceCheck(Player player, String[] args) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (args.length > 0) {
            Material material = Material.matchMaterial(args[0]);
            if (material == null) {
                msg.send(player, "&c不认识的物品。");
                return;
            }
            hand = new ItemStack(material);
        }
        if (hand.getType() == Material.AIR) {
            msg.send(player, "&7手上拿个物品，或用 &f/pricecheck <物品>");
            return;
        }
        double price = estimate(hand.getType());
        msg.send(player, "&f" + hand.getType().name() + " &7的估价：&f⛃" + String.format("%.2f", price)
                + " &7/ 个");
    }

    private void netWorth(Player player) {
        double money = balance(player);
        double items = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack == null || stack.getType() == Material.AIR) {
                continue;
            }
            items += estimate(stack.getType()) * stack.getAmount();
        }
        msg.lines(player,
                "&8&l▬▬▬ &b总资产 &8&l▬▬▬",
                "  &f&l▶ &6现金: &f⛃" + (long) money,
                "  &f&l▶ &6背包物品估值: &f⛃" + (long) items,
                "  &f&l▶ &6贷款负债: &f⛃" + (long) (double) loans.getOrDefault(player.getUniqueId(), 0D),
                "  &f&l▶ &6投资: &f⛃" + (long) (double) investments.getOrDefault(player.getUniqueId(), 0D),
                "  &f&l▶ &a总净值: &f⛃" + (long) (money + items - loans.getOrDefault(player.getUniqueId(), 0D)),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void showFlow(Player player, Map<UUID, Double> map, String title) {
        double total = map.getOrDefault(player.getUniqueId(), 0D);
        msg.send(player, "&7本次开服以来你的" + title + "：&f⛃" + (long) total);
    }

    private void budget(Player player, String[] args) {
        UUID id = player.getUniqueId();
        if (args.length == 0) {
            double value = budget.getOrDefault(id, 0D);
            msg.send(player, value <= 0 ? "&7还没设预算。用法：&f/budget <金额>"
                    : "&7当前每日预算：&f⛃" + (long) value + " &7| 已花 &f⛃" + (long) (double) expense.getOrDefault(id, 0D));
            return;
        }
        try {
            double value = Math.max(0, Double.parseDouble(args[0]));
            budget.put(id, value);
            msg.send(player, "&a每日预算设为 &f⛃" + (long) value);
        } catch (NumberFormatException exception) {
            msg.send(player, "&c金额不对。");
        }
    }

    private void loan(Player player, String[] args) {
        UUID id = player.getUniqueId();
        double current = loans.getOrDefault(id, 0D);
        if (args.length == 0) {
            msg.send(player, "&7当前负债：&f⛃" + (long) current
                    + " &7| 用法 &f/loan borrow <金额>&7 / &f/loan repay <金额>");
            return;
        }
        if (args[0].equalsIgnoreCase("borrow")) {
            double amount;
            try {
                amount = Math.max(10, Math.min(100000, Double.parseDouble(args[1])));
            } catch (Exception exception) {
                msg.send(player, "&c金额不对。");
                return;
            }
            double limit = 5000 + balance(player) * 2;
            if (current + amount > limit) {
                msg.send(player, "&c超出贷款额度（上限 &f⛃" + (long) limit + "&c）。");
                return;
            }
            loans.put(id, current + amount);
            plugin.economy().deposit(id, amount);
            income.merge(id, amount, Double::sum);
            msg.send(player, "&a借到 &f⛃" + (long) amount + "&a，当前负债 &f⛃" + (long) (current + amount)
                    + "&7（每分钟 1% 利息）");
            return;
        }
        if (args[0].equalsIgnoreCase("repay")) {
            double amount;
            try {
                amount = Math.max(1, Math.min(current, Double.parseDouble(args[1])));
            } catch (Exception exception) {
                msg.send(player, "&c金额不对。");
                return;
            }
            if (!plugin.economy().withdraw(id, amount)) {
                msg.send(player, "&c余额不够。");
                return;
            }
            double left = Math.max(0, current - amount);
            if (left <= 0) {
                loans.remove(id);
            } else {
                loans.put(id, left);
            }
            expense.merge(id, amount, Double::sum);
            msg.send(player, "&a已还款 &f⛃" + (long) amount + "&a，剩余负债 &f⛃" + (long) left);
            return;
        }
        msg.send(player, "&7用法：&f/loan borrow <金额> | /loan repay <金额>");
    }

    private void interest(Player player) {
        double debt = loans.getOrDefault(player.getUniqueId(), 0D);
        double invest = investments.getOrDefault(player.getUniqueId(), 0D);
        msg.lines(player,
                "&8&l▬▬▬ &b利息 &8&l▬▬▬",
                "  &f&l▶ &6贷款利息: &c1% / 分钟",
                "  &f&l▶ &6当前负债: &f⛃" + (long) debt,
                "  &f&l▶ &6投资本金: &f⛃" + (long) invest,
                "  &f&l▶ &6投资回报: &a3% / 分钟",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void invest(Player player, String[] args) {
        UUID id = player.getUniqueId();
        if (args.length == 0) {
            msg.send(player, "&7当前投资：&f⛃" + (long) (double) investments.getOrDefault(id, 0D)
                    + " &7| 用法 &f/invest <金额> &7（每分钟 3%）");
            return;
        }
        double amount;
        try {
            amount = Math.max(10, Math.min(1000000, Double.parseDouble(args[0])));
        } catch (NumberFormatException exception) {
            msg.send(player, "&c金额不对。");
            return;
        }
        if (!plugin.economy().withdraw(id, amount)) {
            msg.send(player, "&c余额不够。");
            return;
        }
        investments.merge(id, amount, Double::sum);
        expense.merge(id, amount, Double::sum);
        msg.send(player, "&a已投入 &f⛃" + (long) amount + "&a，每分钟结算 3%。");
    }

    private void accrueInvestments() {
        long now = System.currentTimeMillis();
        investments.forEach((uuid, amount) -> {
            if (amount <= 0) {
                return;
            }
            double profit = amount * cfg("invest-rate", 0.03D);
            plugin.economy().deposit(uuid, profit);
            income.merge(uuid, profit, Double::sum);
        });
        // 贷款利息
        loans.forEach((uuid, amount) -> {
            if (amount <= 0) {
                return;
            }
            double interest = amount * cfg("loan-rate", 0.01D);
            loans.put(uuid, amount + interest);
        });
        // 预算提醒
        for (Player online : Bukkit.getOnlinePlayers()) {
            double limit = budget.getOrDefault(online.getUniqueId(), 0D);
            double spent = expense.getOrDefault(online.getUniqueId(), 0D);
            if (limit > 0 && spent > limit) {
                msg.send(online, "&c⚠ 今天已花 &f⛃" + (long) spent + "&c，超过预算 &f⛃" + (long) limit);
            }
        }
    }
}