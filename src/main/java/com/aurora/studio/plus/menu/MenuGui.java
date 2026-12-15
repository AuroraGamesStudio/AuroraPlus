package com.aurora.studio.plus.menu;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.economy.Treasury;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 统一的功能菜单：传送点 / 礼包 / 成就 / 举报 / 经济流水 / 财富排行 / 限价单 / 国库。
 * 全部是 54 格箱子界面，7x4 网格 + 底部功能条，和邮件、公会界面同一套观感。
 */
public final class MenuGui implements Listener {

    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                GRID[index++] = 10 + row * 9 + col;
            }
        }
    }

    public enum View {
        WARPS, KITS, ACHIEVEMENTS, REPORTS, ECONLOG, BALTOP, LIMIT, TREASURY,
        DAILY, MUTES, WARNINGS, JAILS, HUB, NEWFEATURES, NEWCMDS
    }

    private final AuroraPlusPlugin plugin;
    private final Msg msg;

    /** 警告页的筛选目标（null = 全部）。 */
    private final java.util.Map<UUID, String> warnTarget = new java.util.concurrent.ConcurrentHashMap<>();

    /** 流水页的筛选：true = 只看自己，false = 全服。 */
    private final java.util.Map<UUID, Boolean> logSelf = new java.util.concurrent.ConcurrentHashMap<>();

    public MenuGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    private Inventory chest(View view, int page, String title) {
        MenuHolder holder = new MenuHolder("menu", view.name());
        Inventory inventory = Ui.chest(holder, 54, title);
        holder.page(page);
        return inventory;
    }

    private static int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    private static int maxPage(int size) {
        return Math.max(0, (size - 1) / GRID.length);
    }

    // ==================================================================
    // 传送点
    // ==================================================================


    // ==================================================================
    //  功能总览（/menu）：所有功能一个入口，点图标直接进对应界面
    // ==================================================================
    private static final String[][] HUB_ITEMS = {
            {"10", "CHEST", "&e&l邮件", "mail"},
            {"11", "EMERALD", "&a&l系统商店", "shop"},
            {"12", "COMPASS", "&b&l传送点", "warps"},
            {"13", "SHULKER_BOX", "&d&l礼包", "kits"},
            {"14", "NETHER_STAR", "&6&l成就", "achievements"},
            {"15", "PAPER", "&a&l每日签到", "daily"},
            {"16", "WHITE_BANNER", "&e&l公会", "guild"},
            {"19", "GOLD_BLOCK", "&6&l公会国库", "treasury"},
            {"20", "GOLD_INGOT", "&e&l财富排行", "baltop"},
            {"21", "WRITABLE_BOOK", "&7&l经济流水", "eclog"},
            {"22", "CLOCK", "&b&l股票限价单", "limit"},
            {"23", "BOOK", "&c&l举报", "reports"},
            {"24", "BELL", "&c&l禁言管理", "mutes"},
            {"25", "RED_DYE", "&c&l警告记录", "warnings"},
            {"28", "IRON_BARS", "&c&l监狱", "jails"},
            {"29", "MAP", "&e&l服务器规则", "rules"},
            {"30", "BOOK", "&b&l帮助", "help"},
            {"39", "DIAMOND_SWORD", "&b&l小游戏（50 张图）", "minigames"},
            {"31", "PLAYER_HEAD", "&c&l玩家管理", "players"},
            {"32", "GRASS_BLOCK", "&a&l世界管理", "world"},
            {"34", "OAK_FENCE", "&7&l白名单", "whitelist"},
            {"37", "CLOCK", "&e&l自动重启", "autorestart"},
            {"38", "CHEST", "&6&l我的锁", "locks"},
            {"33", "ROTTEN_FLESH", "&7&l垃圾桶（清空背包）", "trash"},
            {"35", "CRAFTING_TABLE", "&6&l实用工具箱", "toolbox"},
            {"40", "NETHER_STAR", "&d&l新功能中心（100 项）", "newfeatures"}
    };

    private static java.util.Map<Material, String> HUB_NAMES = new java.util.HashMap<>();

    public void openHub(Player player) {
        Inventory inventory = chest(View.HUB, 0, "&8极光Plus &7- &b功能总览");
        Ui.frame(inventory);
        for (String[] entry : HUB_ITEMS) {
            int slot = Integer.parseInt(entry[0]);
            Material material = Material.matchMaterial(entry[1]);
            inventory.setItem(slot, Ui.button(material == null ? Material.STONE : material, entry[2],
                    "点击进入", "指令：/" + (entry[3].equals("trash") ? "trash" : entry[3])));
        }
        inventory.setItem(4, Ui.icon(Material.NETHER_STAR, "&b&l极光Plus 功能总览", List.of(
                Ui.SEP,
                "  &f&l▶ &6服务器: &f" + org.bukkit.Bukkit.getServer().getName(),
                "  &f&l▶ &6在线: &f" + org.bukkit.Bukkit.getOnlinePlayers().size(),
                "  &f&l▶ &7所有功能都能用界面操作，不用记指令",
                Ui.SEP)));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void handleHub(Player player, int slot) {
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        for (String[] entry : HUB_ITEMS) {
            if (Integer.parseInt(entry[0]) != slot) {
                continue;
            }
            switch (entry[3]) {
                case "mail" -> plugin.mailGui().openList(player);
                case "shop" -> plugin.shopGui().openCategories(player);
                case "warps" -> openWarps(player);
                case "kits" -> openKits(player);
                case "achievements" -> openAchievements(player);
                case "daily" -> openDaily(player);
                case "guild" -> player.performCommand("guild");
                case "treasury" -> openTreasury(player);
                case "baltop" -> openBaltop(player);
                case "eclog" -> openEconLog(player);
                case "limit" -> openLimit(player);
                case "reports" -> openReports(player);
                case "mutes" -> openMutes(player);
                case "warnings" -> openWarnings(player, null);
                case "jails" -> openJails(player);
                case "rules" -> {
                    player.closeInventory();
                    player.performCommand("rules");
                }
                case "help" -> {
                    player.closeInventory();
                    player.performCommand("ap help");
                }
                case "minigames" -> plugin.minigameGui().open(player, 0);
                case "players" -> plugin.playerPanel().open(player, 0);
                case "world" -> plugin.worldAdmin().open(player, 0);
                case "whitelist" -> plugin.whitelistGui().open(player, 0);
                case "autorestart" -> plugin.autoRestart().open(player);
                case "locks" -> plugin.chestLock().openList(player, 0);
                case "toolbox" -> plugin.moreTools().openToolbox(player);
                case "newfeatures" -> openNewFeatures(player);
                case "trash" -> {
                    player.getInventory().clear();
                    msg.send(player, "&a背包已清空。");
                    openHub(player);
                }
                default -> {
                }
            }
            return;
        }
    }

    // ==================================================================
    //  新功能中心：5 大类 × 20 项
    // ==================================================================
    private static final String[][] NEW_CATS = {
            {"GRASS_BLOCK", "&a&l世界与环境",
                    "晴天=sun|下雨=rain|雷暴=storm|设为白天=day|设为夜晚=night|锁定时间=locktime"
                            + "|锁定天气=lockweather|世界列表=worldinfo|创建世界=worldcreate <名字>"
                            + "|卸载世界=worlddel <名字> confirm|跨世界传送=worldgoto <名字>|设置世界出生点=worldspawnset"
                            + "|世界难度=worlddiff|世界种子=worldseed|区块信息=chunkinfo|方块信息=blockinfo"
                            + "|所在生态=biome|光照等级=lightlevel|史莱姆区块=slimechunk|附近结构=structures"},
            {"BOOK", "&b&l玩家工具",
                    "分享坐标=sharecoords|与玩家距离=distance <玩家>|计时器=timer <秒>|便签=note"
                            + "|待办= todo|计算器=calc 1+2*3|掷骰子=roll|随机选择=choose a b c|查询UUID=uuid"
                            + "|查询延迟=latency|服务器信息=serverinfo|TPS记录=tpslog|内存=mem|运行时长=uptime"
                            + "|物品资料=itemdb|合成配方=recipe|药水资料=potioninfo|附魔详情=enchantinfo"
                            + "|写书=book|改告示牌=sign set 1 文字|快捷栏=hotbar list"},
            {"REDSTONE_TORCH", "&c&l管理工具",
                    "方块记录=inspect|管理聊天=staffchat|管理模式=adminmode|封锁服务器=lockdown"
                            + "|玩家备注=playernote|登录历史=althistory|小号检测=altcheck|聊天记录=chatlog"
                            + "|命令记录=cmdlog|性能检查=lagcheck|清理实体=chunkclear|卸载区块=forceunload"
                            + "|挖矿比例=xraycheck|隐身列表=vanishlist|冻结全体=freezeall|备份世界=backupworld"
                            + "|全体回出生点=setspawnall|全体治疗=healall|全体喂饱=feedall"},
            {"GOLD_INGOT", "&6&l经济与社交",
                    "每日任务=quest|等级=level|老虎机=slot 50|21点=blackjack 50|抛硬币=coinflip 正 50"
                            + "|决斗=duel|组队=team|结婚=marriage|兑换券=voucher|税率=tax|领工资=salary"
                            + "|买彩票=ticket|物品估价=pricecheck|总资产=networth|收入=income|支出=expense"
                            + "|预算=budget|贷款=loan|利息=interest|投资=invest 100"},
            {"FIREWORK_ROCKET", "&d&l趣味与展示",
                    "坐骑=mount|宠物=pet|气泡=bubble|翅膀=wings|粒子=particle|表情=emoji"
                            + "|名字颜色=namecolor red|聊天颜色=chatcolor yellow|前缀=prefix|后缀=suffix"
                            + "|全息文字=hologram|NPC=npc|雕像=statue|涂鸦=paint|蓝图=blueprint"
                            + "|建筑保存=schematic|建筑复制=buildcopy|音乐=music|笑话=joke|谜语=riddle"},
    };

    public void openNewFeatures(Player player) {
        MenuHolder holder = new MenuHolder("menu", "NEWFEATURES");
        Inventory inventory = Ui.chest(holder, 54, "&8新功能中心 &7- &d100 项");
        Ui.frame(inventory);
        int slot = 10;
        for (String[] category : NEW_CATS) {
            Material material = Material.matchMaterial(category[0]);
            inventory.setItem(slot++, Ui.button(material == null ? Material.STONE : material, category[1],
                    "点击查看这一类", "共 " + category[2].split("\\|").length + " 个功能"));
        }
        inventory.setItem(4, Ui.icon(Material.NETHER_STAR, "&d&l新功能中心", List.of(
                Ui.SEP,
                "  &f&l▶ &6五个分类，共 100 个功能",
                "  &f&l▶ &7点进去后直接点功能就能用",
                Ui.SEP)));
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void handleNewFeatures(Player player, int slot) {
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            openHub(player);
            return;
        }
        int index = slot - 10;
        if (index < 0 || index >= NEW_CATS.length) {
            return;
        }
        openNewCommands(player, index);
    }

    private void openNewCommands(Player player, int category) {
        String[] data = NEW_CATS[category];
        MenuHolder holder = new MenuHolder("menu", "NEWCMDS");
        holder.page(category);
        Inventory inventory = Ui.chest(holder, 54, "&8" + org.bukkit.ChatColor.stripColor(
                com.aurora.studio.plus.util.Text.color(data[1])));
        Ui.frame(inventory);
        String[] items = data[2].split("\\|");
        int slot = 10;
        for (String item : items) {
            String[] pair = item.split("=", 2);
            String label = pair[0].trim();
            String command = pair.length > 1 ? pair[1].trim() : label;
            if (slot % 9 == 8) {
                slot += 2;
            }
            if (slot >= 44) {
                break;
            }
            inventory.setItem(slot++, Ui.button(Material.PAPER, "&f" + label,
                    "点击执行", "指令：/" + command));
        }
        inventory.setItem(49, Ui.button(Material.ARROW, "&7&l返回分类", "回到新功能中心"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void handleNewCommands(Player player, MenuHolder holder, int slot) {
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 49) {
            openNewFeatures(player);
            return;
        }
        int category = holder.page();
        if (category < 0 || category >= NEW_CATS.length) {
            return;
        }
        String[] items = NEW_CATS[category][2].split("\\|");
        int index = 0;
        int probe = 10;
        for (String item : items) {
            if (probe % 9 == 8) {
                probe += 2;
            }
            if (probe >= 44) {
                break;
            }
            if (probe == slot) {
                String[] pair = item.split("=", 2);
                String command = pair.length > 1 ? pair[1].trim() : pair[0].trim();
                player.closeInventory();
                player.performCommand(command);
                return;
            }
            probe++;
            index++;
        }
    }

    public void openWarps(Player player) {
        openWarps(player, 0);
    }

    private void openWarps(Player player, int page) {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("warps");
        List<String> names = section == null ? new ArrayList<>() : new ArrayList<>(section.getKeys(false));
        names.sort(String::compareTo);
        int current = Math.max(0, Math.min(page, maxPage(names.size())));
        Inventory inventory = chest(View.WARPS, current, "&8传送点 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= names.size()) {
                break;
            }
            String name = names.get(index);
            Object raw = section.get(name);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            if (raw instanceof Location location) {
                lore.add("  &f&l▶ &6世界: &e" + location.getWorld().getName());
                lore.add("  &f&l▶ &6坐标: &e" + location.getBlockX() + ", " + location.getBlockY()
                        + ", " + location.getBlockZ());
            } else {
                lore.add("  &c坐标已失效，请重新 /setwarp");
            }
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &b点击传送");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(Material.ENDER_PEARL, "&b&l" + name, lore));
        }

        inventory.setItem(4, Ui.icon(Material.COMPASS, "&b&l公共传送点", List.of(
                Ui.SEP,
                "  &f&l▶ &6数量: &e" + names.size(),
                "  &f&l▶ &7管理: &f/setwarp &7/ &f/delwarp",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(names.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 礼包
    // ==================================================================

    public void openKits(Player player) {
        openKits(player, 0);
    }

    private void openKits(Player player, int page) {
        ConfigurationSection kits = plugin.auxiliary() == null ? null : plugin.auxiliary().kits();
        List<String> names = kits == null ? new ArrayList<>() : new ArrayList<>(kits.getKeys(false));
        names.sort(String::compareTo);
        int current = Math.max(0, Math.min(page, maxPage(names.size())));
        Inventory inventory = chest(View.KITS, current, "&8礼包 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= names.size()) {
                break;
            }
            String name = names.get(index);
            ConfigurationSection kit = kits.getConfigurationSection(name);
            if (kit == null) {
                continue;
            }
            String permission = kit.getString("permission", "");
            boolean allowed = permission.isEmpty() || player.hasPermission(permission);
            long remain = plugin.auxiliary().kitRemain(player, name);
            long cooldown = kit.getLong("cooldown-seconds", 86400L);

            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6冷却: &e" + (cooldown / 3600L) + " &7小时");
            lore.add("  &f&l▶ &6状态: " + (!allowed ? "&c无权限"
                    : remain > 0L ? "&e冷却中 &7(剩 " + (remain / 1000L / 60L + 1L) + " 分钟)" : "&a可领取"));
            lore.add("&7  ──────────");
            List<String> items = kit.getStringList("items");
            int shown = 0;
            for (String spec : items) {
                if (shown++ >= 6) {
                    lore.add("  &7…还有 " + (items.size() - 6) + " 项");
                    break;
                }
                lore.add("  &f• &7" + spec);
            }
            lore.add(Ui.SEP);
            lore.add(allowed && remain <= 0L ? "  &f&l▶ &a点击领取" : "  &7暂时不能领取");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(allowed && remain <= 0L ? Material.CHEST : Material.BARRIER,
                    "&e&l" + name, lore));
        }

        inventory.setItem(4, Ui.icon(Material.ENDER_CHEST, "&b&l礼包中心", List.of(
                Ui.SEP,
                "  &f&l▶ &6礼包数: &e" + names.size(),
                "  &f&l▶ &7配置: &fconfig.yml &7→ &fauxiliary.kits",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(names.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 成就
    // ==================================================================

    public void openAchievements(Player player) {
        openAchievements(player, 0);
    }

    private void openAchievements(Player player, int page) {
        List<ConfigurationSection> definitions = plugin.achievements() == null
                ? new ArrayList<>() : plugin.achievements().definitionsView();
        Set<String> owned = plugin.achievements() == null
                ? Set.of() : plugin.achievements().unlockedView(player.getUniqueId());
        int current = Math.max(0, Math.min(page, maxPage(definitions.size())));
        Inventory inventory = chest(View.ACHIEVEMENTS, current, "&8成就 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= definitions.size()) {
                break;
            }
            ConfigurationSection definition = definitions.get(index);
            String id = definition.getString("id", definition.getName());
            String name = definition.getString("name", id);
            String type = definition.getString("type", "balance").toLowerCase(Locale.ROOT);
            double target = definition.getDouble("value", 0.0D);
            double now;
            String unit;
            switch (type) {
                case "playtime" -> {
                    now = player.getTicksLived() / 20.0D / 3600.0D;
                    unit = " 小时";
                }
                case "level" -> {
                    now = player.getLevel();
                    unit = " 级";
                }
                default -> {
                    now = plugin.economy().balance(player.getUniqueId());
                    unit = "";
                }
            }
            boolean unlocked = owned.contains(id);
            double progress = target <= 0.0D ? 1.0D : Math.min(1.0D, now / target);

            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6条件: &e" + type + " ≥ " + String.format("%.0f", target) + unit);
            lore.add("  &f&l▶ &6进度: &e" + String.format("%.0f", now) + " / " + String.format("%.0f", target));
            lore.add("  &f&l▶ &6进度条: &a" + bar(progress));
            double reward = definition.getDouble("reward", 0.0D);
            if (reward > 0.0D) {
                lore.add("  &f&l▶ &6奖励: &e" + plugin.economy().format(reward));
            }
            lore.add(Ui.SEP);
            lore.add(unlocked ? "  &a✔ 已解锁" : "  &7✘ 未解锁");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(unlocked ? Material.ENCHANTED_BOOK : Material.BOOK,
                    (unlocked ? "&a&l" : "&7&l") + name, lore));
        }

        inventory.setItem(4, Ui.icon(Material.NETHER_STAR, "&b&l成就墙", List.of(
                Ui.SEP,
                "  &f&l▶ &6已解锁: &a" + owned.size() + " &7/ &e" + definitions.size(),
                "  &f&l▶ &7后台每几秒自动检测一次",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(definitions.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private static String bar(double progress) {
        int filled = (int) Math.round(Math.max(0.0D, Math.min(1.0D, progress)) * 20.0D);
        return "▮".repeat(filled) + "&8" + "▮".repeat(20 - filled);
    }

    // ==================================================================
    // 举报工单
    // ==================================================================

    public void openReports(Player player) {
        openReports(player, 0);
    }

    private void openReports(Player player, int page) {
        if (!player.isOp() && !player.hasPermission("auroraplus.ops.reports")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        List<com.aurora.studio.plus.feature.OpsTools.Report> reports = plugin.opsTools() == null
                ? new ArrayList<>() : plugin.opsTools().openReports();
        int current = Math.max(0, Math.min(page, maxPage(reports.size())));
        Inventory inventory = chest(View.REPORTS, current, "&8举报工单 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= reports.size()) {
                break;
            }
            com.aurora.studio.plus.feature.OpsTools.Report report = reports.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6编号: &7#" + report.id());
            lore.add("  &f&l▶ &6举报人: &e" + report.reporter());
            lore.add("  &f&l▶ &6被举报: &c" + report.target());
            lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(report.created()));
            lore.add("&7  ──────────");
            for (String line : wrap(report.reason(), 36, 4)) {
                lore.add("  &f" + line);
            }
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a点击标记为已处理");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(report.target()),
                    "&e&l" + report.target() + " &7#" + report.id(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.PAPER, "&b&l待处理举报", List.of(
                Ui.SEP,
                "  &f&l▶ &6待处理: &c" + reports.size() + " &7条",
                "  &f&l▶ &7玩家用 &f/report <玩家> <理由> &7提交",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(reports.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 经济流水
    // ==================================================================

    public void openEconLog(Player player) {
        openEconLog(player, 0, true);
    }

    private void openEconLog(Player player, int page, boolean self) {
        if (!self && !player.isOp() && !player.hasPermission("auroraplus.ops.eclog")) {
            self = true;
        }
        UUID filter = self ? player.getUniqueId() : null;
        List<Object[]> rows = plugin.db().economyLog(filter, 300);
        int current = Math.max(0, Math.min(page, maxPage(rows.size())));
        Inventory inventory = chest(View.ECONLOG, current, "&8经济流水 &7- " + (self ? "&b我自己" : "&b全服"));
        Ui.frame(inventory);
        logSelf.put(player.getUniqueId(), self);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= rows.size()) {
                break;
            }
            Object[] row = rows.get(index);
            String name = (String) row[0];
            double delta = (Double) row[1];
            double after = (Double) row[2];
            String reason = (String) row[3];
            long created = (Long) row[4];
            boolean gain = delta >= 0.0D;
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6玩家: &e" + (name == null ? "?" : name));
            lore.add("  &f&l▶ &6变动: " + (gain ? "&a+" : "&c") + plugin.economy().format(delta));
            lore.add("  &f&l▶ &6结余: &e" + plugin.economy().format(after));
            lore.add("  &f&l▶ &6原因: &7" + (reason == null ? "-" : reason));
            lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(created));
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(gain ? Material.EMERALD : Material.REDSTONE,
                    (gain ? "&a+" : "&c") + plugin.economy().format(delta) + " &7· &f"
                            + (name == null ? "?" : name), lore));
        }

        inventory.setItem(4, Ui.icon(Material.WRITABLE_BOOK, "&b&l经济流水", List.of(
                Ui.SEP,
                "  &f&l▶ &6范围: &e" + (self ? "只看自己" : "全服"),
                "  &f&l▶ &6条数: &e" + rows.size(),
                "  &f&l▶ &7只保留内存中最近 300 条",
                Ui.SEP)));
        inventory.setItem(47, Ui.button(Material.LEVER, "&b&l切换范围", self ? "当前：只看自己 → 点我切全服" : "当前：全服 → 点我切自己"));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(rows.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 财富排行
    // ==================================================================

    public void openBaltop(Player player) {
        openBaltop(player, 0);
    }

    private void openBaltop(Player player, int page) {
        List<Object[]> rows = plugin.db().topBalances(100);
        int current = Math.max(0, Math.min(page, maxPage(rows.size())));
        Inventory inventory = chest(View.BALTOP, current, "&8财富排行 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= rows.size()) {
                break;
            }
            Object[] row = rows.get(index);
            UUID uuid = (UUID) row[0];
            String name = (String) row[1];
            double balance = (Double) row[2];
            int rank = index + 1;
            String color = rank == 1 ? "&6&l" : rank == 2 ? "&7&l" : rank == 3 ? "&c&l" : "&f";
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6名次: " + color + "#" + rank);
            lore.add("  &f&l▶ &6余额: &e" + plugin.economy().format(balance));
            lore.add(Ui.SEP);
            OfflinePlayer owner = uuid == null ? Bukkit.getOfflinePlayer(name) : Bukkit.getOfflinePlayer(uuid);
            inventory.setItem(GRID[i], Ui.head(owner, color + "#" + rank + " &e" + (name == null ? "?" : name), lore));
        }

        inventory.setItem(4, Ui.icon(Material.GOLD_BLOCK, "&6&l全服财富榜", List.of(
                Ui.SEP,
                "  &f&l▶ &6上榜人数: &e" + rows.size(),
                "  &f&l▶ &6我的余额: &e" + plugin.economy().format(plugin.economy().balance(player.getUniqueId())),
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(rows.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 限价单
    // ==================================================================

    private record Order(long id, String symbol, String side, long shares, double limit) {
    }

    private List<Order> openOrders(Player player) {
        List<Order> orders = new ArrayList<>();
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, symbol, side, shares, limit_price FROM ap_stock_orders"
                             + " WHERE owner = ? AND status = 'open' ORDER BY id")) {
            statement.setString(1, player.getUniqueId().toString());
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    orders.add(new Order(set.getLong(1), set.getString(2), set.getString(3),
                            set.getLong(4), set.getDouble(5)));
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().fine("读取限价单失败：" + throwable.getMessage());
        }
        return orders;
    }

    public void openLimit(Player player) {
        openLimit(player, 0);
    }

    private void openLimit(Player player, int page) {
        List<Order> orders = openOrders(player);
        int current = Math.max(0, Math.min(page, maxPage(orders.size())));
        Inventory inventory = chest(View.LIMIT, current, "&8我的限价单 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= orders.size()) {
                break;
            }
            Order order = orders.get(index);
            boolean buy = "BUY".equals(order.side());
            var stock = plugin.stocks().get(order.symbol());
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6编号: &7#" + order.id());
            lore.add("  &f&l▶ &6方向: " + (buy ? "&a买入" : "&c卖出"));
            lore.add("  &f&l▶ &6股数: &e" + order.shares());
            lore.add("  &f&l▶ &6限价: &e" + String.format("%.2f", order.limit()));
            lore.add("  &f&l▶ &6现价: &e" + (stock == null ? "?" : String.format("%.2f", stock.price())));
            lore.add("  &f&l▶ &6触发: " + (stock == null ? "&7未知"
                    : (buy ? stock.price() <= order.limit() : stock.price() >= order.limit())
                    ? "&a已满足，下轮撮合成交" : "&7等待中"));
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &c点击撤单");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(buy ? Material.LIME_DYE : Material.RED_DYE,
                    (buy ? "&a&l买入 " : "&c&l卖出 ") + order.symbol(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.CLOCK, "&b&l限价单", List.of(
                Ui.SEP,
                "  &f&l▶ &6我的挂单: &e" + orders.size(),
                "  &f&l▶ &7每 30 秒撮合一次，按市价成交",
                Ui.SEP)));
        inventory.setItem(47, Ui.button(Material.WRITABLE_BOOK, "&a&l新建挂单", "格式：代码 方向 股数 价格",
                "例：AURORA buy 10 120"));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(orders.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void placeOrder(Player player) {
        plugin.prompts().ask(player, "&7输入：&f代码 方向 股数 价格 &7（例：&fAURORA buy 10 120&7）", input -> {
            String[] parts = input.trim().split("\\s+");
            if (parts.length < 4) {
                msg.send(player, "&c格式不对，需要 4 段：代码 方向 股数 价格。");
                return;
            }
            String symbol = parts[0].toUpperCase(Locale.ROOT);
            if (plugin.stocks().get(symbol) == null) {
                msg.send(player, "&c没有这个股票代码：&f" + symbol);
                return;
            }
            String side = parts[1].equalsIgnoreCase("sell") ? "SELL" : "BUY";
            long shares;
            double price;
            try {
                shares = Long.parseLong(parts[2]);
                price = Double.parseDouble(parts[3]);
            } catch (NumberFormatException exception) {
                msg.send(player, "&c股数或价格不是数字。");
                return;
            }
            if (shares <= 0L || price <= 0.0D) {
                msg.send(player, "&c股数和价格必须大于 0。");
                return;
            }
            try (Connection connection = plugin.db().connection();
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT INTO ap_stock_orders (owner, owner_name, symbol, side, shares, limit_price, created)"
                                 + " VALUES (?,?,?,?,?,?,?)")) {
                statement.setString(1, player.getUniqueId().toString());
                statement.setString(2, player.getName());
                statement.setString(3, symbol);
                statement.setString(4, side);
                statement.setLong(5, shares);
                statement.setDouble(6, price);
                statement.setLong(7, System.currentTimeMillis());
                statement.executeUpdate();
            } catch (Throwable throwable) {
                msg.send(player, "&c挂单失败：&f" + throwable.getMessage());
                return;
            }
            msg.send(player, "&a已挂" + (side.equals("BUY") ? "买入" : "卖出") + "单：&f" + symbol
                    + " &7" + shares + " 股 @ " + price);
            openLimit(player);
        });
    }

    private void cancelOrder(Player player, long id) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ap_stock_orders SET status = 'cancel' WHERE id = ? AND owner = ? AND status = 'open'")) {
            statement.setLong(1, id);
            statement.setString(2, player.getUniqueId().toString());
            if (statement.executeUpdate() > 0) {
                msg.send(player, "&a已撤单 &f#" + id);
            } else {
                msg.send(player, "&c没有这条挂单。");
            }
        } catch (Throwable throwable) {
            msg.send(player, "&c撤单失败。");
        }
        openLimit(player);
    }

    // ==================================================================
    // 国库
    // ==================================================================

    public void openTreasury(Player player) {
        openTreasury(player, 0);
    }

    private void openTreasury(Player player, int page) {
        if (!player.isOp() && !player.hasPermission("auroraplus.ops.treasury")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        List<Object[]> rows = plugin.db().economyLog(Treasury.account(), 300);
        int current = Math.max(0, Math.min(page, maxPage(rows.size())));
        Inventory inventory = chest(View.TREASURY, current, "&8国库 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= rows.size()) {
                break;
            }
            Object[] row = rows.get(index);
            double delta = (Double) row[1];
            double after = (Double) row[2];
            String reason = (String) row[3];
            long created = (Long) row[4];
            boolean gain = delta >= 0.0D;
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6变动: " + (gain ? "&a+" : "&c") + plugin.economy().format(delta));
            lore.add("  &f&l▸ &6结余: &e" + plugin.economy().format(after));
            lore.add("  &f&l▶ &6来源: &7" + (reason == null ? "-" : reason));
            lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(created));
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(gain ? Material.GOLD_INGOT : Material.GOLD_NUGGET,
                    (gain ? "&6+" : "&c") + plugin.economy().format(delta), lore));
        }

        inventory.setItem(4, Ui.icon(Material.GOLD_BLOCK, "&6&l国库", List.of(
                Ui.SEP,
                "  &f&l▶ &6当前余额: &e" + plugin.economy().format(plugin.treasury().balance()),
                "  &f&l▶ &7市场税 / /pay 税自动汇入",
                "  &f&l▶ &6流水条数: &e" + rows.size(),
                Ui.SEP)));
        inventory.setItem(47, Ui.button(Material.GOLD_INGOT, "&a&l拨款", "格式：玩家 金额"));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(rows.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void payFromTreasury(Player player) {
        plugin.prompts().ask(player, "&7输入：&f玩家 金额", input -> {
            String[] parts = input.trim().split("\\s+");
            if (parts.length < 2) {
                msg.send(player, "&c格式不对，需要 玩家 金额。");
                return;
            }
            Player target = Bukkit.getPlayerExact(parts[0]);
            if (target == null) {
                msg.send(player, "&c玩家不在线。");
                return;
            }
            double amount;
            try {
                amount = Double.parseDouble(parts[1]);
            } catch (NumberFormatException exception) {
                msg.send(player, "&c金额不是数字。");
                return;
            }
            if (amount <= 0.0D || plugin.treasury().balance() + 1.0E-6D < amount) {
                msg.send(player, "&c国库余额不足。");
                return;
            }
            plugin.economy().withdraw(Treasury.account(), amount);
            plugin.economy().deposit(target.getUniqueId(), amount);
            msg.send(player, "&a已从国库拨付 &e" + plugin.economy().format(amount) + " &a给 &f" + target.getName());
            msg.send(target, "&a收到国库拨款：&e" + plugin.economy().format(amount));
            openTreasury(player);
        });
    }

    // ==================================================================
    // 每日签到
    // ==================================================================

    public void openDaily(Player player) {
        var daily = plugin.daily();
        var info = daily == null ? null : daily.info(player.getUniqueId());
        Inventory inventory = chest(View.DAILY, 0, "&8每日签到 &7- &b极光Plus");
        Ui.frame(inventory);

        inventory.setItem(4, Ui.icon(Material.PAPER, "&b&l签到面板", List.of(
                Ui.SEP,
                "  &f&l▶ &6今日状态: " + (info != null && info.claimedToday() ? "&a已签到" : "&e还没签"),
                "  &f&l▶ &6连签天数: &e" + (info == null ? 0 : info.streak()) + " &7天",
                "  &f&l▶ &6下次奖励: &e" + plugin.economy().format(info == null ? 0.0D : info.nextReward()),
                Ui.SEP)));

        int streak = info == null ? 0 : info.streak();
        for (int day = 1; day <= 7; day++) {
            boolean reached = streak >= day;
            inventory.setItem(27 + day, Ui.icon(reached ? Material.LIME_DYE : Material.GRAY_DYE,
                    (reached ? "&a&l第 " : "&7第 ") + day + " 天",
                    List.of(Ui.SEP,
                            "  &f&l▶ &6奖励: &e" + plugin.economy().format(daily == null ? 0.0D : daily.rewardForStreak(day)),
                            "  &f&l▶ " + (reached ? "&a已达成" : "&7未达成"),
                            Ui.SEP)));
        }

        boolean claimed = info != null && info.claimedToday();
        inventory.setItem(22, Ui.icon(claimed ? Material.GRAY_DYE : Material.LIME_DYE,
                claimed ? "&7&l今天已签到" : "&a&l点击签到",
                List.of(Ui.SEP,
                        "  &f&l▶ &6今日奖励: &e" + plugin.economy().format(info == null ? 0.0D : info.nextReward()),
                        "  &f&l▶ &7每天 0 点刷新，断签会从第 1 天重新算",
                        Ui.SEP)));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 禁言列表
    // ==================================================================

    public void openMutes(Player player) {
        openMutes(player, 0);
    }

    private void openMutes(Player player, int page) {
        if (!player.isOp() && !player.hasPermission("auroraplus.ops.mute")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        List<com.aurora.studio.plus.feature.AdminTools.Mute> mutes = plugin.adminTools() == null
                ? new ArrayList<>() : plugin.adminTools().mutes();
        int current = Math.max(0, Math.min(page, maxPage(mutes.size())));
        Inventory inventory = chest(View.MUTES, current, "&8禁言列表 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= mutes.size()) {
                break;
            }
            var mute = mutes.get(index);
            long remain = Math.max(0L, mute.until() - System.currentTimeMillis());
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6玩家: &f" + mute.name());
            lore.add("  &f&l▶ &6剩余: &e" + (remain / 60_000L + 1L) + " &7分钟");
            lore.add("  &f&l▶ &6理由: &7" + mute.reason());
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a点击解除禁言");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(mute.uuid()), "&c&l" + mute.name(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.BARRIER, "&c&l当前禁言", List.of(
                Ui.SEP,
                "  &f&l▶ &6人数: &e" + mutes.size(),
                "  &f&l▶ &7指令：&f/mute <玩家> [分钟] [理由]",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(mutes.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 警告记录
    // ==================================================================

    public void openWarnings(Player player, String target) {
        warnTarget.put(player.getUniqueId(), target == null ? "" : target);
        openWarnings(player, 0, target);
    }

    private void openWarnings(Player player, int page, String target) {
        if (!player.isOp() && !player.hasPermission("auroraplus.ops.warn")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        List<com.aurora.studio.plus.feature.AdminTools.Warn> warns = plugin.adminTools() == null
                ? new ArrayList<>() : plugin.adminTools().warnings(target);
        int current = Math.max(0, Math.min(page, maxPage(warns.size())));
        Inventory inventory = chest(View.WARNINGS, current,
                "&8警告记录 &7- " + (target == null || target.isBlank() ? "&b全部" : "&b" + target));
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= warns.size()) {
                break;
            }
            var warn = warns.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6编号: &7#" + warn.id());
            lore.add("  &f&l▶ &6玩家: &f" + warn.name());
            lore.add("  &f&l▶ &6理由: &7" + warn.reason());
            lore.add("  &f&l▶ &6操作人: &7" + warn.by());
            lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(warn.created()));
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &c点击删除这条警告");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.icon(Material.RED_DYE, "&c&l警告 #" + warn.id(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.BOOK, "&c&l警告记录", List.of(
                Ui.SEP,
                "  &f&l▶ &6筛选: &e" + (target == null || target.isBlank() ? "全部玩家" : target),
                "  &f&l▶ &6条数: &e" + warns.size(),
                "  &f&l▶ &7指令：&f/warn <玩家> <理由>",
                Ui.SEP)));
        inventory.setItem(47, Ui.button(Material.LEVER, "&b&l只看全部", "清除玩家筛选"));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(warns.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 监狱在押名单
    // ==================================================================

    public void openJails(Player player) {
        openJails(player, 0);
    }

    private void openJails(Player player, int page) {
        if (!player.isOp() && !player.hasPermission("auroraplus.ops.jail")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        List<com.aurora.studio.plus.feature.Jail.Inmate> inmates = plugin.jail() == null
                ? new ArrayList<>() : plugin.jail().list();
        int current = Math.max(0, Math.min(page, maxPage(inmates.size())));
        Inventory inventory = chest(View.JAILS, current, "&8监狱在押 &7- &b极光Plus");
        Ui.frame(inventory);

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= inmates.size()) {
                break;
            }
            var inmate = inmates.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6玩家: &f" + inmate.name());
            lore.add("  &f&l▶ &6刑期: &e" + (inmate.permanent() ? "永久"
                    : TimeUtil.duration(inmate.remain())));
            lore.add("  &f&l▶ &6理由: &7" + inmate.reason());
            lore.add("  &f&l▶ &6关押人: &7" + inmate.by());
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a点击释放");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(inmate.uuid()),
                    "&c&l" + inmate.name(), lore));
        }

        inventory.setItem(4, Ui.icon(Material.IRON_BARS, "&c&l监狱", List.of(
                Ui.SEP,
                "  &f&l▶ &6在押: &e" + inmates.size() + " &7人",
                "  &f&l▶ &7指令：&f/setjail &7/ &f/jail <玩家> [分钟]",
                Ui.SEP)));
        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "共 " + (maxPage(inmates.size()) + 1) + " 页"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "当前第 " + (current + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 事件
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof MenuHolder holder) || !"menu".equals(holder.owner())) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(top)) {
            return;
        }
        int slot = event.getRawSlot();
        try {
            View view = View.valueOf(holder.view());
            switch (view) {
                case WARPS -> handleWarps(player, holder, slot);
                case KITS -> handleKits(player, holder, slot);
                case ACHIEVEMENTS -> handleSimple(player, holder, slot, View.ACHIEVEMENTS);
                case REPORTS -> handleReports(player, holder, slot);
                case ECONLOG -> handleEconLog(player, holder, slot);
                case BALTOP -> handleSimple(player, holder, slot, View.BALTOP);
                case LIMIT -> handleLimit(player, holder, slot);
                case TREASURY -> handleTreasury(player, holder, slot);
                case DAILY -> handleDaily(player, slot);
                case MUTES -> handleMutes(player, holder, slot);
                case WARNINGS -> handleWarnings(player, holder, slot);
                case JAILS -> handleJails(player, holder, slot);
                case HUB -> handleHub(player, slot);
                case NEWFEATURES -> handleNewFeatures(player, slot);
                case NEWCMDS -> handleNewCommands(player, holder, slot);
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void handleWarps(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            ConfigurationSection section = plugin.getConfig().getConfigurationSection("warps");
            if (section == null) {
                return;
            }
            List<String> names = new ArrayList<>(section.getKeys(false));
            names.sort(String::compareTo);
            int target = holder.page() * GRID.length + index;
            if (target >= names.size()) {
                return;
            }
            String name = names.get(target);
            Object raw = section.get(name);
            if (raw instanceof Location location) {
                player.closeInventory();
                player.teleport(location);
                msg.send(player, "&a已传送到 &f" + name);
            } else {
                msg.send(player, "&c这个传送点坐标已失效，请重新 /setwarp。");
            }
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleKits(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            ConfigurationSection kits = plugin.auxiliary() == null ? null : plugin.auxiliary().kits();
            if (kits == null) {
                return;
            }
            List<String> names = new ArrayList<>(kits.getKeys(false));
            names.sort(String::compareTo);
            int target = holder.page() * GRID.length + index;
            if (target >= names.size()) {
                return;
            }
            String name = names.get(target);
            if (plugin.auxiliary().giveKit(player, name)) {
                openKits(player, holder.page());
            }
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleSimple(Player player, MenuHolder holder, int slot, View view) {
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleReports(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<com.aurora.studio.plus.feature.OpsTools.Report> reports = plugin.opsTools().openReports();
            int target = holder.page() * GRID.length + index;
            if (target >= reports.size()) {
                return;
            }
            long id = reports.get(target).id();
            if (plugin.opsTools().closeReport(id, player.getName())) {
                msg.send(player, "&a已处理举报 &f#" + id);
            } else {
                msg.send(player, "&c这条举报不存在。");
            }
            openReports(player, holder.page());
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleEconLog(Player player, MenuHolder holder, int slot) {
        if (slot == 47) {
            boolean self = !logSelf.getOrDefault(player.getUniqueId(), true);
            openEconLog(player, 0, self);
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleLimit(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<Order> orders = openOrders(player);
            int target = holder.page() * GRID.length + index;
            if (target >= orders.size()) {
                return;
            }
            cancelOrder(player, orders.get(target).id());
            return;
        }
        if (slot == 47) {
            placeOrder(player);
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleTreasury(Player player, MenuHolder holder, int slot) {
        if (slot == 47) {
            payFromTreasury(player);
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleDaily(Player player, int slot) {
        if (slot == 22) {
            var daily = plugin.daily();
            if (daily == null) {
                return;
            }
            var claim = daily.claim(player);
            switch (claim.result()) {
                case OK -> msg.send(player, "&a签到成功！连签 &e" + claim.streak() + " &a天，获得 &e"
                        + plugin.economy().format(claim.reward()));
                case ALREADY -> msg.send(player, "&7今天已经签过了，明天再来。");
                case DISABLED -> msg.send(player, "&c签到已关闭。");
            }
            openDaily(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleMutes(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<com.aurora.studio.plus.feature.AdminTools.Mute> mutes = plugin.adminTools().mutes();
            int target = holder.page() * GRID.length + index;
            if (target >= mutes.size()) {
                return;
            }
            var mute = mutes.get(target);
            if (plugin.adminTools().unmute(mute.uuid())) {
                msg.send(player, "&a已解除 &f" + mute.name() + " &a的禁言。");
            }
            openMutes(player, holder.page());
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleWarnings(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            String filter = warnTarget.get(player.getUniqueId());
            List<com.aurora.studio.plus.feature.AdminTools.Warn> warns = plugin.adminTools().warnings(filter);
            int target = holder.page() * GRID.length + index;
            if (target >= warns.size()) {
                return;
            }
            long id = warns.get(target).id();
            if (plugin.adminTools().removeWarning(id)) {
                msg.send(player, "&7已删除警告 &f#" + id);
            }
            openWarnings(player, holder.page(), filter);
            return;
        }
        if (slot == 47) {
            warnTarget.remove(player.getUniqueId());
            openWarnings(player, 0, null);
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    private void handleJails(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<com.aurora.studio.plus.feature.Jail.Inmate> inmates = plugin.jail().list();
            int target = holder.page() * GRID.length + index;
            if (target >= inmates.size()) {
                return;
            }
            var inmate = inmates.get(target);
            Player online = Bukkit.getPlayer(inmate.uuid());
            if (online != null) {
                plugin.jail().release(online, true);
                msg.send(online, "&a你被释放了。");
            } else {
                plugin.jail().releaseOffline(inmate.uuid());
            }
            msg.send(player, "&a已释放 &f" + inmate.name() + "&a。");
            openJails(player, holder.page());
            return;
        }
        if (bottomPage(player, holder, slot)) {
            return;
        }
        if (slot == 53) {
            player.closeInventory();
        }
    }

    /** 45 上一页 / 50 下一页，返回 true 表示已经处理。 */
    private boolean bottomPage(Player player, MenuHolder holder, int slot) {
        if (slot == 45) {
            reopen(player, holder, holder.page() - 1);
            return true;
        }
        if (slot == 50) {
            reopen(player, holder, holder.page() + 1);
            return true;
        }
        return false;
    }

    private void reopen(Player player, MenuHolder holder, int page) {
        int target = Math.max(0, page);
        switch (View.valueOf(holder.view())) {
            case WARPS -> openWarps(player, target);
            case KITS -> openKits(player, target);
            case ACHIEVEMENTS -> openAchievements(player, target);
            case REPORTS -> openReports(player, target);
            case ECONLOG -> openEconLog(player, target, logSelf.getOrDefault(player.getUniqueId(), true));
            case BALTOP -> openBaltop(player, target);
            case LIMIT -> openLimit(player, target);
            case TREASURY -> openTreasury(player, target);
            case DAILY -> openDaily(player);
            case MUTES -> openMutes(player, target);
            case WARNINGS -> openWarnings(player, target, warnTarget.get(player.getUniqueId()));
            case JAILS -> openJails(player, target);
            case HUB -> openHub(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder
                && "menu".equals(holder.owner())) {
            event.setCancelled(true);
        }
    }

    private static List<String> wrap(String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null) {
            return lines;
        }
        String clean = Text.color(text).replace("\n", " ");
        int index = 0;
        while (index < clean.length() && lines.size() < maxLines) {
            int end = Math.min(clean.length(), index + width);
            lines.add(clean.substring(index, end));
            index = end;
        }
        if (index < clean.length() && !lines.isEmpty()) {
            lines.set(lines.size() - 1, lines.get(lines.size() - 1) + "…");
        }
        return lines;
    }
}