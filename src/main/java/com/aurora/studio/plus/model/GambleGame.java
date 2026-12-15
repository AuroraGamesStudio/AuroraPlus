package com.aurora.studio.plus.model;

import org.bukkit.Material;

import java.util.List;

/**
 * 十种游戏内博彩玩法。所有玩法只使用服务器虚拟货币，现实中禁止赌博。
 */
public enum GambleGame {

    COIN("coin", "猜硬币", Material.GOLD_NUGGET,
            "庄家抛一枚硬币，猜中正反面赔 2 倍。",
            List.of(new Choice("heads", "正面"), new Choice("tails", "反面"))),
    BIG_SMALL("bigsmall", "猜大小", Material.BONE,
            "两颗骰子点数相加：8-12 为大，2-6 为小，7 点庄家通吃。猜中赔 2 倍。",
            List.of(new Choice("big", "大（8-12）"), new Choice("small", "小（2-6）"))),
    ODD_EVEN("oddeven", "猜单双", Material.SLIME_BALL,
            "两颗骰子点数相加，猜单双，猜中赔 2 倍。",
            List.of(new Choice("odd", "单"), new Choice("even", "双"))),
    ROULETTE("roulette", "轮盘红黑", Material.RED_DYE,
            "0-36 号轮盘，红黑各 18 个号码，0 为绿色通杀。猜中颜色赔 2 倍。",
            List.of(new Choice("red", "红"), new Choice("black", "黑"))),
    LUCKY_NUMBER("lucky", "幸运数字", Material.ENDER_EYE,
            "从 0-9 中选一个数字，命中赔 8 倍。",
            List.of(new Choice("0", "0"), new Choice("1", "1"), new Choice("2", "2"),
                    new Choice("3", "3"), new Choice("4", "4"), new Choice("5", "5"),
                    new Choice("6", "6"), new Choice("7", "7"), new Choice("8", "8"),
                    new Choice("9", "9"))),
    DICE_DUEL("dice", "骰子比大小", Material.PLAYER_HEAD,
            "你与庄家各掷一颗骰子，点数大者获胜，平局庄家赢。赔 2 倍。",
            List.of()),
    SLOTS("slots", "老虎机", Material.CHEST,
            "三个转盘：三个图案相同赔 10 倍，两个相同赔 2 倍。",
            List.of()),
    BLACKJACK("blackjack", "幸运21点", Material.PAPER,
            "双方各发两张牌（1-10），点数更接近 21 点者获胜，爆点或平局算输。赔 2 倍。",
            List.of()),
    RPS("rps", "石头剪刀布", Material.SHEARS,
            "石头胜剪刀、剪刀胜布、布胜石头；平局退回本金，获胜赔 2 倍。",
            List.of(new Choice("rock", "石头"), new Choice("scissors", "剪刀"), new Choice("paper", "布"))),
    HIGH_LOW("highlow", "高低猜", Material.COMPARATOR,
            "翻出一张 1-13 的牌，猜大于 7 或小于 7；7 点庄家赢。猜中赔 2 倍。",
            List.of(new Choice("high", "大于 7"), new Choice("low", "小于 7")));

    public record Choice(String id, String label) {
    }

    private final String id;
    private final String displayName;
    private final Material material;
    private final String rules;
    private final List<Choice> choices;

    GambleGame(String id, String displayName, Material material, String rules, List<Choice> choices) {
        this.id = id;
        this.displayName = displayName;
        this.material = material;
        this.rules = rules;
        this.choices = choices;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public Material material() {
        return material;
    }

    public String rules() {
        return rules;
    }

    public List<Choice> choices() {
        return choices;
    }

    public boolean needsChoice() {
        return !choices.isEmpty();
    }

    public static GambleGame byId(String id) {
        if (id == null) {
            return null;
        }
        for (GambleGame game : values()) {
            if (game.id.equalsIgnoreCase(id)) {
                return game;
            }
        }
        return null;
    }
}
