package com.aurora.studio.plus.model;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/**
 * 市场分类。分类图标与判定规则都写在这里，配置文件不需要额外维护物品表。
 */
public enum MarketCategory {

    ALL("全部商品", "浏览市场上的所有商品", Material.NETHER_STAR),
    BUILDING("建筑方块", "各种建筑与装饰方块", Material.BRICKS),
    TOOL("工具器械", "镐、锹、锄、钓鱼竿等", Material.DIAMOND_PICKAXE),
    COMBAT("战斗装备", "武器、防具与箭矢", Material.DIAMOND_SWORD),
    FOOD("食物饮品", "食物与农作物", Material.GOLDEN_APPLE),
    BREWING("酿造药水", "药水、酿造材料与附魔之瓶", Material.BREWING_STAND),
    REDSTONE("红石机械", "红石元件与机械方块", Material.REDSTONE),
    MISC("杂项物品", "未归类的其他物品", Material.CHEST);

    private final String displayName;
    private final String description;
    private final Material icon;

    MarketCategory(String displayName, String description, Material icon) {
        this.displayName = displayName;
        this.description = description;
        this.icon = icon;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public Material icon() {
        return icon;
    }

    public static MarketCategory byName(String name) {
        if (name == null || name.isEmpty()) {
            return ALL;
        }
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return ALL;
        }
    }

    /** 根据物品推断分类。 */
    public static MarketCategory of(ItemStack stack) {
        if (stack == null) {
            return MISC;
        }
        Material material = stack.getType();
        String name = material.name();

        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("_HELMET")
                || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS")
                || name.equals("BOW") || name.equals("CROSSBOW") || name.equals("TRIDENT")
                || name.equals("ARROW") || name.equals("SPECTRAL_ARROW") || name.equals("TIPPED_ARROW")
                || name.equals("SHIELD") || name.equals("TOTEM_OF_UNDYING")
                || name.equals("ELYTRA") || name.equals("TURTLE_HELMET")
                || name.endsWith("_HORSE_ARMOR")) {
            return COMBAT;
        }

        if (name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL") || name.endsWith("_HOE")
                || name.equals("SHEARS") || name.equals("FLINT_AND_STEEL") || name.equals("FISHING_ROD")
                || name.equals("BRUSH") || name.equals("CARROT_ON_A_STICK")
                || name.equals("WARPED_FUNGUS_ON_A_STICK") || name.equals("LEAD")
                || name.endsWith("_BUCKET") || name.endsWith("_BOAT") || name.endsWith("_RAFT")
                || name.contains("MINECART") || name.equals("COMPASS") || name.equals("CLOCK")
                || name.equals("SPYGLASS") || name.equals("RECOVERY_COMPASS")) {
            return TOOL;
        }

        if (name.equals("POTION") || name.equals("SPLASH_POTION") || name.equals("LINGERING_POTION")
                || name.equals("EXPERIENCE_BOTTLE") || name.equals("DRAGON_BREATH")
                || name.equals("GLASS_BOTTLE") || name.equals("BREWING_STAND")
                || name.equals("BLAZE_POWDER") || name.equals("BLAZE_ROD")
                || name.equals("NETHER_WART") || name.equals("GUNPOWDER")
                || name.equals("GLOWSTONE_DUST")
                || name.equals("FERMENTED_SPIDER_EYE") || name.equals("RABBIT_FOOT")
                || name.equals("PHANTOM_MEMBRANE") || name.equals("MAGMA_CREAM")
                || name.equals("SUGAR") || name.equals("GLISTERING_MELON_SLICE")
                || name.equals("GOLDEN_CARROT")) {
            return BREWING;
        }

        if (name.equals("REDSTONE") || name.equals("REDSTONE_TORCH") || name.equals("REDSTONE_BLOCK")
                || name.equals("REDSTONE_LAMP") || name.equals("REPEATER") || name.equals("COMPARATOR")
                || name.equals("PISTON") || name.equals("STICKY_PISTON") || name.equals("OBSERVER")
                || name.equals("HOPPER") || name.equals("DROPPER") || name.equals("DISPENSER")
                || name.equals("LEVER") || name.endsWith("_BUTTON") || name.endsWith("_PRESSURE_PLATE")
                || name.endsWith("_RAIL") || name.equals("DAYLIGHT_DETECTOR") || name.equals("TARGET")
                || name.equals("TRIPWIRE_HOOK") || name.equals("TRIPWIRE") || name.equals("TNT")
                || name.equals("NOTE_BLOCK") || name.equals("JUKEBOX")) {
            return REDSTONE;
        }

        if (name.contains("APPLE") || name.equals("BREAD") || name.contains("BEEF")
                || name.contains("PORKCHOP") || name.contains("CHICKEN") || name.contains("MUTTON")
                || name.contains("RABBIT") || name.contains("COD") || name.contains("SALMON")
                || name.equals("TROPICAL_FISH") || name.equals("PUFFERFISH")
                || name.contains("CARROT") || name.contains("POTATO") || name.contains("BEETROOT")
                || name.equals("MELON_SLICE") || name.equals("COOKIE") || name.equals("CAKE")
                || name.contains("PIE") || name.contains("STEW") || name.contains("KELP")
                || name.equals("CHORUS_FRUIT") || name.contains("BERRIES")
                || name.equals("HONEY_BOTTLE") || name.equals("DRIED_KELP")) {
            return FOOD;
        }

        if (material.isBlock()) {
            return BUILDING;
        }
        return MISC;
    }
}
