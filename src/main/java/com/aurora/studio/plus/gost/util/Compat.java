package com.aurora.studio.plus.gost.util;

import org.bukkit.World;
import org.bukkit.attribute.Attribute;

/**
 * 跨版本兼容：1.21.3 起 Attribute 常量去掉了 GENERIC_ 前缀（GENERIC_MAX_HEALTH -> MAX_HEALTH），
 * 1.16~1.21.2 仍是旧名。用反射按顺序取，避免任何一个版本编译/运行失败。
 */
public final class Compat {

    private Compat() {
    }

    public static Attribute attribute(String... names) {
        for (String name : names) {
            try {
                Object value = Attribute.class.getField(name).get(null);
                if (value instanceof Attribute) {
                    return (Attribute) value;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** World#getMinHeight 是 1.17 才有的，1.16 上直接调用会 NoSuchMethodError */
    public static int minHeight(World world) {
        if (world == null) {
            return 0;
        }
        try {
            Object v = World.class.getMethod("getMinHeight").invoke(world);
            if (v instanceof Number) {
                return ((Number) v).intValue();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static int maxHeight(World world) {
        if (world == null) {
            return 256;
        }
        try {
            return world.getMaxHeight();
        } catch (Throwable t) {
            return 256;
        }
    }

    public static Attribute maxHealth() {
        return attribute("GENERIC_MAX_HEALTH", "MAX_HEALTH");
    }

    public static Attribute movementSpeed() {
        return attribute("GENERIC_MOVEMENT_SPEED", "MOVEMENT_SPEED");
    }
}
