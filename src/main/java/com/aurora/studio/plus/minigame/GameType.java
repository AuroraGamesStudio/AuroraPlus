package com.aurora.studio.plus.minigame;

import org.bukkit.Material;

/** 内置小游戏类型（同一套引擎，不同规则）。 */
public enum GameType {

    SPLEEF("雪块坠落", "挖掉脚下的方块，让别人掉下去", Material.SNOW_BLOCK, 2, 16),
    TNTRUN("TNT 跑酷", "站过的方块会消失，别停", Material.TNT, 2, 16),
    SUMO("相扑", "把对手打下擂台，不能用武器", Material.SLIME_BALL, 2, 12),
    PARKOUR("跑酷", "从起点跑到终点，掉下去重来", Material.FEATHER, 1, 16),
    LMS("生存竞技", "最后活着的人赢", Material.IRON_SWORD, 2, 16),
    KOTH("占点之王", "站在中心区域累计 30 秒", Material.BEACON, 2, 16),
    OITC("一箭封喉", "弓箭一击必杀", Material.BOW, 2, 16),
    TNT_TAG("TNT 捉人", "被点到的人变 TNT，倒计时结束爆炸", Material.TNT_MINECART, 2, 16),
    MUSICAL_CHAIRS("抢椅子", "音乐停时必须坐下，没椅子淘汰", Material.OAK_STAIRS, 2, 12),
    HOT_POTATO("烫手山芋", "手里的土豆会爆炸，打人传出去", Material.POTATO, 2, 12),
    RED_LIGHT("一二三木头人", "绿灯前进，红灯停下，走到终点", Material.REDSTONE_LAMP, 1, 16),
    SNOWBALL("雪球大战", "两队互砸雪球，被砸中淘汰", Material.SNOWBALL, 4, 16),
    HIDE_SEEK("躲猫猫", "躲 20 秒，被抓到就淘汰", Material.OAK_LEAVES, 2, 16),
    DUEL("决斗", "1v1 单挑，赢的人留下", Material.SHIELD, 2, 2),
    DEATH_RUN("岩浆上涨", "岩浆不断上升，跑到最高处", Material.LAVA_BUCKET, 2, 16),
    PILLARS("生存柱", "脚下的柱子会消失，最后站着的人赢", Material.SANDSTONE, 2, 16),
    BEDWARS("起床战争", "拆掉敌队的床，再把他们全部淘汰", Material.RED_BED, 2, 8),
    LUCKY_PILLARS("幸运支柱", "站在柱子上，每 8 秒天降一个随机道具", Material.SPONGE, 2, 16),
    WATER_CUBE("心跳水立方", "从高台跳进水池，偏了就直接淘汰", Material.WATER_BUCKET, 1, 16),
    GOST("Gost 生化", "鬼抓人 / CF 生化：母体鬼感染人类，人类活到最后", Material.ROTTEN_FLESH, 2, 16);

    private final String display;
    private final String description;
    private final Material icon;
    private final int minPlayers;
    private final int maxPlayers;

    GameType(String display, String description, Material icon, int minPlayers, int maxPlayers) {
        this.display = display;
        this.description = description;
        this.icon = icon;
        this.minPlayers = minPlayers;
        this.maxPlayers = maxPlayers;
    }

    public String display() {
        return display;
    }

    public String description() {
        return description;
    }

    public Material icon() {
        return icon;
    }

    public int minPlayers() {
        return minPlayers;
    }

    public int maxPlayers() {
        return maxPlayers;
    }

    /** 掉出场地就算淘汰的玩法。 */
    public boolean fallEliminates() {
        return switch (this) {
            case SPLEEF, TNTRUN, SUMO, PILLARS, DEATH_RUN, HIDE_SEEK, KOTH, LUCKY_PILLARS -> true;
            default -> false;
        };
    }

    public static GameType parse(String raw) {
        for (GameType type : values()) {
            if (type.name().equalsIgnoreCase(raw)) {
                return type;
            }
        }
        return null;
    }
}