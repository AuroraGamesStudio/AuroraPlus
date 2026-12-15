package com.aurora.studio.plus.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 物品与文本之间的互转。使用 Bukkit 的 YAML 序列化，
 * 不依赖任何版本特有的字节序列化方法，跨版本更稳。
 */
public final class ItemSerializer {

    private ItemSerializer() {
    }

    public static String encode(ItemStack item) {
        if (item == null) {
            return "";
        }
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("item", item);
            String text = yaml.saveToString();
            return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return "";
        }
    }

    public static ItemStack decode(String data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(data);
            String text = new String(bytes, StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return yaml.getItemStack("item");
        } catch (Exception ex) {
            return null;
        }
    }
}
