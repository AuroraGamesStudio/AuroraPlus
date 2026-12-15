package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.util.Vector;

import java.util.Locale;

/** 零碎但常用的东西：/realname 反查昵称、/gm 切模式、/seat 坐下。 */
public final class MiscTools implements CommandExecutor, Listener {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    public MiscTools(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("gm")) {
            return gamemode(sender, args);
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用。");
            return true;
        }
        switch (name) {
            case "realname" -> realname(player, args);
            case "seat" -> seat(player);
            default -> {
            }
        }
        return true;
    }

    private void realname(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/realname <昵称关键词>");
            return;
        }
        String keyword = String.join(" ", args).toLowerCase(Locale.ROOT);
        int found = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            String display = online.getDisplayName() == null ? online.getName() : online.getDisplayName();
            if (online.getName().toLowerCase(Locale.ROOT).contains(keyword)
                    || display.toLowerCase(Locale.ROOT).contains(keyword)) {
                msg.send(player, "&f" + online.getName() + " &7→ &f" + display);
                found++;
            }
        }
        if (found == 0) {
            msg.send(player, "&7没有匹配到在线玩家。");
        }
    }

    private boolean gamemode(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.ops.gm")) {
            msg.send(sender, "&c没有权限。");
            return true;
        }
        Player target;
        String modeText;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                msg.send(sender, "&c玩家不在线。");
                return true;
            }
            modeText = args[1];
        } else {
            if (!(sender instanceof Player player)) {
                msg.send(sender, "&c控制台请用 /gm <玩家> <模式>。");
                return true;
            }
            target = player;
            modeText = args.length == 1 ? args[0] : "";
        }
        GameMode mode = switch (modeText.toLowerCase(Locale.ROOT)) {
            case "0", "s", "survival" -> GameMode.SURVIVAL;
            case "1", "c", "creative" -> GameMode.CREATIVE;
            case "2", "a", "adventure" -> GameMode.ADVENTURE;
            case "3", "sp", "spectator" -> GameMode.SPECTATOR;
            default -> null;
        };
        if (mode == null) {
            msg.send(sender, "&7用法：&f/gm <0|1|2|3|s|c|a|sp> [玩家]");
            return true;
        }
        target.setGameMode(mode);
        msg.send(sender, "&a已把 &f" + target.getName() + " &a的模式改成 &f" + mode.name());
        if (!target.getName().equals(sender.getName())) {
            msg.send(target, "&e你的游戏模式被改成 &f" + mode.name());
        }
        return true;
    }

    // ==================================================================
    // 坐下
    // ==================================================================

    private void seat(Player player) {
        if (player.getVehicle() instanceof ArmorStand) {
            msg.send(player, "&7你已经坐下了，潜行即可站起。");
            return;
        }
        Block block = player.getLocation().getBlock();
        if (!isSeat(block)) {
            block = block.getRelative(0, -1, 0);
        }
        if (!isSeat(block)) {
            msg.send(player, "&7要站在楼梯、台阶或地毯上才能坐。");
            return;
        }
        Location seatLocation = block.getLocation().add(0.5, 0.55, 0.5);
        ArmorStand stand = player.getWorld().spawn(seatLocation, ArmorStand.class, entity -> {
            entity.setInvisible(true);
            entity.setSmall(true);
            entity.setGravity(false);
            entity.setBasePlate(false);
            entity.setArms(false);
            entity.setSilent(true);
            entity.setMarker(false);
            entity.setPersistent(false);
            entity.setVelocity(new Vector(0, 0, 0));
        });
        stand.addPassenger(player);
        msg.send(player, "&a坐下啦，潜行起身。");
    }

    private boolean isSeat(Block block) {
        Material type = block.getType();
        String name = type.name();
        return name.contains("STAIRS") || name.contains("SLAB") || name.contains("CARPET")
                || name.equals("MOSS_CARPET") || name.contains("_BED");
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) {
            return;
        }
        if (event.getPlayer().getVehicle() instanceof ArmorStand stand) {
            stand.eject();
            stand.remove();
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getVehicle() instanceof ArmorStand stand) {
            stand.remove();
        }
    }
}