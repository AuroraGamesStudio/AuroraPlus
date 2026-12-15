package com.aurora.studio.plus.util;

import org.bukkit.Material;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 常用物品的中文名对照表。缺失的物品会退回英文名的可读形式，
 * 因此不会因为版本新增物品而出现空名。
 */
public final class ZhNames {

    private static final Map<String, String> NAMES = new HashMap<>(256);

    private ZhNames() {
    }

    private static void put(String material, String name) {
        NAMES.put(material, name);
    }

    static {
        // 矿物与材料
        put("DIAMOND", "钻石");
        put("EMERALD", "绿宝石");
        put("GOLD_INGOT", "金锭");
        put("IRON_INGOT", "铁锭");
        put("COPPER_INGOT", "铜锭");
        put("NETHERITE_INGOT", "下界合金锭");
        put("NETHERITE_SCRAP", "下界合金碎片");
        put("ANCIENT_DEBRIS", "远古残骸");
        put("GOLD_NUGGET", "金粒");
        put("IRON_NUGGET", "铁粒");
        put("COAL", "煤炭");
        put("CHARCOAL", "木炭");
        put("REDSTONE", "红石");
        put("LAPIS_LAZULI", "青金石");
        put("QUARTZ", "下界石英");
        put("AMETHYST_SHARD", "紫水晶碎片");
        put("ECHO_SHARD", "回响碎片");
        put("FLINT", "燧石");
        put("STICK", "木棍");
        put("STRING", "线");
        put("FEATHER", "羽毛");
        put("LEATHER", "皮革");
        put("RABBIT_HIDE", "兔子皮");
        put("PAPER", "纸");
        put("BOOK", "书");
        put("WRITABLE_BOOK", "书与笔");
        put("WRITTEN_BOOK", "成书");
        put("SLIME_BALL", "黏液球");
        put("MAGMA_CREAM", "岩浆膏");
        put("GUNPOWDER", "火药");
        put("GLOWSTONE_DUST", "荧石粉");
        put("BLAZE_ROD", "烈焰棒");
        put("BLAZE_POWDER", "烈焰粉");
        put("ENDER_PEARL", "末影珍珠");
        put("ENDER_EYE", "末影之眼");
        put("NETHER_STAR", "下界之星");
        put("SHULKER_SHELL", "潜影壳");
        put("PHANTOM_MEMBRANE", "幻翼膜");
        put("NAUTILUS_SHELL", "鹦鹉螺壳");
        put("HEART_OF_THE_SEA", "海洋之心");
        put("TOTEM_OF_UNDYING", "不死图腾");
        put("DRAGON_BREATH", "龙息");
        put("EXPERIENCE_BOTTLE", "附魔之瓶");
        put("FIREWORK_ROCKET", "烟花火箭");
        put("FIREWORK_STAR", "烟火之星");
        put("NAME_TAG", "命名牌");
        put("SADDLE", "鞍");
        put("LEAD", "拴绳");
        put("BONE", "骨头");
        put("BONE_MEAL", "骨粉");
        put("EGG", "鸡蛋");
        put("SUGAR", "糖");
        put("WHEAT", "小麦");
        put("WHEAT_SEEDS", "小麦种子");
        put("HAY_BLOCK", "干草捆");
        put("HONEYCOMB", "蜜脾");
        put("HONEY_BOTTLE", "蜂蜜瓶");
        put("RESIN_CLUMP", "树脂团");
        put("TURTLE_SCUTE", "海龟鳞甲");
        put("ARMADILLO_SCUTE", "犰狳鳞甲");

        // 方块
        put("DIRT", "泥土");
        put("GRASS_BLOCK", "草方块");
        put("STONE", "石头");
        put("COBBLESTONE", "圆石");
        put("DEEPSLATE", "深板岩");
        put("COBBLED_DEEPSLATE", "深板岩圆石");
        put("GRANITE", "花岗岩");
        put("DIORITE", "闪长岩");
        put("ANDESITE", "安山岩");
        put("SAND", "沙子");
        put("RED_SAND", "红沙");
        put("GRAVEL", "沙砾");
        put("CLAY", "黏土");
        put("CLAY_BALL", "黏土球");
        put("BRICK", "红砖");
        put("BRICKS", "砖块");
        put("STONE_BRICKS", "石砖");
        put("OAK_LOG", "橡木原木");
        put("SPRUCE_LOG", "云杉原木");
        put("BIRCH_LOG", "白桦原木");
        put("JUNGLE_LOG", "丛林原木");
        put("ACACIA_LOG", "金合欢原木");
        put("DARK_OAK_LOG", "深色橡木原木");
        put("CHERRY_LOG", "樱花原木");
        put("MANGROVE_LOG", "红树林原木");
        put("PALE_OAK_LOG", "苍白橡木原木");
        put("OAK_PLANKS", "橡木木板");
        put("SPRUCE_PLANKS", "云杉木板");
        put("BIRCH_PLANKS", "白桦木板");
        put("GLASS", "玻璃");
        put("GLASS_PANE", "玻璃板");
        put("SANDSTONE", "砂岩");
        put("OBSIDIAN", "黑曜石");
        put("CRYING_OBSIDIAN", "哭泣的黑曜石");
        put("NETHERRACK", "下界岩");
        put("SOUL_SAND", "灵魂沙");
        put("SOUL_SOIL", "灵魂土");
        put("BASALT", "玄武岩");
        put("BLACKSTONE", "黑石");
        put("END_STONE", "末地石");
        put("PURPUR_BLOCK", "紫珀块");
        put("PRISMARINE", "海晶石");
        put("SEA_LANTERN", "海晶灯");
        put("GLOWSTONE", "荧石");
        put("SHROOMLIGHT", "菌光体");
        put("SPONGE", "海绵");
        put("WET_SPONGE", "湿海绵");
        put("SNOW_BLOCK", "雪块");
        put("ICE", "冰");
        put("PACKED_ICE", "浮冰");
        put("BLUE_ICE", "蓝冰");
        put("MOSS_BLOCK", "苔藓块");
        put("MUD", "泥巴");
        put("SUSPICIOUS_SAND", "可疑的沙子");
        put("SUSPICIOUS_GRAVEL", "可疑的沙砾");
        put("CHEST", "箱子");
        put("TRAPPED_CHEST", "陷阱箱");
        put("BARREL", "木桶");
        put("ENDER_CHEST", "末影箱");
        put("FURNACE", "熔炉");
        put("BLAST_FURNACE", "高炉");
        put("SMOKER", "烟熏炉");
        put("CRAFTING_TABLE", "工作台");
        put("ANVIL", "铁砧");
        put("ENCHANTING_TABLE", "附魔台");
        put("BREWING_STAND", "酿造台");
        put("BEACON", "信标");
        put("CONDUIT", "潮涌核心");
        put("LODESTONE", "磁石");
        put("RESPAWN_ANCHOR", "重生锚");
        put("LECTERN", "讲台");
        put("JUKEBOX", "唱片机");
        put("HOPPER", "漏斗");
        put("DROPPER", "投掷器");
        put("DISPENSER", "发射器");
        put("PISTON", "活塞");
        put("STICKY_PISTON", "黏性活塞");
        put("OBSERVER", "侦测器");
        put("REPEATER", "红石中继器");
        put("COMPARATOR", "红石比较器");
        put("REDSTONE_TORCH", "红石火把");
        put("REDSTONE_LAMP", "红石灯");
        put("REDSTONE_BLOCK", "红石块");
        put("TARGET", "标靶");
        put("DAYLIGHT_DETECTOR", "阳光探测器");
        put("TRIPWIRE_HOOK", "绊线钩");
        put("RAIL", "铁轨");
        put("POWERED_RAIL", "动力铁轨");
        put("DETECTOR_RAIL", "探测铁轨");
        put("ACTIVATOR_RAIL", "激活铁轨");
        put("MINECART", "矿车");
        put("CHEST_MINECART", "运输矿车");
        put("HOPPER_MINECART", "漏斗矿车");
        put("TNT_MINECART", "TNT矿车");
        put("TNT", "TNT");
        put("WHITE_WOOL", "白色羊毛");
        put("WHITE_CONCRETE", "白色混凝土");
        put("WHITE_STAINED_GLASS", "白色染色玻璃");
        put("TERRACOTTA", "陶瓦");
        put("SCAFFOLDING", "脚手架");

        // 工具与武器
        put("WOODEN_SWORD", "木剑");
        put("STONE_SWORD", "石剑");
        put("IRON_SWORD", "铁剑");
        put("GOLDEN_SWORD", "金剑");
        put("DIAMOND_SWORD", "钻石剑");
        put("NETHERITE_SWORD", "下界合金剑");
        put("WOODEN_PICKAXE", "木镐");
        put("STONE_PICKAXE", "石镐");
        put("IRON_PICKAXE", "铁镐");
        put("GOLDEN_PICKAXE", "金镐");
        put("DIAMOND_PICKAXE", "钻石镐");
        put("NETHERITE_PICKAXE", "下界合金镐");
        put("WOODEN_AXE", "木斧");
        put("STONE_AXE", "石斧");
        put("IRON_AXE", "铁斧");
        put("DIAMOND_AXE", "钻石斧");
        put("NETHERITE_AXE", "下界合金斧");
        put("WOODEN_SHOVEL", "木锹");
        put("STONE_SHOVEL", "石锹");
        put("IRON_SHOVEL", "铁锹");
        put("DIAMOND_SHOVEL", "钻石锹");
        put("NETHERITE_SHOVEL", "下界合金锹");
        put("WOODEN_HOE", "木锄");
        put("STONE_HOE", "石锄");
        put("IRON_HOE", "铁锄");
        put("DIAMOND_HOE", "钻石锄");
        put("NETHERITE_HOE", "下界合金锄");
        put("BOW", "弓");
        put("CROSSBOW", "弩");
        put("ARROW", "箭");
        put("SPECTRAL_ARROW", "光灵箭");
        put("TIPPED_ARROW", "药箭");
        put("TRIDENT", "三叉戟");
        put("SHIELD", "盾牌");
        put("FISHING_ROD", "钓鱼竿");
        put("SHEARS", "剪刀");
        put("FLINT_AND_STEEL", "打火石");
        put("BRUSH", "刷子");
        put("ELYTRA", "鞘翅");
        put("TURTLE_HELMET", "海龟壳");
        put("LEATHER_HELMET", "皮革帽子");
        put("LEATHER_CHESTPLATE", "皮革外套");
        put("LEATHER_LEGGINGS", "皮革裤子");
        put("LEATHER_BOOTS", "皮革靴子");
        put("CHAINMAIL_HELMET", "锁链头盔");
        put("CHAINMAIL_CHESTPLATE", "锁链胸甲");
        put("CHAINMAIL_LEGGINGS", "锁链护腿");
        put("CHAINMAIL_BOOTS", "锁链靴子");
        put("IRON_HELMET", "铁头盔");
        put("IRON_CHESTPLATE", "铁胸甲");
        put("IRON_LEGGINGS", "铁护腿");
        put("IRON_BOOTS", "铁靴子");
        put("GOLDEN_HELMET", "金头盔");
        put("GOLDEN_CHESTPLATE", "金胸甲");
        put("GOLDEN_LEGGINGS", "金护腿");
        put("GOLDEN_BOOTS", "金靴子");
        put("DIAMOND_HELMET", "钻石头盔");
        put("DIAMOND_CHESTPLATE", "钻石胸甲");
        put("DIAMOND_LEGGINGS", "钻石护腿");
        put("DIAMOND_BOOTS", "钻石靴子");
        put("NETHERITE_HELMET", "下界合金头盔");
        put("NETHERITE_CHESTPLATE", "下界合金胸甲");
        put("NETHERITE_LEGGINGS", "下界合金护腿");
        put("NETHERITE_BOOTS", "下界合金靴子");

        // 食物
        put("APPLE", "苹果");
        put("GOLDEN_APPLE", "金苹果");
        put("ENCHANTED_GOLDEN_APPLE", "附魔金苹果");
        put("BREAD", "面包");
        put("COOKED_BEEF", "牛排");
        put("BEEF", "生牛肉");
        put("COOKED_PORKCHOP", "熟猪排");
        put("PORKCHOP", "生猪排");
        put("COOKED_CHICKEN", "熟鸡肉");
        put("CHICKEN", "生鸡肉");
        put("COOKED_MUTTON", "熟羊肉");
        put("MUTTON", "生羊肉");
        put("COOKED_RABBIT", "熟兔肉");
        put("RABBIT", "生兔肉");
        put("COOKED_COD", "熟鳕鱼");
        put("COD", "生鳕鱼");
        put("COOKED_SALMON", "熟鲑鱼");
        put("SALMON", "生鲑鱼");
        put("TROPICAL_FISH", "热带鱼");
        put("PUFFERFISH", "河豚");
        put("CARROT", "胡萝卜");
        put("GOLDEN_CARROT", "金胡萝卜");
        put("POTATO", "马铃薯");
        put("BAKED_POTATO", "烤马铃薯");
        put("POISONOUS_POTATO", "毒马铃薯");
        put("BEETROOT", "甜菜根");
        put("BEETROOT_SOUP", "甜菜汤");
        put("MUSHROOM_STEW", "蘑菇煲");
        put("RABBIT_STEW", "兔肉煲");
        put("SUSPICIOUS_STEW", "迷之炖菜");
        put("MELON_SLICE", "西瓜片");
        put("PUMPKIN_PIE", "南瓜派");
        put("COOKIE", "曲奇");
        put("CAKE", "蛋糕");
        put("DRIED_KELP", "干海带");
        put("CHORUS_FRUIT", "紫颂果");
        put("SWEET_BERRIES", "甜浆果");
        put("GLOW_BERRIES", "发光浆果");

        // 药水
        put("POTION", "药水");
        put("SPLASH_POTION", "喷溅药水");
        put("LINGERING_POTION", "滞留药水");

        // 杂项
        put("SHULKER_BOX", "潜影盒");
        put("WHITE_SHULKER_BOX", "白色潜影盒");
        put("ELDER_GUARDIAN_SPAWN_EGG", "远古守卫者刷怪蛋");
        put("ZOMBIE_SPAWN_EGG", "僵尸刷怪蛋");
        put("SKELETON_SPAWN_EGG", "骷髅刷怪蛋");
        put("CREEPER_SPAWN_EGG", "苦力怕刷怪蛋");
        put("ENDER_DRAGON_SPAWN_EGG", "末影龙刷怪蛋");
        put("WITHER_SPAWN_EGG", "凋灵刷怪蛋");
        put("VILLAGER_SPAWN_EGG", "村民刷怪蛋");
        put("IRON_GOLEM_SPAWN_EGG", "铁傀儡刷怪蛋");
    }

    public static String get(Material material) {
        if (material == null) {
            return "未知物品";
        }
        String name = NAMES.get(material.name());
        return name != null ? name : prettify(material.name());
    }

    private static String prettify(String raw) {
        String[] parts = raw.toLowerCase(Locale.ROOT).split("_");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return builder.toString();
    }
}
