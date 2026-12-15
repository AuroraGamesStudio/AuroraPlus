package com.aurora.studio.plus.config;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Text;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * messages.yml 读取器，支持 {placeholder} 占位符与 &amp; 颜色代码。
 */
public final class MessageManager {

    private final AuroraPlusPlugin plugin;
    private FileConfiguration messages;
    private String prefix;

    public MessageManager(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        this.messages = YamlConfiguration.loadConfiguration(file);
        mergeDefaults();
        this.prefix = Text.color(messages.getString("prefix", "&8[&b极光市场&8] &r"));
    }

    /** 升级插件时把新版自带但旧文件缺失的节点补进去，避免出现"缺少消息节点"。 */
    private void mergeDefaults() {
        try (InputStream stream = plugin.getResource("messages.yml")) {
            if (stream == null) {
                return;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (defaults.isConfigurationSection(key) || messages.contains(key)) {
                    continue;
                }
                messages.set(key, defaults.get(key));
                changed = true;
            }
            if (changed) {
                messages.save(new File(plugin.getDataFolder(), "messages.yml"));
            }
        } catch (Exception ex) {
            plugin.getLogger().warning("合并 messages.yml 失败：" + ex.getMessage());
        }
    }

    public String raw(String key) {
        return messages.getString(key, key);
    }

    public String msg(String key, Object... replacements) {
        String value = messages.getString(key);
        if (value == null) {
            return Text.color("&c缺少消息节点：" + key);
        }
        return Text.color(apply(value, replacements));
    }

    public String prefixed(String key, Object... replacements) {
        return prefix + msg(key, replacements);
    }

    public List<String> list(String key, Object... replacements) {
        List<String> result = new ArrayList<>();
        for (String line : messages.getStringList(key)) {
            result.add(Text.color(apply(line, replacements)));
        }
        return result;
    }

    public String prefix() {
        return prefix;
    }

    private String apply(String input, Object... replacements) {
        String output = input;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            output = output.replace("{" + replacements[i] + "}", String.valueOf(replacements[i + 1]));
        }
        return output;
    }
}
