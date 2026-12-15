package com.aurora.studio.plus.util;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;

/**
 * 颜色与文本小工具。
 */
public final class Text {

    private Text() {
    }

    public static String color(String input) {
        return input == null ? "" : ChatColor.translateAlternateColorCodes('&', input);
    }

    public static List<String> color(List<String> input) {
        List<String> output = new ArrayList<>(input.size());
        for (String line : input) {
            output.add(color(line));
        }
        return output;
    }

    public static String strip(String input) {
        return input == null ? "" : ChatColor.stripColor(color(input));
    }

    /** 去掉颜色代码后转小写，用于关键词匹配。 */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        return strip(input).toLowerCase(java.util.Locale.ROOT).trim();
    }
}
