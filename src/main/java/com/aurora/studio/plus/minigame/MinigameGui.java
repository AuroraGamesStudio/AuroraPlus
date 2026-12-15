package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;

import java.util.ArrayList;
import java.util.List;

/** /mg 界面：50 张小游戏地图分页浏览、加入、观战、管理开房。 */
public final class MinigameGui implements Listener {

    private final AuroraPlusPlugin plugin;

    public MinigameGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    private MinigameManager manager() {
        return plugin.minigames();
    }

    public void open(Player player, int page) {
        List<Arena> list = new ArrayList<>(manager().arenas().values());
        int perPage = 28;
        int maxPage = Math.max(0, (list.size() - 1) / perPage);
        int current = Math.max(0, Math.min(page, maxPage));
        MenuHolder holder = new MenuHolder("mg", "LIST");
        holder.page(current);
        Inventory inventory = Ui.chest(holder, 54, "&8小游戏 &7- &b" + list.size() + " 张地图");
        Ui.frame(inventory);
        for (int i = 0; i < perPage; i++) {
            int index = current * perPage + i;
            if (index >= list.size()) {
                break;
            }
            Arena arena = list.get(index);
            MinigameManager.Session session = manager().session(arena.id());
            String state = session == null ? "&a可加入" : switch (session.phase()) {
                case WAITING -> "&a等待中 " + session.playerCount() + "/" + arena.maxPlayers();
                case COUNTDOWN -> "&e倒计时 " + session.countdown() + "s " + session.playerCount() + "/"
                        + arena.maxPlayers();
                case RUNNING -> "&c游戏中 " + session.aliveCount() + " 人存活";
                case ENDING -> "&7结算中";
            };
            int slot = 10 + (i / 7) * 9 + (i % 7);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6玩法: &f" + arena.type().display());
            lore.add("  &f&l▶ &6状态: " + state);
            lore.add("  &f&l▶ &6人数: &f" + (session == null ? 0 : session.playerCount())
                    + "&7/&f" + arena.maxPlayers());
            lore.add("  &f&l▶ &7" + arena.type().description());
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a左键加入");
            lore.add("  &f&l▶ &e右键查看规则");
            if (player.hasPermission("auroraplus.minigame.admin")) {
                lore.add("  &f&l▶ &cShift+左键强制开始");
            }
            lore.add(Ui.SEP);
            inventory.setItem(slot, Ui.icon(arena.type().icon(), "&e&l" + arena.name(), lore));
        }
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(48, Ui.button(Material.HOPPER, "&b&l刷新地图库",
                "从官网下载缺失的地图", "地图源：" + new MapPack(plugin).baseUrl()));
        inventory.setItem(49, Ui.button(Material.COMPASS, "&7&l我的状态",
                "当前对局：" + (manager().sessionOf(player) == null ? "无"
                        : manager().sessionOf(player).arena().name())));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void openInfo(Player player, Arena arena) {
        MenuHolder holder = new MenuHolder("mg", "INFO");
        holder.targetName(arena.id());
        Inventory inventory = Ui.chest(holder, 54, "&8规则 &7- &e" + arena.type().display());
        Ui.frame(inventory);
        inventory.setItem(4, Ui.icon(arena.type().icon(), "&e&l" + arena.type().display(), List.of(
                Ui.SEP,
                "  &f&l▶ &6地图: &f" + arena.name(),
                "  &f&l▶ &6人数: &f" + arena.type().minPlayers() + " - " + arena.maxPlayers(),
                "  &f&l▶ &6说明: &7" + arena.type().description(),
                Ui.SEP)));
        List<String> rules = switch (arena.type()) {
            case SPLEEF -> List.of("挖掉别人脚下的雪块，让他掉下去", "掉出场地即淘汰，最后一人获胜");
            case TNTRUN -> List.of("站过的方块会消失", "别停下，最后活着的人赢");
            case SUMO -> List.of("只能用拳头把对手推下擂台", "掉下去即淘汰");
            case PARKOUR -> List.of("跑到金块终点", "掉下去回起点，不限次数");
            case LMS -> List.of("自由 PvP，最后活着的人赢", "超时按血量判定");
            case KOTH -> List.of("站在中心金色区域累计 30 秒", "离开会保留进度");
            case OITC -> List.of("弓箭一击必杀", "每人只有 1 支箭");
            case TNT_TAG -> List.of("点到谁，谁就变 TNT", "30 秒倒计时结束会爆炸");
            case MUSICAL_CHAIRS -> List.of("音乐停下时必须站在椅子上", "没椅子的人淘汰");
            case HOT_POTATO -> List.of("手里的土豆会烫伤你", "打人可以把土豆传出去");
            case RED_LIGHT -> List.of("绿灯前进，红灯停下", "红灯期间移动会被淘汰");
            case SNOWBALL -> List.of("两队互砸雪球", "被砸中淘汰，一队全灭即输");
            case HIDE_SEEK -> List.of("躲 20 秒，抓的人随后出发", "被抓到即淘汰");
            case DUEL -> List.of("1v1 单挑", "赢的人留下");
            case DEATH_RUN -> List.of("岩浆不断上涨", "爬到最高处，别被淹");
            case PILLARS -> List.of("站在柱子上，脚下的方块会消失", "掉下去即淘汰");
            case BEDWARS -> List.of("保护自己队的床，去拆敌队的床", "床还在就能无限复活，床没了死一次就出局");
            case LUCKY_PILLARS -> List.of("站在海绵柱子上，别掉下去", "每 8 秒天降一个随机道具");
            case WATER_CUBE -> List.of("从 45 格高台跳进中间的水池", "跳偏了直接淘汰，进水加 1 分");
            case GOST -> List.of("开局随机一名母体鬼，碰到人类就感染", "人类活到时间结束，按存活时间与感染数分奖金", "入场费进奖池，鬼胜利独吞 100%");
        };
        List<String> lines = new ArrayList<>();
        lines.add(Ui.SEP);
        int index = 1;
        for (String rule : rules) {
            lines.add("  &f&l" + index++ + ". &7" + rule);
        }
        lines.add(Ui.SEP);
        inventory.setItem(22, Ui.icon(Material.BOOK, "&b&l玩法说明", lines));
        inventory.setItem(31, Ui.button(Material.LIME_DYE, "&a&l加入这局", "点击后进入等待房间"));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回列表", "回到小游戏大厅"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder holder)
                || !"mg".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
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
        if ("LIST".equals(holder.view())) {
            if (slot == 45 || slot == 50) {
                open(player, holder.page() + (slot == 45 ? -1 : 1));
                return;
            }
            if (slot == 48) {
                player.closeInventory();
                plugin.msg().send(player, "&7开始从官网同步地图库……");
                org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                    int count = new MapPack(plugin).downloadAll(message -> plugin.getLogger().info("[地图库] " + message));
                    org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                        manager().loadArenas();
                        plugin.msg().send(player, "&a地图库同步完成，共 " + count + " 张。");
                    });
                });
                return;
            }
            if (slot == 49) {
                MinigameManager.Session session = manager().sessionOf(player);
                plugin.msg().send(player, session == null ? "&7你现在不在任何对局里。"
                        : "&7你在 &f" + session.arena().name() + " &7里。");
                return;
            }
            int index = gridIndex(slot);
            if (index < 0) {
                return;
            }
            List<Arena> list = new ArrayList<>(manager().arenas().values());
            int target = holder.page() * 28 + index;
            if (target >= list.size()) {
                return;
            }
            Arena arena = list.get(target);
            if (event.isRightClick()) {
                openInfo(player, arena);
                return;
            }
            if (event.isShiftClick() && player.hasPermission("auroraplus.minigame.admin")) {
                manager().forceStart(player, arena.id());
                player.closeInventory();
                return;
            }
            player.closeInventory();
            manager().join(player, arena.id());
        } else if ("INFO".equals(holder.view())) {
            if (slot == 31) {
                player.closeInventory();
                manager().join(player, holder.targetName());
            } else if (slot == 49) {
                open(player, 0);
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
}