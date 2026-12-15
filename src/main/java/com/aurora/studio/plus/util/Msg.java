package com.aurora.studio.plus.util;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.command.CommandSender;

/** 统一的中文提示发送器（新模块使用，避免 messages.yml 节点缺失）。 */
public final class Msg {

    public static final String SEP = "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";

    private final AuroraPlusPlugin plugin;

    public Msg(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void send(CommandSender sender, String text) {
        if (sender == null || text == null) {
            return;
        }
        sender.sendMessage(Text.color(plugin.messages().prefix() + text));
    }

    public void raw(CommandSender sender, String text) {
        if (sender == null || text == null) {
            return;
        }
        sender.sendMessage(Text.color(text));
    }

    public void lines(CommandSender sender, String... lines) {
        for (String line : lines) {
            raw(sender, line);
        }
    }

    public String money(double amount) {
        return plugin.economy().format(amount);
    }

    public String head(String title) {
        return "&8&l▬▬▬▬▬ &b&l" + title + " &8&l▬▬▬▬▬";
    }
}
