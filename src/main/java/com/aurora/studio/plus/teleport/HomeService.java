package com.aurora.studio.plus.teleport;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SocialStore;
import com.aurora.studio.plus.model.Home;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** 家园：/sethome、/home、/delhome、/homes。 */
public final class HomeService {

    private final AuroraPlusPlugin plugin;
    private final SocialStore store;
    private final Msg msg;

    public HomeService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.store = plugin.social();
        this.msg = plugin.msg();
    }

    public int maxHomes(Player player) {
        int limit = plugin.getConfig().getInt("homes.default-limit", 3);
        if (player.hasPermission("auroraplus.homes.8")) {
            limit = Math.max(limit, 8);
        } else if (player.hasPermission("auroraplus.homes.5")) {
            limit = Math.max(limit, 5);
        }
        return limit;
    }

    public List<Home> homes(Player player) {
        return store.homes(player.getUniqueId());
    }

    public boolean setHome(Player player, String name) {
        if (name == null || !name.matches("[A-Za-z0-9_\\u4e00-\\u9fa5]{1,16}")) {
            msg.send(player, "&c家的名字为 1~16 位中文、字母、数字或下划线。");
            return false;
        }
        Location location = player.getLocation();
        Home existing = store.home(player.getUniqueId(), name);
        if (existing == null && store.homes(player.getUniqueId()).size() >= maxHomes(player)) {
            msg.send(player, "&c家的数量已满（&e" + maxHomes(player) + "&c 个），用 &f/delhome <名字> &c删一个。");
            return false;
        }
        Home home = new Home(player.getUniqueId(), name, location.getWorld().getName(),
                location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        store.saveHome(home);
        msg.send(player, existing == null
                ? "&a已设置家 &f" + name + "&a（&7" + (store.homes(player.getUniqueId()).size())
                + "/" + maxHomes(player) + "&a）。"
                : "&a已更新家 &f" + name + "&a。");
        return true;
    }

    public Home home(Player player, String name) {
        return store.home(player.getUniqueId(), name);
    }

    public boolean deleteHome(Player player, String name) {
        if (store.home(player.getUniqueId(), name) == null) {
            msg.send(player, "&c你没有叫 &f" + name + " &c的家。");
            return false;
        }
        store.deleteHome(player.getUniqueId(), name);
        msg.send(player, "&7已删除家 &f" + name + "&7。");
        return true;
    }

    public Location location(Home home) {
        org.bukkit.World world = org.bukkit.Bukkit.getWorld(home.world);
        if (world == null) {
            return null;
        }
        return new Location(world, home.x, home.y, home.z, home.yaw, home.pitch);
    }

    public void list(Player player) {
        List<Home> homes = homes(player);
        msg.raw(player, "&8&l▬▬▬ &b&l我的家 &8&l▬▬▬");
        if (homes.isEmpty()) {
            msg.raw(player, "&7还没有设置家，用 &f/sethome <名字> &7建一个。");
        } else {
            for (Home home : homes) {
                msg.raw(player, "  &f&l▶ &e" + home.name + " &7- &f" + home.world + " &7("
                        + Math.round(home.x) + ", " + Math.round(home.y) + ", " + Math.round(home.z) + ")");
            }
            msg.raw(player, "&7共 &e" + homes.size() + "&7/&e" + maxHomes(player) + " &7个，&f/home <名字> &7传送。");
        }
    }

    public String defaultName(List<Home> homes) {
        if (homes.isEmpty()) {
            return "home";
        }
        for (Home home : homes) {
            if (home.name.equalsIgnoreCase("home") || home.name.equals("家")) {
                return home.name;
            }
        }
        return homes.get(0).name.toLowerCase(Locale.ROOT);
    }
}
