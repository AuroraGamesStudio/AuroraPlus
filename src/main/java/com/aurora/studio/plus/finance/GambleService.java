package com.aurora.studio.plus.finance;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.GambleGame;
import com.aurora.studio.plus.model.RecordType;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 游戏内博彩：十种玩法，全部使用虚拟货币，现实赌博违法且有害。
 */
public final class GambleService {

    private static final String[] SLOT_SYMBOLS = {"7", "钻石", "铃铛", "樱桃", "金币"};

    public record Outcome(boolean win, boolean tie, double payout, String detail) {
    }

    private final AuroraPlusPlugin plugin;

    public GambleService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.configs().gambleEnabled();
    }

    public List<GambleGame> games() {
        return List.of(GambleGame.values());
    }

    public Outcome play(Player player, GambleGame game, double bet, String choice) {
        if (!enabled()) {
            player.sendMessage(plugin.messages().prefixed("finance.gamble.disabled"));
            return null;
        }
        double min = plugin.configs().gambleMinBet();
        double max = plugin.configs().gambleMaxBet();
        if (bet < min || bet > max || Double.isNaN(bet) || Double.isInfinite(bet)) {
            player.sendMessage(plugin.messages().prefixed("finance.gamble.range",
                    "min", plugin.economy().format(min),
                    "max", plugin.economy().format(max)));
            return null;
        }
        if (game.needsChoice() && !validChoice(game, choice)) {
            player.sendMessage(plugin.messages().prefixed("finance.gamble.invalid-choice"));
            return null;
        }
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), bet)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(bet),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return null;
        }
        if (!economy.withdraw(player.getUniqueId(), bet)) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return null;
        }
        Outcome outcome = resolve(game, bet, choice);
        plugin.records().log(RecordType.GAMBLE_BET, player.getUniqueId(), player.getName(),
                null, null, game.id(), 1, bet, plugin.economies().defaultCurrency().id(),
                game.displayName() + " 下注");
        if (outcome.payout() > 0.0D) {
            economy.deposit(player.getUniqueId(), outcome.payout());
            plugin.records().log(RecordType.GAMBLE_WIN, player.getUniqueId(), player.getName(),
                    null, null, game.id(), 1, outcome.payout(),
                    plugin.economies().defaultCurrency().id(),
                    game.displayName() + " " + outcome.detail());
        }
        String key = outcome.win() ? "finance.gamble.win"
                : outcome.tie() ? "finance.gamble.tie" : "finance.gamble.lose";
        player.sendMessage(plugin.messages().prefixed(key,
                "game", game.displayName(),
                "bet", economy.format(bet),
                "payout", economy.format(outcome.payout()),
                "detail", outcome.detail()));
        return outcome;
    }

    private boolean validChoice(GambleGame game, String choice) {
        if (choice == null) {
            return false;
        }
        for (GambleGame.Choice item : game.choices()) {
            if (item.id().equalsIgnoreCase(choice)) {
                return true;
            }
        }
        return false;
    }

    private Outcome resolve(GambleGame game, double bet, String choice) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double win2 = round(bet * 2.0D);
        switch (game) {
            case COIN: {
                String result = random.nextBoolean() ? "heads" : "tails";
                boolean win = result.equalsIgnoreCase(choice);
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "开出" + (result.equals("heads") ? "正面" : "反面"));
            }
            case BIG_SMALL: {
                int a = random.nextInt(1, 7);
                int b = random.nextInt(1, 7);
                int sum = a + b;
                boolean big = sum >= 8;
                boolean small = sum <= 6;
                boolean win = ("big".equalsIgnoreCase(choice) && big)
                        || ("small".equalsIgnoreCase(choice) && small);
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "骰子 " + a + " + " + b + " = " + sum + (sum == 7 ? "（庄家通吃）" : ""));
            }
            case ODD_EVEN: {
                int a = random.nextInt(1, 7);
                int b = random.nextInt(1, 7);
                int sum = a + b;
                boolean odd = sum % 2 == 1;
                boolean win = ("odd".equalsIgnoreCase(choice) && odd)
                        || ("even".equalsIgnoreCase(choice) && !odd);
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "骰子 " + a + " + " + b + " = " + sum + "（" + (odd ? "单" : "双") + "）");
            }
            case ROULETTE: {
                int number = random.nextInt(37);
                String color = number == 0 ? "green" : (isRed(number) ? "red" : "black");
                boolean win = color.equalsIgnoreCase(choice);
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "开出 " + number + " 号（" + ("green".equals(color) ? "绿" : "red".equals(color) ? "红" : "黑") + "）");
            }
            case LUCKY_NUMBER: {
                int number = random.nextInt(10);
                boolean win = String.valueOf(number).equals(choice);
                return new Outcome(win, false, win ? round(bet * 8.0D) : 0.0D,
                        "开出数字 " + number);
            }
            case DICE_DUEL: {
                int mine = random.nextInt(1, 7);
                int dealer = random.nextInt(1, 7);
                boolean win = mine > dealer;
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "你 " + mine + " 点，庄家 " + dealer + " 点" + (mine == dealer ? "（平局）" : ""));
            }
            case SLOTS: {
                int[] reels = {random.nextInt(5), random.nextInt(5), random.nextInt(5)};
                String detail = "转盘 " + SLOT_SYMBOLS[reels[0]] + " | " + SLOT_SYMBOLS[reels[1]]
                        + " | " + SLOT_SYMBOLS[reels[2]];
                if (reels[0] == reels[1] && reels[1] == reels[2]) {
                    return new Outcome(true, false, round(bet * 10.0D), detail + "（三连）");
                }
                int same = (reels[0] == reels[1] || reels[0] == reels[2] || reels[1] == reels[2]) ? 2 : 0;
                return new Outcome(same > 0, false, same > 0 ? win2 : 0.0D,
                        detail + (same > 0 ? "（两连）" : ""));
            }
            case BLACKJACK: {
                int mine = random.nextInt(1, 11) + random.nextInt(1, 11);
                int dealer = random.nextInt(1, 11) + random.nextInt(1, 11);
                boolean mineBust = mine > 21;
                boolean dealerBust = dealer > 21;
                boolean win = !mineBust && (dealerBust || mine > dealer);
                boolean tie = mine == dealer || (mineBust && dealerBust);
                return new Outcome(win, tie, win ? win2 : tie ? bet : 0.0D,
                        "你 " + mine + " 点，庄家 " + dealer + " 点");
            }
            case RPS: {
                String dealer = switch (random.nextInt(3)) {
                    case 0 -> "rock";
                    case 1 -> "scissors";
                    default -> "paper";
                };
                boolean tie = dealer.equalsIgnoreCase(choice);
                boolean win = !tie && beats(choice, dealer);
                return new Outcome(win, tie, win ? win2 : tie ? bet : 0.0D,
                        "你出 " + label(game, choice) + "，庄家出 " + label(game, dealer));
            }
            case HIGH_LOW: {
                int card = random.nextInt(1, 14);
                boolean win = ("high".equalsIgnoreCase(choice) && card > 7)
                        || ("low".equalsIgnoreCase(choice) && card < 7);
                return new Outcome(win, false, win ? win2 : 0.0D,
                        "翻出 " + card + " 点" + (card == 7 ? "（庄家赢）" : ""));
            }
            default:
                return new Outcome(false, false, 0.0D, "");
        }
    }

    private boolean beats(String mine, String dealer) {
        return ("rock".equalsIgnoreCase(mine) && "scissors".equalsIgnoreCase(dealer))
                || ("scissors".equalsIgnoreCase(mine) && "paper".equalsIgnoreCase(dealer))
                || ("paper".equalsIgnoreCase(mine) && "rock".equalsIgnoreCase(dealer));
    }

    private String label(GambleGame game, String id) {
        for (GambleGame.Choice choice : game.choices()) {
            if (choice.id().equalsIgnoreCase(id)) {
                return choice.label();
            }
        }
        return id;
    }

    private boolean isRed(int number) {
        int[] reds = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36};
        for (int red : reds) {
            if (red == number) {
                return true;
            }
        }
        return false;
    }

    private double round(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }

    public String percent(double rate) {
        return String.format(Locale.ROOT, "%.2f%%", rate * 100.0D);
    }
}
