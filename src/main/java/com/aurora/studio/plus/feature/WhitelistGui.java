package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;

/** 白名单管理：/wl 界面开关白名单、加人、删人，不用去改 config。 */
public final class WhitelistGui implements Listener, org.bukkit.command.CommandExecutor {

    private final AuroraPlusPlugin plugin;

    public WhitelistGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int page) {
        MenuHolder holder = new MenuHolder("wl", "MAIN");
        holder.page(page);
        Inventory inventory = Ui.chest(holder, 54, "&8白名单管理");
        Ui.frame(inventory);
        boolean on = Bukkit.hasWhitelist();
        inventory.setItem(4, Ui.icon(on ? Material.LIME_DYE : Material.GRAY_DYE,
                on ? "&a&l白名单已开启" : "&7&l白名单已关闭", List.of(
                        Ui.SEP,
                        "  &f&l▶ &6当前名单: &f" + Bukkit.getWhitelistedPlayers().size() + " 人",
                        "  &f&l▶ &7点击切换开关",
                        Ui.SEP)));
        inventory.setItem(19, Ui.button(Material.WRITABLE_BOOK, "&e&l添加玩家", "在聊天里输入名字"));
        inventory.setItem(20, Ui.button(Material.PLAYER_HEAD, "&b&l从在线玩家添加", "列出所有在线的人"));
        inventory.setItem(21, Ui.button(Material.BOOK, "&6&l查看名单", "点人移除"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void openAdd(Player player, int page) {
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        int perPage = 28;
        int maxPage = Math.max(0, (online.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("wl", "ADD");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8白名单 &7- &b添加在线玩家");
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= online.size()) {
                break;
            }
            Player target = online.get(index);
            int slot = 10 + (i / 7) * 9 + (i % 7);
            inventory.setItem(slot, Ui.head(target, "&e&l" + target.getName(), List.of(
                    Ui.SEP,
                    Bukkit.getWhitelistedPlayers().contains(target) ? "  &a已经在白名单里" : "  &7点击加入白名单",
                    Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回", "回到白名单主页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void openList(Player player, int page) {
        List<OfflinePlayer> list = new ArrayList<>(Bukkit.getWhitelistedPlayers());
        int perPage = 28;
        int maxPage = Math.max(0, (list.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("wl", "LIST");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8白名单 &7- &b" + list.size() + " 人");
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= list.size()) {
                break;
            }
            OfflinePlayer target = list.get(index);
            int slot = 10 + (i / 7) * 9 + (i % 7);
            inventory.setItem(slot, Ui.head(target, "&e&l" + target.getName(), List.of(
                    Ui.SEP,
                    "  &f&l▶ &6状态: &f" + (target.isOnline() ? "在线" : "离线"),
                    "  &f&l▶ &c点击移出白名单",
                    Ui.SEP)));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回", "回到白名单主页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"wl".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!player.hasPermission("auroraplus.whitelist.admin") && !player.isOp()) {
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
        switch (holder.view()) {
            case "MAIN" -> {
                if (slot == 4) {
                    boolean next = !Bukkit.hasWhitelist();
                    Bukkit.setWhitelist(next);
                    plugin.msg().send(player, next ? "&a白名单已开启，只有名单里的人能进。" : "&7白名单已关闭，所有人都能进。");
                    open(player, 0);
                }
                if (slot == 19) {
                    player.closeInventory();
                    plugin.prompts().ask(player, "输入要加入白名单的玩家名字", name -> {
                        OfflinePlayer target = Bukkit.getOfflinePlayer(name);
                        target.setWhitelisted(true);
                        plugin.msg().send(player, "&a已把 &f" + name + " &a加入白名单。");
                    });
                }
                if (slot == 20) {
                    openAdd(player, 0);
                }
                if (slot == 21) {
                    openList(player, 0);
                }
            }
            case "ADD" -> {
                if (slot == 49) {
                    open(player, 0);
                    return;
                }
                if (slot == 45 || slot == 50) {
                    openAdd(player, holder.page() + (slot == 45 ? -1 : 1));
                    return;
                }
                int index = gridIndex(slot);
                if (index < 0) {
                    return;
                }
                List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
                int target = holder.page() * 28 + index;
                if (target >= online.size()) {
                    return;
                }
                Player chosen = online.get(target);
                chosen.setWhitelisted(true);
                plugin.msg().send(player, "&a已把 &f" + chosen.getName() + " &a加入白名单。");
                openAdd(player, holder.page());
            }
            case "LIST" -> {
                if (slot == 49) {
                    open(player, 0);
                    return;
                }
                if (slot == 45 || slot == 50) {
                    openList(player, holder.page() + (slot == 45 ? -1 : 1));
                    return;
                }
                int index = gridIndex(slot);
                if (index < 0) {
                    return;
                }
                List<OfflinePlayer> list = new ArrayList<>(Bukkit.getWhitelistedPlayers());
                int target = holder.page() * 28 + index;
                if (target >= list.size()) {
                    return;
                }
                OfflinePlayer chosen = list.get(target);
                chosen.setWhitelisted(false);
                plugin.msg().send(player, "&c已把 &f" + chosen.getName() + " &c移出白名单。");
                openList(player, holder.page());
            }
            default -> {
            }
        }
    }

    private static int gridIndex(int slot) {
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                if (10 + row * 9 + col == slot) {
                    return row * 7 + col;
                }
            }
        }
        return -1;
    }

    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                             String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c玩家请直接输入 /wl 打开界面；控制台用法：/wl on|off|add <玩家>|remove <玩家>|list");
                return true;
            }
            open(player, 0);
            return true;
        }
        String sub = args[0].toLowerCase(java.util.Locale.ROOT);
        switch (sub) {
            case "on", "开", "开启" -> {
                Bukkit.setWhitelist(true);
                sender.sendMessage("§a白名单已开启（当前 " + Bukkit.getWhitelistedPlayers().size() + " 人）");
            }
            case "off", "关", "关闭" -> {
                Bukkit.setWhitelist(false);
                sender.sendMessage("§7白名单已关闭");
            }
            case "add", "加" -> {
                if (args.length < 2) {
                    sender.sendMessage("§7用法：/wl add <玩家>");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                target.setWhitelisted(true);
                sender.sendMessage("§a已把 §f" + target.getName() + " §a加入白名单");
            }
            case "remove", "del", "删" -> {
                if (args.length < 2) {
                    sender.sendMessage("§7用法：/wl remove <玩家>");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
                target.setWhitelisted(false);
                sender.sendMessage("§7已把 §f" + target.getName() + " §7移出白名单");
            }
            case "list", "列表" -> {
                var list = new ArrayList<>(Bukkit.getWhitelistedPlayers());
                sender.sendMessage("§8▬▬▬ §b白名单 §8▬▬▬ §7" + (Bukkit.hasWhitelist() ? "§a开启" : "§c关闭"));
                if (list.isEmpty()) {
                    sender.sendMessage("§7名单是空的。");
                }
                for (OfflinePlayer entry : list) {
                    sender.sendMessage("  §f▶ §e" + entry.getName());
                }
            }
            default -> sender.sendMessage("§7用法：/wl [on|off|add <玩家>|remove <玩家>|list]，不带参数打开界面");
        }
        return true;
    }
}