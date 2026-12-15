package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;

/**
 * 自动重启 + 定时任务：
 * /autorestart 界面里可以设间隔（30 分钟 / 1 小时 / 2 小时 / 6 小时 / 关闭），
 * 到点前 5 分钟、1 分钟、10 秒各播报一次，然后执行 config 里配的重启指令。
 */
public final class AutoRestart implements Listener, org.bukkit.command.CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private BukkitTask task;
    private long nextAt;
    private int lastWarn = -1;

    public AutoRestart(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long minutes = plugin.getConfig().getLong("auto-restart.minutes", 0L);
        if (minutes <= 0L) {
            return;
        }
        nextAt = System.currentTimeMillis() + minutes * 60_000L;
        lastWarn = -1;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 100L, 20L);
        plugin.getLogger().info("自动重启已启用：每 " + minutes + " 分钟一次。");
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        nextAt = 0L;
    }

    private void tick() {
        if (nextAt <= 0L) {
            return;
        }
        long left = nextAt - System.currentTimeMillis();
        long seconds = left / 1000L;
        int mark = seconds <= 10 ? 10 : seconds <= 60 ? 60 : seconds <= 300 ? 300 : -1;
        if (mark > 0 && lastWarn != mark) {
            lastWarn = mark;
            String when = mark >= 60 ? (mark / 60) + " 分钟" : mark + " 秒";
            Bukkit.broadcast(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                    .legacyAmpersand().deserialize("&e[公告] &f服务器将在 &c" + when + " &f后自动重启，请提前下线。"));
        }
        if (left <= 0L) {
            String command = plugin.getConfig().getString("auto-restart.command", "restart");
            Bukkit.broadcast(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                    .legacyAmpersand().deserialize("&c服务器正在重启……"));
            nextAt = 0L;
            stop();
            if (command == null || command.isBlank()) {
                Bukkit.shutdown();
            } else {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            }
        }
    }

    public void open(Player player) {
        MenuHolder holder = new MenuHolder("restart", "MAIN");
        Inventory inventory = Ui.chest(holder, 54, "&8自动重启设置");
        Ui.frame(inventory);
        long minutes = plugin.getConfig().getLong("auto-restart.minutes", 0L);
        inventory.setItem(4, Ui.icon(minutes > 0 ? Material.CLOCK : Material.GRAY_DYE,
                minutes > 0 ? "&a&l自动重启已开启" : "&7&l自动重启已关闭", List.of(
                        Ui.SEP,
                        "  &f&l▶ &6间隔: &f" + (minutes > 0 ? minutes + " 分钟" : "未开启"),
                        "  &f&l▶ &6下次: &f" + (nextAt > 0
                                ? com.aurora.studio.plus.util.TimeUtil.dateTime(nextAt) : "-"),
                        "  &f&l▶ &7点击下面的按钮直接改",
                        Ui.SEP)));
        int[] presets = {30, 60, 120, 360, 720};
        Material[] icons = {Material.CLOCK, Material.COMPASS, Material.CLOCK, Material.MAP, Material.NETHER_STAR};
        for (int i = 0; i < presets.length; i++) {
            inventory.setItem(19 + i, Ui.button(icons[i], "&e&l每 " + (presets[i] >= 60 ? presets[i] / 60 + " 小时" : presets[i] + " 分钟"),
                    "点击立即生效", "会写入 config.yml"));
        }
        inventory.setItem(24, Ui.button(Material.BARRIER, "&c&l关闭自动重启", "点一下就不再自动重启"));
        inventory.setItem(25, Ui.button(Material.REDSTONE, "&c&l立即重启", "马上执行重启指令"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&7&l关闭界面"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"restart".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("auroraplus.restart.admin") && !player.isOp()) {
            plugin.msg().send(player, "&c没有权限。");
            return;
        }
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(event.getView().getTopInventory())) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        int[] presets = {30, 60, 120, 360, 720};
        for (int i = 0; i < presets.length; i++) {
            if (slot == 19 + i) {
                plugin.getConfig().set("auto-restart.minutes", presets[i]);
                plugin.saveConfig();
                start();
                plugin.msg().send(player, "&a已设置为每 " + presets[i] + " 分钟自动重启。");
                open(player);
                return;
            }
        }
        if (slot == 24) {
            plugin.getConfig().set("auto-restart.minutes", 0);
            plugin.saveConfig();
            stop();
            plugin.msg().send(player, "&7已关闭自动重启。");
            open(player);
            return;
        }
        if (slot == 25) {
            player.closeInventory();
            Bukkit.broadcast(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                    .legacyAmpersand().deserialize("&c服务器正在重启……"));
            String command = plugin.getConfig().getString("auto-restart.command", "restart");
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (command == null || command.isBlank()) {
                    Bukkit.shutdown();
                } else {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                }
            }, 20L);
        }
    }

    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                             String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("status")) {
            long minutes = plugin.getConfig().getLong("auto-restart.minutes", 0L);
            sender.sendMessage("§6自动重启：§f" + (minutes > 0 ? "每 " + minutes + " 分钟" : "已关闭"));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c只有玩家可以打开界面。");
            return true;
        }
        open(player);
        return true;
    }
}