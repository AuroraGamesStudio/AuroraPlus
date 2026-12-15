package com.aurora.studio.plus.util;

import org.bukkit.Bukkit;

/**
 * Minecraft 服务端版本解析工具。
 *
 * <p>Mojang 从 2026 年起把 Java 版版本号从 {@code 1.21.x} 改成了按年份命名：
 * {@code 26.1}、{@code 26.2}、{@code 26.3}……，热修复再加一位（{@code 26.1.1}）。
 * 同时 Paper 26.x 的 {@link Bukkit#getBukkitVersion()} 返回形如
 * {@code 26.3.build.277-stable}，第三段是 {@code build} 而不是数字，
 * 老代码里 {@code parseInt(parts[2])} 会直接抛 {@link NumberFormatException}。</p>
 *
 * <p>这里统一折算成一个可比较的整数：</p>
 * <ul>
 *   <li>{@code 1.21.11} → {@code 1 * 10000 + 21 * 100 + 11 = 12111}</li>
 *   <li>{@code 26.3}    → {@code 26 * 10000 + 3 * 100 + 0 = 260300}</li>
 * </ul>
 *
 * <p>换算后 26.x 恒大于 1.21.11，语义正确：年份命名只有比 1.21.x 更新才会出现。</p>
 */
public final class Versions {

    /** 1.21.2：存档开始使用 dimensions/ 布局 */
    public static final int MC_1_21_2 = 12102;
    /** 1.21.4：加入长矛（GOLDEN_SPEAR） */
    public static final int MC_1_21_4 = 12104;
    /** 1.21.11：旧命名体系的最后一个版本 */
    public static final int MC_1_21_11 = 12111;
    /** 26.1：年份命名体系的第一个版本 */
    public static final int MC_26_1 = 260100;

    private static int cached = -1;

    private Versions() {
    }

    /**
     * 当前服务端版本折算出的整数。
     *
     * <p>解析失败时返回 {@link Integer#MAX_VALUE}，即“按最新版本处理”，
     * 避免把未知的新版本误判成老版本而关掉功能。</p>
     */
    public static int current() {
        if (cached < 0) {
            cached = parse(Bukkit.getBukkitVersion());
        }
        return cached;
    }

    /** 当前服务端版本是否 ≥ 给定版本码 */
    public static boolean atLeast(int code) {
        return current() >= code;
    }

    /**
     * 解析版本字符串，例如 {@code 1.21.11-R0.1-SNAPSHOT}、{@code 26.3.build.277-stable}、
     * {@code 26.1.2}。
     *
     * @return 可比较的版本码，无法解析时返回 {@link Integer#MAX_VALUE}
     */
    public static int parse(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        try {
            // 去掉 -R0.1-SNAPSHOT / -stable 这类后缀
            String core = raw.split("-")[0].trim();
            String[] parts = core.split("\\.");
            if (parts.length < 2) {
                return Integer.MAX_VALUE;
            }
            int major = Integer.parseInt(parts[0].trim());
            int minor = Integer.parseInt(parts[1].trim());
            int patch = 0;
            // 从第三段开始找第一个纯数字；26.3.build.277 的第三段是 "build"，跳过继续往后找
            for (int i = 2; i < parts.length; i++) {
                try {
                    patch = Integer.parseInt(parts[i].trim());
                    break;
                } catch (NumberFormatException ignored) {
                    // 不是数字就跳过，继续找下一段
                }
            }
            if (major == 1) {
                return major * 10000 + minor * 100 + patch;
            }
            return major * 10000 + minor * 100 + patch;
        } catch (Throwable t) {
            return Integer.MAX_VALUE;
        }
    }

    /** 供日志使用的可读版本串，例如 "1.21.11 (12111)" 或 "26.3 (260300)" */
    public static String describe() {
        String raw = Bukkit.getBukkitVersion();
        int code = current();
        return raw + " (" + (code == Integer.MAX_VALUE ? "未知" : String.valueOf(code)) + ")";
    }
}