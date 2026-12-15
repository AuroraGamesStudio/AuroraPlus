package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 第二批 CMI 风格工具：信息面板、排行榜、称号、便携界面、表情动作、世界维护。
 * 一共 30+ 个命令，全部带中文回显，界面用箱子实现。
 */
public final class QolCommands implements CommandExecutor, Listener {

    private static final String[][] TAGS = {
            {"&7[萌新]", "萌新"},
            {"&a[村民]", "村民"},
            {"&b[冒险家]", "冒险家"},
            {"&e[建筑师]", "建筑师"},
            {"&6[富商]", "富商"},
            {"&d[红石党]", "红石党"},
            {"&c[战斗狂]", "战斗狂"},
            {"&5[传说]", "传说"}
    };

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Set<UUID> trails = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> tagCache = new ConcurrentHashMap<>();
    private int trailTask = -1;

    public QolCommands(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    // ==================================================================
    //  命令分发
    // ==================================================================
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "info" -> { info(sender); return true; }
            case "status" -> { status(sender); return true; }
            case "ptop" -> { ptop(sender); return true; }
            case "entitycount" -> { entityCount(sender); return true; }
            case "chunks" -> { chunks(sender); return true; }
            case "snapshot" -> { snapshot(sender); return true; }
            case "pregen" -> { pregen(sender, args); return true; }
            case "pbackup" -> { pbackup(sender, args); return true; }
            default -> { }
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用这个命令。");
            return true;
        }
        switch (name) {
            case "elevator" -> elevator(player);
            case "top10" -> openTop10(player);
            case "tags" -> openTags(player);
            case "mytag" -> setTag(player, args);
            case "profile" -> openProfile(player, args);
            case "whois" -> whois(player, args);
            case "fixlight" -> fixLight(player, args);
            case "dance" -> emote(player, "&d&l♪ 跳舞 ♪", Sound.ENTITY_PARROT_IMITATE_ENDER_DRAGON, 60);
            case "wave" -> emote(player, "&b&l(＾▽＾)ノ 挥手", Sound.ENTITY_PLAYER_LEVELUP, 20);
            case "clap" -> emote(player, "&e&l👏 鼓掌", Sound.BLOCK_NOTE_BLOCK_CHIME, 20);
            case "bow" -> emote(player, "&6&l(＿ ＿) 鞠躬", Sound.BLOCK_WOODEN_DOOR_OPEN, 20);
            case "firework" -> firework(player);
            case "collide" -> collide(player);
            case "trail" -> trail(player);
            case "backpack" -> backpack(player);
            case "grindstone" -> portable(player, InventoryType.GRINDSTONE, "&8砂轮");
            case "stonecutter" -> portable(player, InventoryType.STONECUTTER, "&8切石机");
            case "loom" -> portable(player, InventoryType.LOOM, "&8织布机");
            case "smithing" -> portable(player, InventoryType.SMITHING, "&8锻造台");
            case "cartography" -> portable(player, InventoryType.CARTOGRAPHY, "&8制图台");
            case "enchanttable" -> portable(player, InventoryType.ENCHANTING, "&8附魔台");
            case "beacon" -> portable(player, InventoryType.BEACON, "&8信标");
            case "milk" -> milk(player);
            case "walkspeed" -> walkSpeed(player, args);
            case "sort" -> sortInventory(player);
            case "nearby" -> nearby(player);
            default -> { }
        }
        return true;
    }

    // ==================================================================
    //  信息类
    // ==================================================================
    private void elevator(Player player) {
        msg.lines(player,
                "&8&l▬▬▬ &b铁块电梯 &8&l▬▬▬",
                "  &f&l▶ &7站在 &f铁块/金块/钻石块/绿宝石块 &7上",
                "  &f&l▶ &7往前挪一下就会 &a上升 &7到上一层",
                "  &f&l▶ &7按住 &fShift &7挪动则会 &c下降",
                "  &f&l▶ &7每一层都要是同样的方块",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void info(CommandSender sender) {
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / 1024L / 1024L;
        msg.lines(sender,
                "&8&l▬▬▬ &b服务器信息 &8&l▬▬▬",
                "  &f&l▶ &6版本: &f" + Bukkit.getVersion(),
                "  &f&l▶ &6在线: &f" + Bukkit.getOnlinePlayers().size() + "&7/&f" + Bukkit.getMaxPlayers(),
                "  &f&l▶ &6世界: &f" + Bukkit.getWorlds().size() + " 个",
                "  &f&l▶ &6内存: &f" + used + " MB &7/ &f" + (runtime.maxMemory() / 1024L / 1024L) + " MB",
                "  &f&l▶ &6插件: &fAuroraPlus &7· &f极光万游",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void status(CommandSender sender) {
        double[] tps = Bukkit.getServer().getTPS();
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / 1024L / 1024L;
        int entities = 0;
        int loaded = 0;
        for (World world : Bukkit.getWorlds()) {
            entities += world.getEntities().size();
            loaded += world.getLoadedChunks().length;
        }
        msg.lines(sender,
                "&8&l▬▬▬ &b运行状态 &8&l▬▬▬",
                "  &f&l▶ &6TPS: &a" + round(tps[0]) + " &7/ &e" + round(tps[1]) + " &7/ &c" + round(tps[2]),
                "  &f&l▶ &6内存: &f" + used + " MB &7(" + (used * 100L / (runtime.maxMemory() / 1024L / 1024L)) + "%)",
                "  &f&l▶ &6实体: &f" + entities + " &6已加载区块: &f" + loaded,
                "  &f&l▶ &6在线: &f" + Bukkit.getOnlinePlayers().size(),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private String round(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private void ptop(CommandSender sender) {
        List<OfflinePlayer> players = new ArrayList<>();
        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (players.size() >= 800) {
                break;
            }
            players.add(offline);
        }
        players.sort(Comparator.comparingLong(p -> -p.getStatistic(Statistic.PLAY_ONE_MINUTE)));
        msg.send(sender, "&8&l▬▬▬ &b在线时长排行 &8&l▬▬▬");
        for (int i = 0; i < Math.min(10, players.size()); i++) {
            OfflinePlayer offline = players.get(i);
            long minutes = offline.getStatistic(Statistic.PLAY_ONE_MINUTE);
            msg.send(sender, "  &f" + (i + 1) + ". &e" + offline.getName()
                    + " &7- &f" + (minutes / 60) + " 小时 " + (minutes % 60) + " 分");
        }
        if (players.isEmpty()) {
            msg.send(sender, "&7还没有玩家数据。");
        }
    }

    private void entityCount(CommandSender sender) {
        msg.send(sender, "&8&l▬▬▬ &b实体统计 &8&l▬▬▬");
        for (World world : Bukkit.getWorlds()) {
            Map<String, Integer> counts = new HashMap<>();
            for (org.bukkit.entity.Entity entity : world.getEntities()) {
                counts.merge(entity.getType().name().toLowerCase(Locale.ROOT), 1, Integer::sum);
            }
            List<Map.Entry<String, Integer>> list = new ArrayList<>(counts.entrySet());
            list.sort((a, b) -> b.getValue() - a.getValue());
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < Math.min(6, list.size()); i++) {
                builder.append(" &7").append(list.get(i).getKey()).append("&f×").append(list.get(i).getValue());
            }
            msg.send(sender, "  &e" + world.getName() + "&7: &f共 " + world.getEntities().size() + " &8|" + builder);
        }
    }

    private void chunks(CommandSender sender) {
        msg.send(sender, "&8&l▬▬▬ &b区块统计 &8&l▬▬▬");
        for (World world : Bukkit.getWorlds()) {
            msg.send(sender, "  &e" + world.getName()
                    + " &7已加载 &f" + world.getLoadedChunks().length
                    + " &7种子 &f" + world.getSeed()
                    + " &7边界 &f" + Math.round(world.getWorldBorder().getSize()));
        }
    }

    // ==================================================================
    //  排行榜 GUI
    // ==================================================================
    private void openTop10(Player player) {
        MenuHolder holder = new MenuHolder("top10", "MAIN");
        Inventory inventory = Ui.chest(holder, 27, "&8排行榜总览");
        Ui.frame(inventory);
        inventory.setItem(10, Ui.button(Material.GOLD_INGOT, "&6&l财富排行", "&7点开看前 9 名"));
        inventory.setItem(12, Ui.button(Material.CLOCK, "&b&l在线时长排行", "&7点开看前 9 名"));
        inventory.setItem(14, Ui.button(Material.DIAMOND_SWORD, "&c&l击杀排行", "&7点开看前 9 名"));
        inventory.setItem(16, Ui.button(Material.SKELETON_SKULL, "&7&l死亡排行", "&7点开看前 9 名"));
        inventory.setItem(22, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void openTopList(Player player, String mode) {
        MenuHolder holder = new MenuHolder("top10", mode);
        Inventory inventory = Ui.chest(holder, 27, "&8排行榜 &7- " + modeName(mode));
        Ui.frame(inventory);
        List<OfflinePlayer> pool = new ArrayList<>();
        for (OfflinePlayer offline : Bukkit.getOfflinePlayers()) {
            if (pool.size() >= 800) {
                break;
            }
            pool.add(offline);
        }
        final double[] balances = new double[pool.size()];
        for (int i = 0; i < pool.size(); i++) {
            balances[i] = plugin.economy().balance(pool.get(i).getUniqueId());
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            order.add(i);
        }
        order.sort((a, b) -> {
            OfflinePlayer pa = pool.get(a);
            OfflinePlayer pb = pool.get(b);
            return switch (mode) {
                case "wealth" -> Double.compare(balances[b], balances[a]);
                case "playtime" -> Long.compare(pb.getStatistic(Statistic.PLAY_ONE_MINUTE), pa.getStatistic(Statistic.PLAY_ONE_MINUTE));
                case "kills" -> Integer.compare(pb.getStatistic(Statistic.PLAYER_KILLS), pa.getStatistic(Statistic.PLAYER_KILLS));
                default -> Integer.compare(pb.getStatistic(Statistic.DEATHS), pa.getStatistic(Statistic.DEATHS));
            };
        });
        int slot = 10;
        for (int i = 0; i < Math.min(9, order.size()) && slot < 17; i++) {
            OfflinePlayer offline = pool.get(order.get(i));
            String detail = switch (mode) {
                case "wealth" -> "&6" + plugin.economy().format(balances[order.get(i)]);
                case "playtime" -> "&b" + (offline.getStatistic(Statistic.PLAY_ONE_MINUTE) / 60) + " 小时";
                case "kills" -> "&c" + offline.getStatistic(Statistic.PLAYER_KILLS) + " 杀";
                default -> "&7" + offline.getStatistic(Statistic.DEATHS) + " 次";
            };
            ItemStack head = Ui.head(offline, "&e&l#" + (i + 1) + " &f" + offline.getName(), List.of("", detail, ""));
            inventory.setItem(slot++, head);
        }
        inventory.setItem(22, Ui.button(Material.ARROW, "&7&l返回", "回到排行榜总览"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private String modeName(String mode) {
        return switch (mode) {
            case "wealth" -> "&6财富";
            case "playtime" -> "&b在线时长";
            case "kills" -> "&c击杀";
            default -> "&7死亡";
        };
    }

    // ==================================================================
    //  称号
    // ==================================================================
    private void openTags(Player player) {
        MenuHolder holder = new MenuHolder("tags", "MAIN");
        Inventory inventory = Ui.chest(holder, 27, "&8称号选择");
        Ui.frame(inventory);
        int slot = 10;
        for (int i = 0; i < TAGS.length; i++) {
            Material material = switch (i) {
                case 0 -> Material.LEATHER_BOOTS;
                case 1 -> Material.WHEAT;
                case 2 -> Material.COMPASS;
                case 3 -> Material.BRICKS;
                case 4 -> Material.GOLD_INGOT;
                case 5 -> Material.REDSTONE;
                case 6 -> Material.IRON_SWORD;
                default -> Material.NETHER_STAR;
            };
            inventory.setItem(slot++, Ui.button(material, Text.color(TAGS[i][0] + " " + TAGS[i][1]),
                    "&7点击装备这个称号", "&8当前: " + currentTag(player)));
        }
        inventory.setItem(22, Ui.button(Material.BARRIER, "&c&l清除称号", "卸下当前称号"));
        inventory.setItem(23, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private String currentTag(Player player) {
        return tagCache.computeIfAbsent(player.getUniqueId(),
                id -> plugin.getConfig().getString("tags." + id, "&7无"));
    }

    private void setTag(Player player, String[] args) {
        if (args.length == 0) {
            msg.lines(player,
                    "&8&l▬▬▬ &b称号 &8&l▬▬▬",
                    "  &f&l▶ &7输入 &f/mytag <名字> &7设置称号",
                    "  &f&l▶ &7输入 &f/tags &7打开称号列表",
                    "  &f&l▶ &7当前称号: " + currentTag(player),
                    "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
            return;
        }
        String input = args[0];
        String found = null;
        for (String[] tag : TAGS) {
            if (tag[1].equals(input)) {
                found = tag[0];
                break;
            }
        }
        if (found == null) {
            msg.send(player, "&c没有这个称号，用 &f/tags &c看看有哪些。");
            return;
        }
        plugin.getConfig().set("tags." + player.getUniqueId(), found);
        plugin.saveConfig();
        tagCache.put(player.getUniqueId(), found);
        msg.send(player, "&a称号已设置为 " + Text.color(found + " " + player.getName()));
    }

    // ==================================================================
    //  个人主页
    // ==================================================================
    private void openProfile(Player player, String[] args) {
        Player target = player;
        if (args.length > 0) {
            Player other = Bukkit.getPlayerExact(args[0]);
            if (other == null) {
                msg.send(player, "&c玩家不在线。");
                return;
            }
            target = other;
        }
        MenuHolder holder = new MenuHolder("profile", target.getName());
        Inventory inventory = Ui.chest(holder, 27, "&8档案 &7- " + target.getName());
        Ui.frame(inventory);
        ItemStack head = Ui.head(target, "&b&l" + target.getName(), List.of(
                "",
                "&7称号: " + currentTag(target),
                "&7生命: &f" + Math.round(target.getHealth()) + "/" + Math.round(target.getMaxHealth()),
                "&7等级: &f" + target.getLevel(),
                "&7击杀: &c" + target.getStatistic(Statistic.PLAYER_KILLS),
                "&7死亡: &7" + target.getStatistic(Statistic.DEATHS),
                "&7余额: &6" + plugin.economy().format(plugin.economy().balance(target.getUniqueId())),
                ""));
        inventory.setItem(13, head);
        inventory.setItem(22, Ui.button(Material.ARROW, "&7&l返回主菜单", "回到功能总览"));
        Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private void whois(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.tools.admin")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/whois <玩家>");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        String ip = target.isOnline() && target.getPlayer() != null && target.getPlayer().getAddress() != null
                ? target.getPlayer().getAddress().getAddress().getHostAddress() : "&7离线不可查";
        msg.lines(player,
                "&8&l▬▬▬ &b玩家查询 &8&l▬▬▬",
                "  &f&l▶ &6名字: &f" + target.getName(),
                "  &f&l▶ &6UUID: &f" + target.getUniqueId(),
                "  &f&l▶ &6IP: &f" + ip,
                "  &f&l▶ &6首次登录: &f" + (target.getFirstPlayed() == 0 ? "未知"
                        : new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(target.getFirstPlayed()))),
                "  &f&l▶ &6最后在线: &f" + (target.getLastPlayed() == 0 ? "未知"
                        : new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(target.getLastPlayed()))),
                "  &f&l▶ &6白名单: &f" + (target.isWhitelisted() ? "是" : "否")
                        + " &6封禁: &f" + (target.isBanned() ? "是" : "否"),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    // ==================================================================
    //  世界维护
    // ==================================================================
    private void pregen(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.tools.admin")) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        World world = sender instanceof Player player ? player.getWorld() : Bukkit.getWorlds().get(0);
        int radius = 4;
        if (args.length > 0) {
            try {
                radius = Math.max(1, Math.min(20, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        int centerX = sender instanceof Player player ? player.getChunk().getX() : 0;
        int centerZ = sender instanceof Player player ? player.getChunk().getZ() : 0;
        int total = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                world.getChunkAtAsync(centerX + x, centerZ + z, true);
                total++;
            }
        }
        msg.send(sender, "&a已开始预生成 &f" + total + " &a个区块（半径 " + radius + "），完成后会自动保存。");
    }

    private void snapshot(CommandSender sender) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.tools.admin")) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        File root = Bukkit.getWorldContainer();
        msg.send(sender, "&8&l▬▬▬ &b世界体积 &8&l▬▬▬");
        long totalSize = 0L;
        for (World world : Bukkit.getWorlds()) {
            File folder = new File(root, world.getName());
            long size = folderSize(folder);
            totalSize += size;
            msg.send(sender, "  &e" + world.getName() + " &7: &f" + (size / 1024L / 1024L) + " MB");
        }
        msg.send(sender, "  &f&l合计 &7: &6" + (totalSize / 1024L / 1024L) + " MB");
    }

    private long folderSize(File folder) {
        if (folder == null || !folder.exists()) {
            return 0L;
        }
        long size = 0L;
        File[] files = folder.listFiles();
        if (files == null) {
            return 0L;
        }
        for (File file : files) {
            size += file.isDirectory() ? folderSize(file) : file.length();
        }
        return size;
    }

    private void pbackup(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("auroraplus.tools.admin")) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(sender, "&7用法：&f/pbackup <玩家>");
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
        File source = new File(Bukkit.getWorldContainer(), "world/playerdata/" + target.getUniqueId() + ".dat");
        if (!source.exists()) {
            msg.send(sender, "&c找不到这个玩家的存档文件。");
            return;
        }
        File folder = new File(plugin.getDataFolder(), "playerbackup");
        if (!folder.exists() && !folder.mkdirs()) {
            msg.send(sender, "&c备份目录创建失败。");
            return;
        }
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss").format(new java.util.Date());
        File target2 = new File(folder, target.getName() + "-" + stamp + ".dat");
        try {
            java.nio.file.Files.copy(source.toPath(), target2.toPath());
            msg.send(sender, "&a已备份 &f" + target.getName() + " &a的数据：&f" + target2.getName());
        } catch (Exception exception) {
            msg.send(sender, "&c备份失败：" + exception.getMessage());
        }
    }

    private void fixLight(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.tools.admin")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        int radius = 8;
        if (args.length > 0) {
            try {
                radius = Math.max(1, Math.min(16, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        Location base = player.getLocation();
        int fixed = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    org.bukkit.block.Block block = base.clone().add(x, y, z).getBlock();
                    block.getState().update(true, true);
                    fixed++;
                }
            }
        }
        player.getWorld().refreshChunk(player.getLocation().getChunk().getX(), player.getLocation().getChunk().getZ());
        msg.send(player, "&a已刷新 &f" + fixed + " &a个方块的光照。");
    }

    // ==================================================================
    //  表情 / 烟花
    // ==================================================================
    private void emote(Player player, String title, Sound sound, int ticks) {
        player.getWorld().spawnParticle(Particle.HEART, player.getLocation().add(0, 2.2, 0), 8, 0.4, 0.2, 0.4, 0.01);
        player.playSound(player.getLocation(), sound, 0.9F, 1.6F);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getWorld().equals(player.getWorld())
                    && online.getLocation().distanceSquared(player.getLocation()) < 32 * 32) {
                online.sendActionBar(Text.color("&f" + player.getName() + " " + title));
            }
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.getWorld().spawnParticle(Particle.NOTE, player.getLocation().add(0, 2, 0), 6, 0.5, 0.3, 0.5, 1.0);
            }
        }, Math.max(1L, ticks / 2L));
    }

    private void firework(Player player) {
        Firework firework = player.getWorld().spawn(player.getLocation(), Firework.class);
        FireworkMeta meta = firework.getFireworkMeta();
        meta.addEffect(FireworkEffect.builder()
                .with(FireworkEffect.Type.BALL_LARGE)
                .withColor(Color.AQUA, Color.FUCHSIA)
                .withFade(Color.WHITE)
                .withFlicker()
                .withTrail()
                .build());
        meta.setPower(1);
        firework.setFireworkMeta(meta);
        msg.send(player, "&a给你放了一发烟花。");
    }

    // ==================================================================
    //  开关类
    // ==================================================================
    private void collide(Player player) {
        boolean next = !player.isCollidable();
        player.setCollidable(next);
        msg.send(player, next ? "&a已开启玩家碰撞（会被别人挡住）。" : "&7已关闭玩家碰撞（可以穿过别人）。");
    }

    private void trail(Player player) {
        UUID id = player.getUniqueId();
        if (trails.contains(id)) {
            trails.remove(id);
            msg.send(player, "&7粒子轨迹已关闭。");
        } else {
            trails.add(id);
            msg.send(player, "&a粒子轨迹已开启，走路会留下彩色粒子。");
            startTrailTask();
        }
    }

    private void startTrailTask() {
        if (trailTask != -1) {
            return;
        }
        trailTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (trails.isEmpty()) {
                return;
            }
            for (UUID id : new ArrayList<>(trails)) {
                Player player = Bukkit.getPlayer(id);
                if (player == null) {
                    trails.remove(id);
                    continue;
                }
                player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.1, 0),
                        2, 0.15, 0.05, 0.15, 0.01);
            }
        }, 10L, 6L).getTaskId();
    }

    private void milk(Player player) {
        int count = player.getActivePotionEffects().size();
        for (PotionEffect effect : new ArrayList<>(player.getActivePotionEffects())) {
            player.removePotionEffect(effect.getType());
        }
        msg.send(player, "&a已清除 &f" + count + " &a个药水效果。");
    }

    private void walkSpeed(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7当前移速：&f" + player.getWalkSpeed() + "&7，用法 &f/walkspeed <0.1~1.0>");
            return;
        }
        float value;
        try {
            value = Float.parseFloat(args[0]);
        } catch (NumberFormatException exception) {
            msg.send(player, "&c请输入数字，比如 /walkspeed 0.3");
            return;
        }
        value = Math.max(0.05F, Math.min(1.0F, value));
        player.setWalkSpeed(value);
        msg.send(player, "&a移速已设为 &f" + value + "&a（默认 0.2）。");
    }

    private void sortInventory(Player player) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : contents) {
            if (item != null && item.getType() != Material.AIR) {
                items.add(item.clone());
            }
        }
        items.sort(Comparator.comparing((ItemStack item) -> item.getType().name()));
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack item : items) {
            boolean added = false;
            for (ItemStack exist : merged) {
                if (exist.isSimilar(item) && exist.getAmount() + item.getAmount() <= exist.getMaxStackSize()) {
                    exist.setAmount(exist.getAmount() + item.getAmount());
                    added = true;
                    break;
                }
            }
            if (!added) {
                merged.add(item);
            }
        }
        player.getInventory().setStorageContents(new ItemStack[contents.length]);
        for (ItemStack item : merged) {
            player.getInventory().addItem(item);
        }
        msg.send(player, "&a背包已整理，合并后 &f" + merged.size() + " &a组物品。");
    }

    private void nearby(Player player) {
        msg.send(player, "&8&l▬▬▬ &b附近玩家 &8&l▬▬▬");
        int count = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.equals(player) || !online.getWorld().equals(player.getWorld())) {
                continue;
            }
            double distance = online.getLocation().distance(player.getLocation());
            if (distance > 64) {
                continue;
            }
            msg.send(player, "  &f▶ &e" + online.getName() + " &7距离 &f" + Math.round(distance) + " 格");
            count++;
        }
        if (count == 0) {
            msg.send(player, "&7附近 64 格内没有其他玩家。");
        }
    }

    // ==================================================================
    //  便携界面
    // ==================================================================
    private void portable(Player player, InventoryType type, String title) {
        MenuHolder holder = new MenuHolder("portable", type.name());
        Inventory inventory = Bukkit.createInventory(holder, type, Text.color(title));
        holder.inventory(inventory);
        player.openInventory(inventory);
        msg.send(player, "&7已打开 &f" + ChatColor.stripColor(Text.color(title)) + "&7，关闭时里面的东西都会还给你。");
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!holder.owner().equals("portable")) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory inventory = event.getInventory();
        for (ItemStack item : new ArrayList<>(java.util.Arrays.asList(inventory.getContents()))) {
            if (item == null || item.getType() == Material.AIR) {
                continue;
            }
            Map<Integer, ItemStack> left = player.getInventory().addItem(item);
            for (ItemStack overflow : left.values()) {
                player.getWorld().dropItem(player.getLocation(), overflow);
            }
        }
        inventory.clear();
    }

    // ==================================================================
    //  背包（持久化）
    // ==================================================================
    private void backpack(Player player) {
        MenuHolder holder = new MenuHolder("backpack", player.getUniqueId().toString());
        Inventory inventory = Ui.chest(holder, 27, "&8我的背包 &7(27 格)");
        File file = new File(plugin.getDataFolder(), "backpacks/" + player.getUniqueId() + ".yml");
        if (file.exists()) {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
            for (int i = 0; i < 27; i++) {
                ItemStack item = config.getItemStack("items." + i);
                if (item != null) {
                    inventory.setItem(i, item);
                }
            }
        }
        player.openInventory(inventory);
        msg.send(player, "&7背包里的东西下线也不会丢。");
    }

    @EventHandler
    public void onBackpackClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        if (!holder.owner().equals("backpack")) {
            return;
        }
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        File folder = new File(plugin.getDataFolder(), "backpacks");
        if (!folder.exists() && !folder.mkdirs()) {
            return;
        }
        File file = new File(folder, player.getUniqueId() + ".yml");
        YamlConfiguration config = new YamlConfiguration();
        for (int i = 0; i < 27; i++) {
            ItemStack item = event.getInventory().getItem(i);
            if (item != null && item.getType() != Material.AIR) {
                config.set("items." + i, item);
            }
        }
        try {
            config.save(file);
        } catch (Exception ignored) {
        }
    }

    // ==================================================================
    //  界面点击
    // ==================================================================
    @EventHandler
    public void onClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)) {
            return;
        }
        String owner = holder.owner();
        if (!owner.equals("top10") && !owner.equals("tags") && !owner.equals("profile")) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 22 && owner.equals("tags")) {
            plugin.getConfig().set("tags." + player.getUniqueId(), null);
            plugin.saveConfig();
            tagCache.put(player.getUniqueId(), "&7无");
            player.closeInventory();
            msg.send(player, "&7称号已清除。");
            return;
        }
        if (slot == 22 || slot == 23) {
            player.closeInventory();
            if (slot == 22 && owner.equals("top10")) {
                openTop10(player);
            } else {
                plugin.menuGui().openHub(player);
            }
            return;
        }
        if (owner.equals("top10")) {
            String mode = switch (slot) {
                case 10 -> "wealth";
                case 12 -> "playtime";
                case 14 -> "kills";
                case 16 -> "deaths";
                default -> null;
            };
            if (mode != null) {
                openTopList(player, mode);
            }
            return;
        }
        if (owner.equals("tags")) {
            int index = slot - 10;
            if (index >= 0 && index < TAGS.length) {
                plugin.getConfig().set("tags." + player.getUniqueId(), TAGS[index][0]);
                plugin.saveConfig();
                tagCache.put(player.getUniqueId(), TAGS[index][0]);
                player.closeInventory();
                msg.send(player, "&a称号已设置为 " + Text.color(TAGS[index][0] + " " + TAGS[index][1]));
            }
        }
    }

    /** 供其他模块读取称号前缀。 */
    public String tagOf(Player player) {
        String tag = currentTag(player);
        return tag == null ? "" : Text.color(tag) + " ";
    }
}