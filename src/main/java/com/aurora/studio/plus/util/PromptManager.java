package com.aurora.studio.plus.util;

import com.aurora.studio.plus.AuroraPlusPlugin;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 界面里的“聊天框输入”：点按钮后让玩家在聊天栏输入内容，
 * 下一条聊天会被拦截并交给回调，不会发到公屏。
 */
public final class PromptManager implements Listener {

    private record Prompt(Consumer<String> consumer, long createdAt) {
    }

    private final AuroraPlusPlugin plugin;
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();

    public PromptManager(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void ask(Player player, String hint, Consumer<String> consumer) {
        prompts.put(player.getUniqueId(), new Prompt(consumer, System.currentTimeMillis()));
        plugin.msg().send(player, hint + " &7（输入 &fcancel &7取消）");
    }

    public void askAmount(Player player, String hint, Consumer<Double> consumer) {
        ask(player, hint, input -> {
            double value;
            try {
                value = Double.parseDouble(input.trim().replace(",", ""));
            } catch (NumberFormatException ex) {
                plugin.msg().send(player, "&c金额格式不对：&f" + input);
                return;
            }
            if (value <= 0) {
                plugin.msg().send(player, "&c金额必须大于 0。");
                return;
            }
            consumer.accept(value);
        });
    }

    public boolean pending(Player player) {
        return prompts.containsKey(player.getUniqueId());
    }

    public void cancel(Player player) {
        if (prompts.remove(player.getUniqueId()) != null) {
            plugin.msg().send(player, "&7已取消输入。");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onChat(AsyncChatEvent event) {
        Prompt prompt = prompts.remove(event.getPlayer().getUniqueId());
        if (prompt == null) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancel") || text.equalsIgnoreCase("取消")) {
                plugin.msg().send(player, "&7已取消输入。");
                return;
            }
            prompt.consumer().accept(text);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        prompts.remove(event.getPlayer().getUniqueId());
    }
}
