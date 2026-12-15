package com.aurora.studio.plus.teleport;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** 带 3 秒读条的传送、/tpa 请求与接受/拒绝。 */
public final class TeleportService {

    public static final int TYPE_TPA = 0;
    public static final int TYPE_TPAHERE = 1;

    public record Pending(Location target, Location origin, String label, BukkitTask task) {
    }

    public record Request(UUID from, String fromName, int type, long createdAt) {
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final Map<UUID, List<Request>> requests = new ConcurrentHashMap<>();

    public TeleportService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    public int warmup() {
        return plugin.getConfig().getInt("teleport.warmup-seconds", 3);
    }

    public void teleport(Player player, Location target, String label) {
        if (target == null || target.getWorld() == null) {
            msg.send(player, "&c目标位置所在世界未加载。");
            return;
        }
        cancel(player, false);
        int seconds = warmup();
        if (seconds <= 0) {
            player.teleport(target);
            msg.send(player, "&a已传送到 &f" + label + "&a。");
            return;
        }
        Location origin = player.getLocation().clone();
        BukkitTask[] holder = new BukkitTask[1];
        holder[0] = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            int left = seconds;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    holder[0].cancel();
                    pending.remove(player.getUniqueId());
                    return;
                }
                if (left <= 0) {
                    holder[0].cancel();
                    pending.remove(player.getUniqueId());
                    player.teleport(target);
                    msg.send(player, "&a已传送到 &f" + label + "&a。");
                    return;
                }
                player.sendActionBar(net.kyori.adventure.text.Component.text(
                        "§e传送至 " + label + " §7: §f" + left + " 秒（移动会取消）"));
                left--;
            }
        }, 0L, 20L);
        pending.put(player.getUniqueId(), new Pending(target, origin, label, holder[0]));
    }

    public void cancel(Player player, boolean notify) {
        Pending value = pending.remove(player.getUniqueId());
        if (value != null) {
            value.task().cancel();
            if (notify) {
                msg.send(player, "&c移动打断了传送。");
            }
        }
    }

    public Pending pending(UUID uuid) {
        return pending.get(uuid);
    }

    // ------------------------------------------------------------------
    // TPA
    // ------------------------------------------------------------------

    /** 直接查库，避免依赖静态缓存的时序问题。 */
    private boolean tpDisabled(Player target) {
        try (java.sql.Connection connection = plugin.db().connection();
             java.sql.PreparedStatement statement = connection.prepareStatement(
                     "SELECT 1 FROM ap_toggles WHERE uuid = ? AND key_name = 'tp_off'")) {
            statement.setString(1, target.getUniqueId().toString());
            try (java.sql.ResultSet set = statement.executeQuery()) {
                return set.next();
            }
        } catch (Throwable throwable) {
            return false;
        }
    }

    public boolean request(Player from, String targetName, int type) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            msg.send(from, "&c玩家 &f" + targetName + " &c不在线。");
            return false;
        }
        if (tpDisabled(target)) {
            msg.send(from, "&c对方关闭了传送请求。");
            return false;
        }
        if (target.getUniqueId().equals(from.getUniqueId())) {
            msg.send(from, "&c不能传送到自己。");
            return false;
        }
        List<Request> list = requests.computeIfAbsent(target.getUniqueId(), key -> new ArrayList<>());
        list.removeIf(request -> request.from().equals(from.getUniqueId()));
        list.add(new Request(from.getUniqueId(), from.getName(), type, System.currentTimeMillis()));
        if (type == TYPE_TPA) {
            msg.send(from, "&a已向 &f" + target.getName() + " &a发送传送请求。");
            msg.send(target, "&e" + from.getName() + " 想传送到你身边，输入 &f/tpaccept " + from.getName()
                    + " &e同意，&f/tpdeny " + from.getName() + " &e拒绝。");
        } else {
            msg.send(from, "&a已请求把 &f" + target.getName() + " &a传送到你身边。");
            msg.send(target, "&e" + from.getName() + " 请求把你传送到他身边，输入 &f/tpaccept " + from.getName()
                    + " &e同意。");
        }
        return true;
    }

    public List<Request> requests(Player player) {
        List<Request> list = requests.getOrDefault(player.getUniqueId(), new ArrayList<>());
        list.removeIf(request -> System.currentTimeMillis() - request.createdAt() > 60000L);
        return list;
    }

    public boolean accept(Player player, String fromName) {
        List<Request> list = requests.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        Request found = null;
        for (Request request : list) {
            if (fromName == null || request.fromName().equalsIgnoreCase(fromName)) {
                found = request;
                break;
            }
        }
        if (found == null) {
            msg.send(player, "&c没有待处理的传送请求。");
            return false;
        }
        list.remove(found);
        Player from = Bukkit.getPlayer(found.from());
        if (from == null) {
            msg.send(player, "&c对方已经下线。");
            return false;
        }
        if (found.type() == TYPE_TPA) {
            teleport(from, player.getLocation(), player.getName());
            msg.send(player, "&a已同意 &f" + from.getName() + " &a的传送请求。");
        } else {
            teleport(player, from.getLocation(), from.getName());
            msg.send(from, "&a" + player.getName() + " 接受了你的传送邀请。");
        }
        return true;
    }

    public boolean deny(Player player, String fromName) {
        List<Request> list = requests.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        Request found = null;
        for (Request request : list) {
            if (fromName == null || request.fromName().equalsIgnoreCase(fromName)) {
                found = request;
                break;
            }
        }
        if (found == null) {
            msg.send(player, "&c没有待处理的传送请求。");
            return false;
        }
        list.remove(found);
        msg.send(player, "&7已拒绝 &f" + found.fromName() + " &7的传送请求。");
        Player from = Bukkit.getPlayer(found.from());
        if (from != null) {
            msg.send(from, "&7" + player.getName() + " 拒绝了你的传送请求。");
        }
        return true;
    }
}
