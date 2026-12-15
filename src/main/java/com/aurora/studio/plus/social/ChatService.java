package com.aurora.studio.plus.social;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Players;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 私聊：/msg 与 /reply，记录最近一位聊天对象。 */
public final class ChatService {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<UUID, UUID> lastPartner = new ConcurrentHashMap<>();

    public ChatService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    public boolean send(Player from, String targetName, String message) {
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(from, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (target.getUniqueId().equals(from.getUniqueId())) {
            msg.send(from, "&c不能给自己发私聊。");
            return false;
        }
        deliver(from, target, message);
        lastPartner.put(from.getUniqueId(), target.getUniqueId());
        lastPartner.put(target.getUniqueId(), from.getUniqueId());
        return true;
    }

    public boolean reply(Player from, String message) {
        UUID partner = lastPartner.get(from.getUniqueId());
        if (partner == null) {
            msg.send(from, "&c还没有人跟你私聊过，先用 &f/msg <玩家> <消息>&c。");
            return false;
        }
        OfflinePlayer target = org.bukkit.Bukkit.getOfflinePlayer(partner);
        deliver(from, target, message);
        return true;
    }

    private void deliver(Player from, OfflinePlayer target, String message) {
        String clean = message.length() > 200 ? message.substring(0, 200) : message;
        msg.raw(from, "&8[&b私聊&8] &e我 &7→ &e" + Players.name(target) + "&7: &f" + clean);
        if (target.isOnline() && target.getPlayer() != null) {
            Player online = target.getPlayer();
            msg.raw(online, "&8[&b私聊&8] &e" + from.getName() + " &7→ &e我&7: &f" + clean);
            msg.raw(online, "&7回复对方：&f/reply <消息>");
            online.playSound(online.getLocation(), org.bukkit.Sound.UI_BUTTON_CLICK, 0.6F, 1.4F);
        } else {
            msg.send(from, "&7" + Players.name(target) + " 当前离线，消息已显示但对方上线后看不到。");
        }
    }

    public UUID lastPartner(UUID player) {
        return lastPartner.get(player);
    }
}
