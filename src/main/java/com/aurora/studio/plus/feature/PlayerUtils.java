package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家实用工具（20 项）：分享坐标、距离、计时器、便签、待办、计算器、掷骰、
 * UUID、延迟、服务器信息、TPS/内存/运行时长、物品与配方查询、写书、改告示牌。
 */
public final class PlayerUtils implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<java.util.UUID, List<String>> notes = new ConcurrentHashMap<>();
    private final Map<java.util.UUID, List<String>> todos = new ConcurrentHashMap<>();
    private final Map<java.util.UUID, Long> timers = new ConcurrentHashMap<>();
    private final Map<java.util.UUID, Map<String, ItemStack[]>> hotbars = new ConcurrentHashMap<>();
    private final List<Double> tpsHistory = new ArrayList<>();
    private final long startTime = System.currentTimeMillis();

    public PlayerUtils(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            try {
                double tps = Bukkit.getTPS()[0];
                tpsHistory.add(tps);
                while (tpsHistory.size() > 60) {
                    tpsHistory.remove(0);
                }
            } catch (Throwable ignored) {
            }
            long now = System.currentTimeMillis();
            for (Map.Entry<java.util.UUID, Long> entry : new LinkedHashMap<>(timers).entrySet()) {
                Player player = Bukkit.getPlayer(entry.getKey());
                if (player == null) {
                    continue;
                }
                long left = entry.getValue() - now;
                if (left <= 0) {
                    timers.remove(entry.getKey());
                    player.sendTitle(Text.color("&c&l时间到"), Text.color("&7你的计时器结束了"), 5, 40, 10);
                    player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1F, 1.4F);
                } else if (left < 10000L) {
                    player.sendActionBar(Text.color("&e倒计时 &f" + (left / 1000) + "s"));
                }
            }
        }, 100L, 20L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!(sender instanceof Player player)) {
            switch (name) {
                case "serverinfo" -> serverInfo(sender);
                case "tpslog" -> tpsLog(sender);
                case "mem" -> mem(sender);
                case "uptime" -> uptime(sender);
                case "uuid" -> uuid(sender, args);
                default -> msg.send(sender, "&c这个命令只能玩家使用。");
            }
            return true;
        }
        switch (name) {
            case "sharecoords" -> shareCoords(player);
            case "distance" -> distance(player, args);
            case "timer" -> timer(player, args);
            case "note" -> note(player, args);
            case "todo" -> todo(player, args);
            case "calc" -> calc(player, args);
            case "roll" -> roll(player, args);
            case "choose" -> choose(player, args);
            case "uuid" -> uuid(player, args);
            case "latency" -> latency(player, args);
            case "serverinfo" -> serverInfo(player);
            case "tpslog" -> tpsLog(player);
            case "mem" -> mem(player);
            case "uptime" -> uptime(player);
            case "itemdb" -> itemDb(player, args);
            case "recipe" -> recipe(player, args);
            case "potioninfo" -> potionInfo(player, args);
            case "enchantinfo" -> enchantInfo(player);
            case "book" -> book(player);
            case "sign" -> sign(player, args);
            case "hotbar" -> hotbar(player, args);
            default -> { }
        }
        return true;
    }

    private void shareCoords(Player player) {
        var location = player.getLocation();
        String text = "&e" + player.getName() + " &7的位置：&f" + location.getWorld().getName() + " "
                + location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ();
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.sendMessage(Text.color(text));
        }
    }

    private void distance(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/distance <玩家>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        if (!target.getWorld().equals(player.getWorld())) {
            msg.send(player, "&7你和 &f" + target.getName() + " &7不在同一个世界。");
            return;
        }
        double distance = player.getLocation().distance(target.getLocation());
        msg.send(player, "&7你离 &f" + target.getName() + " &7有 &f" + String.format("%.1f", distance) + " &7格。");
    }

    private void timer(Player player, String[] args) {
        if (args.length == 0) {
            Long end = timers.get(player.getUniqueId());
            if (end == null) {
                msg.send(player, "&7没有正在运行的计时器。用法：&f/timer <秒数>");
            } else {
                msg.send(player, "&7剩余 &f" + ((end - System.currentTimeMillis()) / 1000) + " &7秒。");
            }
            return;
        }
        try {
            int seconds = Math.max(1, Math.min(3600, Integer.parseInt(args[0])));
            timers.put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
            msg.send(player, "&a计时器已启动：&f" + seconds + " &a秒。");
        } catch (NumberFormatException exception) {
            msg.send(player, "&c请输入秒数。");
        }
    }

    private void note(Player player, String[] args) {
        List<String> list = notes.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        if (args.length == 0) {
            msg.send(player, "&8&l▬▬▬ &b便签 &8&l(" + list.size() + ")");
            for (int index = 0; index < list.size(); index++) {
                msg.send(player, "  &f" + (index + 1) + ". &7" + list.get(index));
            }
            if (list.isEmpty()) {
                msg.send(player, "  &7空，用 &f/note <内容> &7记一条。");
            }
            return;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            list.clear();
            msg.send(player, "&a便签已清空。");
            return;
        }
        if (args[0].equalsIgnoreCase("del") && args.length > 1) {
            try {
                int index = Integer.parseInt(args[1]) - 1;
                if (index >= 0 && index < list.size()) {
                    list.remove(index);
                    msg.send(player, "&a已删除第 " + (index + 1) + " 条。");
                    return;
                }
            } catch (NumberFormatException ignored) {
            }
            msg.send(player, "&c编号不对。");
            return;
        }
        list.add(String.join(" ", args));
        msg.send(player, "&a已记下（第 " + list.size() + " 条）。");
    }

    private void todo(Player player, String[] args) {
        List<String> list = todos.computeIfAbsent(player.getUniqueId(), key -> new ArrayList<>());
        if (args.length == 0) {
            msg.send(player, "&8&l▬▬▬ &b待办清单 &8&l(" + list.size() + ")");
            for (int index = 0; index < list.size(); index++) {
                String item = list.get(index);
                msg.send(player, "  " + (item.startsWith("+") ? "&a✔" : "&7☐") + " &f"
                        + (index + 1) + ". " + item.replaceFirst("^\\+", ""));
            }
            if (list.isEmpty()) {
                msg.send(player, "  &7空，用 &f/todo <事情> &7加一条，&f/todo done <编号> &7勾掉。");
            }
            return;
        }
        if (args[0].equalsIgnoreCase("done") && args.length > 1) {
            try {
                int index = Integer.parseInt(args[1]) - 1;
                if (index >= 0 && index < list.size()) {
                    String item = list.get(index);
                    if (!item.startsWith("+")) {
                        list.set(index, "+" + item);
                    }
                    msg.send(player, "&a已完成：&7" + list.get(index).replaceFirst("^\\+", ""));
                    return;
                }
            } catch (NumberFormatException ignored) {
            }
            msg.send(player, "&c编号不对。");
            return;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            list.clear();
            msg.send(player, "&a待办已清空。");
            return;
        }
        list.add(String.join(" ", args));
        msg.send(player, "&a已加入待办（第 " + list.size() + " 条）。");
    }

    private void calc(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/calc 1+2*3");
            return;
        }
        String expression = String.join("", args);
        try {
            double value = new Parser(expression).parse();
            msg.send(player, "&f" + expression + " &7= &a" + (value == Math.floor(value) && !Double.isInfinite(value)
                    ? String.valueOf((long) value) : String.valueOf(value)));
        } catch (Throwable throwable) {
            msg.send(player, "&c算不出来，检查一下表达式。");
        }
    }

    /** 极简四则运算解析器。 */
    private static final class Parser {
        private final String text;
        private int index;

        Parser(String text) {
            this.text = text.replace(" ", "");
        }

        double parse() {
            double value = expression();
            if (index < text.length()) {
                throw new IllegalArgumentException("trailing");
            }
            return value;
        }

        private double expression() {
            double value = term();
            while (index < text.length()) {
                char c = text.charAt(index);
                if (c == '+') {
                    index++;
                    value += term();
                } else if (c == '-') {
                    index++;
                    value -= term();
                } else {
                    break;
                }
            }
            return value;
        }

        private double term() {
            double value = factor();
            while (index < text.length()) {
                char c = text.charAt(index);
                if (c == '*') {
                    index++;
                    value *= factor();
                } else if (c == '/') {
                    index++;
                    value /= factor();
                } else if (c == '%') {
                    index++;
                    value %= factor();
                } else {
                    break;
                }
            }
            return value;
        }

        private double factor() {
            char c = text.charAt(index);
            if (c == '(') {
                index++;
                double value = expression();
                index++;
                return value;
            }
            if (c == '-') {
                index++;
                return -factor();
            }
            int start = index;
            while (index < text.length() && (Character.isDigit(text.charAt(index)) || text.charAt(index) == '.')) {
                index++;
            }
            return Double.parseDouble(text.substring(start, index));
        }
    }

    private void roll(Player player, String[] args) {
        int max = 6;
        if (args.length > 0) {
            try {
                max = Math.max(1, Math.min(1000000, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        int value = 1 + (int) (Math.random() * max);
        msg.send(player, "&e🎲 " + player.getName() + " 掷出了 &f" + value + " &7(1-" + max + ")");
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.equals(player)) {
                online.sendMessage(Text.color("&e🎲 &7" + player.getName() + " 掷出了 &f" + value + " &7(1-" + max + ")"));
            }
        }
    }

    private void choose(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/choose 火锅 烧烤 拉面");
            return;
        }
        String chosen = args[(int) (Math.random() * args.length)];
        msg.send(player, "&e我帮你选了：&f" + chosen);
    }

    private void uuid(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player) {
                msg.send(player, "&7你的 UUID：&f" + player.getUniqueId());
            } else {
                msg.send(sender, "&7用法：&f/uuid <玩家名>");
            }
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target != null) {
            msg.send(sender, "&f" + target.getName() + " &7的 UUID：&f" + target.getUniqueId());
            return;
        }
        msg.send(sender, "&7离线 UUID：&f" + java.util.UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + args[0]).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    private void latency(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7你的延迟：&f" + player.getPing() + " ms");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        msg.send(player, "&f" + target.getName() + " &7的延迟：&f" + target.getPing() + " ms");
    }

    private void serverInfo(CommandSender sender) {
        msg.lines(sender,
                "&8&l▬▬▬ &b服务器信息 &8&l▬▬▬",
                "  &f&l▶ &6版本: &f" + Bukkit.getVersion(),
                "  &f&l▶ &6在线: &f" + Bukkit.getOnlinePlayers().size() + " &7/ " + Bukkit.getMaxPlayers(),
                "  &f&l▶ &6世界: &f" + Bukkit.getWorlds().size(),
                "  &f&l▶ &6TPS: &f" + String.format("%.2f", Bukkit.getTPS()[0]),
                "  &f&l▶ &6运行: &f" + formatDuration(System.currentTimeMillis() - startTime),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void tpsLog(CommandSender sender) {
        if (tpsHistory.isEmpty()) {
            msg.send(sender, "&7还在收集数据，过一会儿再看。");
            return;
        }
        double min = tpsHistory.stream().mapToDouble(Double::doubleValue).min().orElse(20);
        double avg = tpsHistory.stream().mapToDouble(Double::doubleValue).average().orElse(20);
        msg.lines(sender,
                "&8&l▬▬▬ &bTPS 记录 &8&l(" + tpsHistory.size() + " 秒)",
                "  &f&l▶ &6当前: &f" + String.format("%.2f", tpsHistory.get(tpsHistory.size() - 1)),
                "  &f&l▶ &6平均: &f" + String.format("%.2f", avg),
                "  &f&l▶ &6最低: &f" + String.format("%.2f", min),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void mem(CommandSender sender) {
        Runtime runtime = Runtime.getRuntime();
        long used = (runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024;
        long max = runtime.maxMemory() / 1024 / 1024;
        msg.send(sender, "&7内存：&f" + used + " MB &7/ " + max + " MB &8(" + (used * 100 / Math.max(1, max)) + "%)");
    }

    private void uptime(CommandSender sender) {
        msg.send(sender, "&7服务器已运行：&f" + formatDuration(System.currentTimeMillis() - startTime));
    }

    private String formatDuration(long millis) {
        long seconds = millis / 1000;
        long days = seconds / 86400;
        long hours = (seconds % 86400) / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        StringBuilder builder = new StringBuilder();
        if (days > 0) {
            builder.append(days).append("天");
        }
        if (hours > 0) {
            builder.append(hours).append("小时");
        }
        builder.append(minutes).append("分").append(rest).append("秒");
        return builder.toString();
    }

    private void itemDb(Player player, String[] args) {
        if (args.length == 0) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType() == Material.AIR) {
                msg.send(player, "&7手上没东西。用法：&f/itemdb <名字>");
                return;
            }
            msg.lines(player,
                    "&8&l▬▬▬ &b物品信息 &8&l▬▬▬",
                    "  &f&l▶ &6名称: &f" + hand.getType().name(),
                    "  &f&l▶ &6ID: &f" + hand.getType().getKey(),
                    "  &f&l▶ &6最大堆叠: &f" + hand.getType().getMaxStackSize(),
                    "  &f&l▶ &6耐久: &f" + hand.getType().getMaxDurability(),
                    "  &f&l▶ &6可食用: &f" + hand.getType().isEdible(),
                    "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
            return;
        }
        Material material = Material.matchMaterial(args[0]);
        if (material == null) {
            String keyword = args[0].toUpperCase(Locale.ROOT);
            List<String> found = new ArrayList<>();
            for (Material candidate : Material.values()) {
                if (candidate.name().contains(keyword) && !candidate.isLegacy()) {
                    found.add(candidate.name());
                }
                if (found.size() >= 12) {
                    break;
                }
            }
            msg.send(player, found.isEmpty() ? "&c没找到匹配物品。" : "&7匹配：&f" + String.join(", ", found));
            return;
        }
        msg.send(player, "&f" + material.name() + " &7| 堆叠 " + material.getMaxStackSize()
                + " | 耐久 " + material.getMaxDurability() + " | 硬度 " + material.getHardness());
    }

    private void recipe(Player player, String[] args) {
        ItemStack target = player.getInventory().getItemInMainHand();
        if (args.length > 0) {
            Material material = Material.matchMaterial(args[0]);
            if (material != null) {
                target = new ItemStack(material);
            }
        }
        if (target.getType() == Material.AIR) {
            msg.send(player, "&7手上拿个物品，或用 &f/recipe <物品>");
            return;
        }
        var recipes = Bukkit.getRecipesFor(target);
        if (recipes.isEmpty()) {
            msg.send(player, "&7没有找到 &f" + target.getType().name() + " &7的合成配方。");
            return;
        }
        msg.send(player, "&8&l▬▬▬ &b配方：&f" + target.getType().name() + " &8&l(" + recipes.size() + ")");
        int shown = 0;
        for (var recipe : recipes) {
            StringBuilder builder = new StringBuilder("  &7▶ ");
            if (recipe instanceof org.bukkit.inventory.ShapedRecipe shaped) {
                for (ItemStack ingredient : shaped.getIngredientMap().values()) {
                    if (ingredient != null) {
                        builder.append("&f").append(ingredient.getType().name().toLowerCase(Locale.ROOT)).append(" ");
                    }
                }
            } else if (recipe instanceof org.bukkit.inventory.ShapelessRecipe shapeless) {
                for (ItemStack ingredient : shapeless.getIngredientList()) {
                    if (ingredient != null) {
                        builder.append("&f").append(ingredient.getType().name().toLowerCase(Locale.ROOT)).append(" ");
                    }
                }
            } else {
                builder.append("&7（特殊配方）");
            }
            player.sendMessage(Text.color(builder.toString().trim()));
            if (++shown >= 5) {
                break;
            }
        }
    }

    private void potionInfo(Player player, String[] args) {
        if (args.length == 0) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            var meta = hand.getItemMeta();
            if (meta instanceof org.bukkit.inventory.meta.PotionMeta potion && !potion.getCustomEffects().isEmpty()) {
                msg.send(player, "&8&l▬▬▬ &b药水效果");
                potion.getCustomEffects().forEach(effect ->
                        msg.send(player, "  &f▶ &6" + effect.getType().getKey().getKey()
                                + " &7等级 " + (effect.getAmplifier() + 1) + " &7时长 " + effect.getDuration() / 20 + "s"));
                return;
            }
        }
        msg.send(player, "&8&l▬▬▬ &b可用药水效果");
        int count = 0;
        for (PotionEffectType type : PotionEffectType.values()) {
            if (type == null) {
                continue;
            }
            msg.send(player, "  &7▶ &f" + type.getKey().getKey());
            if (++count >= 15) {
                break;
            }
        }
        msg.send(player, "&7共 " + PotionEffectType.values().length + " 种（显示前 15 个），手上拿药水可看具体效果。");
    }

    private void enchantInfo(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            msg.send(player, "&7手上拿一件装备再看。");
            return;
        }
        if (hand.getEnchantments().isEmpty()) {
            msg.send(player, "&7这件物品没有附魔。");
            return;
        }
        msg.send(player, "&8&l▬▬▬ &b附魔：&f" + hand.getType().name());
        hand.getEnchantments().forEach((enchantment, level) ->
                msg.send(player, "  &7▶ &f" + enchantment.getKey().getKey() + " " + level
                        + " &8(" + (enchantment.isCursed() ? "诅咒" : "正常") + ")"));
    }

    private void book(Player player) {
        ItemStack book = new ItemStack(Material.WRITABLE_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        if (meta != null) {
            meta.setTitle("我的书");
            meta.setAuthor(player.getName());
            meta.addPage("第一页：在这里写内容。");
            book.setItemMeta(meta);
        }
        player.getInventory().addItem(book);
        msg.send(player, "&a给了你一本可写的书。");
    }

    private void hotbar(Player player, String[] args) {
        Map<String, ItemStack[]> saved = hotbars.computeIfAbsent(player.getUniqueId(), key -> new LinkedHashMap<>());
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            msg.send(player, saved.isEmpty() ? "&7还没有保存快捷栏。用 &f/hotbar save <名字>"
                    : "&7已保存：&f" + String.join(", ", saved.keySet()));
            return;
        }
        if (args[0].equalsIgnoreCase("save")) {
            String name = args.length > 1 ? args[1] : "default";
            ItemStack[] contents = new ItemStack[9];
            for (int index = 0; index < 9; index++) {
                ItemStack stack = player.getInventory().getItem(index);
                contents[index] = stack == null ? null : stack.clone();
            }
            saved.put(name, contents);
            msg.send(player, "&a快捷栏已保存为 &f" + name + "&a。");
            return;
        }
        if (args[0].equalsIgnoreCase("load")) {
            String name = args.length > 1 ? args[1] : "default";
            ItemStack[] contents = saved.get(name);
            if (contents == null) {
                msg.send(player, "&c没有叫 &f" + name + " &c的快捷栏。");
                return;
            }
            for (int index = 0; index < 9; index++) {
                player.getInventory().setItem(index, contents[index] == null ? null : contents[index].clone());
            }
            msg.send(player, "&a已载入快捷栏 &f" + name + "&a。");
            return;
        }
        if (args[0].equalsIgnoreCase("delete")) {
            String name = args.length > 1 ? args[1] : "default";
            saved.remove(name);
            msg.send(player, "&7已删除 &f" + name + "&7。");
            return;
        }
        msg.send(player, "&7用法：&f/hotbar save|load|list|delete [名字]");
    }

    private void sign(Player player, String[] args) {
        var block = player.getTargetBlockExact(6);
        if (block == null) {
            block = player.getLocation().add(0, -1, 0).getBlock();
        }
        if (!(block.getState() instanceof org.bukkit.block.Sign sign)) {
            msg.send(player, "&c对着告示牌用这个命令。");
            return;
        }
        if (args.length < 2 || !args[0].equalsIgnoreCase("set")) {
            msg.send(player, "&7用法：&f/sign set <1-4> <文字> &7（& 支持颜色码）");
            return;
        }
        int line;
        try {
            line = Integer.parseInt(args[1]) - 1;
        } catch (NumberFormatException exception) {
            msg.send(player, "&c行号要是 1-4。");
            return;
        }
        if (line < 0 || line > 3) {
            msg.send(player, "&c行号要是 1-4。");
            return;
        }
        String text = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        sign.setLine(line, Text.color(text));
        sign.update(true);
        msg.send(player, "&a第 " + (line + 1) + " 行已改成：&f" + text);
    }
}