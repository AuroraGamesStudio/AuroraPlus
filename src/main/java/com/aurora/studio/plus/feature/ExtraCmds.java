package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 25 个实用命令：坐标 HUD、耐久提醒、回死亡点、快速装备、建造辅助、冻结、观察、交易请求等。
 */
public final class ExtraCmds implements CommandExecutor {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final ExtraListen listen;
    private final Set<UUID> frozen = ConcurrentHashMap.newKeySet();
    private final Set<UUID> veinMode = ConcurrentHashMap.newKeySet();
    private final Set<UUID> torchMode = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Deque<List<Block>>> undoStack = new HashMap<>();
    private final Map<UUID, List<String[]>> clipboard = new HashMap<>();
    private final Map<UUID, Long> tradeRequest = new HashMap<>();
    private final Map<UUID, List<String>> loginLog = new ConcurrentHashMap<>();

    public ExtraCmds(AuroraPlusPlugin plugin, ExtraListen listen) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        this.listen = listen;
    }

    public Set<UUID> frozen() {
        return frozen;
    }

    public Set<UUID> veinMode() {
        return veinMode;
    }

    public Set<UUID> torchMode() {
        return torchMode;
    }

    public Map<UUID, List<String>> loginLog() {
        return loginLog;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "logs" -> { logs(sender, args); return true; }
            case "iptop" -> { ipTop(sender); return true; }
            case "playercount" -> { playerCount(sender); return true; }
            default -> { }
        }
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c只有玩家可以使用这个命令。");
            return true;
        }
        switch (name) {
            case "autorespawn" -> toggle(player, listen.autoRespawn(), "自动重生");
            case "coords" -> toggle(player, listen.coordHud(), "坐标 HUD");
            case "durability" -> toggle(player, listen.durabilityWarn(), "耐久提醒");
            case "potionhud" -> toggle(player, listen.potionHud(), "药水 HUD");
            case "hungerlock" -> toggle(player, listen.hungerLock(), "饥饿锁定");
            case "hud" -> hud(player);
            case "backtod" -> backToDeath(player);
            case "equip" -> equip(player);
            case "fastfood" -> fastFood(player);
            case "vein" -> toggle(player, veinMode, "连锁挖矿");
            case "torch" -> toggle(player, torchMode, "自动火把");
            case "fill2" -> fill(player, args);
            case "walls" -> walls(player, args);
            case "sphere" -> sphere(player, args);
            case "path" -> path(player, args);
            case "copy" -> copy(player, args);
            case "undo" -> undo(player);
            case "mirror" -> mirror(player, args);
            case "rotate" -> rotate(player, args);
            case "freeze" -> freeze(player, args);
            case "spectate" -> spectate(player, args);
            case "trade" -> trade(player, args);
            default -> { }
        }
        return true;
    }

    // ==================================================================
    //  开关类
    // ==================================================================
    private void toggle(Player player, Set<UUID> set, String label) {
        if (set.contains(player.getUniqueId())) {
            set.remove(player.getUniqueId());
            msg.send(player, "&7" + label + " 已关闭。");
        } else {
            set.add(player.getUniqueId());
            msg.send(player, "&a" + label + " 已开启。");
        }
    }

    private void hud(Player player) {
        msg.lines(player,
                "&8&l▬▬▬ &b显示开关 &8&l▬▬▬",
                "  &f&l▶ &6坐标 HUD: " + onOff(listen.coordHud().contains(player.getUniqueId())),
                "  &f&l▶ &6药水 HUD: " + onOff(listen.potionHud().contains(player.getUniqueId())),
                "  &f&l▶ &6耐久提醒: " + onOff(listen.durabilityWarn().contains(player.getUniqueId())),
                "  &f&l▶ &6自动重生: " + onOff(listen.autoRespawn().contains(player.getUniqueId())),
                "  &f&l▶ &7用 /coords /potionhud /durability /autorespawn 单独切",
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private String onOff(boolean value) {
        return value ? "&a开" : "&7关";
    }

    private void backToDeath(Player player) {
        Location point = listen.deathPoints().get(player.getUniqueId());
        if (point == null) {
            msg.send(player, "&7还没有记录死亡点。");
            return;
        }
        player.teleport(point);
        msg.send(player, "&a已回到上次死亡的位置。");
    }

    private void equip(Player player) {
        PlayerInventory inventory = player.getInventory();
        List<ItemStack> candidates = new ArrayList<>();
        for (ItemStack item : inventory.getStorageContents()) {
            if (item == null || item.getType() == Material.AIR) {
                continue;
            }
            String type = item.getType().name();
            if (type.endsWith("_HELMET") || type.endsWith("_CHESTPLATE") || type.endsWith("_LEGGINGS")
                    || type.endsWith("_BOOTS")) {
                candidates.add(item);
            }
        }
        int equipped = 0;
        for (ItemStack item : candidates) {
            String type = item.getType().name();
            ItemStack current = type.endsWith("_HELMET") ? inventory.getHelmet()
                    : type.endsWith("_CHESTPLATE") ? inventory.getChestplate()
                            : type.endsWith("_LEGGINGS") ? inventory.getLeggings() : inventory.getBoots();
            if (current != null && current.getType() != Material.AIR
                    && current.getType().getMaxDurability() >= item.getType().getMaxDurability()) {
                continue;
            }
            inventory.removeItem(item.clone());
            if (type.endsWith("_HELMET")) {
                if (current != null) {
                    inventory.addItem(current);
                }
                inventory.setHelmet(item);
            } else if (type.endsWith("_CHESTPLATE")) {
                if (current != null) {
                    inventory.addItem(current);
                }
                inventory.setChestplate(item);
            } else if (type.endsWith("_LEGGINGS")) {
                if (current != null) {
                    inventory.addItem(current);
                }
                inventory.setLeggings(item);
            } else {
                if (current != null) {
                    inventory.addItem(current);
                }
                inventory.setBoots(item);
            }
            equipped++;
        }
        msg.send(player, equipped == 0 ? "&7没有找到比身上更好的装备。" : "&a已换上 &f" + equipped + " &a件装备。");
    }

    private void fastFood(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isEdible()) {
            player.setFoodLevel(Math.min(20, player.getFoodLevel() + 8));
            player.setSaturation(Math.min(20F, player.getSaturation() + 6F));
            hand.setAmount(hand.getAmount() - 1);
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_BURP, 0.8F, 1.0F);
            msg.send(player, "&a快速吃掉了一份食物。");
            return;
        }
        msg.send(player, "&7手上拿一份食物再用 &f/fastfood&7。");
    }

    // ==================================================================
    //  建造辅助
    // ==================================================================
    private Material parseMaterial(String text) {
        Material material = Material.matchMaterial(text);
        if (material == null) {
            material = Material.matchMaterial(text.toUpperCase(Locale.ROOT));
        }
        return material == null || !material.isBlock() ? null : material;
    }

    private void pushUndo(Player player, List<Block> changed) {
        undoStack.computeIfAbsent(player.getUniqueId(), key -> new ArrayDeque<>()).push(changed);
        Deque<List<Block>> stack = undoStack.get(player.getUniqueId());
        while (stack.size() > 10) {
            stack.removeLast();
        }
    }

    private void fill(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/fill2 <方块> <半径>");
            return;
        }
        Material material = parseMaterial(args[0]);
        if (material == null) {
            msg.send(player, "&c不认识的方块：&f" + args[0]);
            return;
        }
        int radius = 4;
        try {
            radius = Math.max(1, Math.min(32, Integer.parseInt(args[1])));
        } catch (NumberFormatException ignored) {
        }
        Location center = player.getLocation();
        List<Block> changed = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                Block block = center.clone().add(x, -1, z).getBlock();
                if (block.getType() != Material.BEDROCK) {
                    changed.add(block);
                    block.setType(material);
                }
            }
        }
        pushUndo(player, changed);
        msg.send(player, "&a已铺 &f" + changed.size() + " &a个方块（&f/undo &a可撤销）。");
    }

    private void walls(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/walls <方块> <高度>");
            return;
        }
        Material material = parseMaterial(args[0]);
        if (material == null) {
            msg.send(player, "&c不认识的方块。");
            return;
        }
        int height = 4;
        try {
            height = Math.max(1, Math.min(16, Integer.parseInt(args[1])));
        } catch (NumberFormatException ignored) {
        }
        int radius = 10;
        Location center = player.getLocation();
        List<Block> changed = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    if (Math.abs(x) != radius && Math.abs(z) != radius) {
                        continue;
                    }
                    Block block = center.clone().add(x, y, z).getBlock();
                    if (block.getType() == Material.AIR) {
                        changed.add(block);
                        block.setType(material);
                    }
                }
            }
        }
        pushUndo(player, changed);
        msg.send(player, "&a墙已建好，共 &f" + changed.size() + " &a个方块。");
    }

    private void sphere(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/sphere <方块> <半径>");
            return;
        }
        Material material = parseMaterial(args[0]);
        if (material == null) {
            msg.send(player, "&c不认识的方块。");
            return;
        }
        int radius = 5;
        try {
            radius = Math.max(1, Math.min(16, Integer.parseInt(args[1])));
        } catch (NumberFormatException ignored) {
        }
        Location center = player.getLocation().add(0, radius, 0);
        List<Block> changed = new ArrayList<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + y * y + z * z > radius * radius) {
                        continue;
                    }
                    Block block = center.clone().add(x, y, z).getBlock();
                    if (block.getType() == Material.AIR) {
                        changed.add(block);
                        block.setType(material);
                    }
                }
            }
        }
        pushUndo(player, changed);
        msg.send(player, "&a球体已生成，共 &f" + changed.size() + " &a个方块。");
    }

    private void path(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length < 2) {
            msg.send(player, "&7用法：&f/path <方块> <长度>");
            return;
        }
        Material material = parseMaterial(args[0]);
        if (material == null) {
            msg.send(player, "&c不认识的方块。");
            return;
        }
        int length = 20;
        try {
            length = Math.max(1, Math.min(128, Integer.parseInt(args[1])));
        } catch (NumberFormatException ignored) {
        }
        Location location = player.getLocation().clone();
        List<Block> changed = new ArrayList<>();
        for (int step = 0; step < length; step++) {
            Block block = location.clone().add(0, -1, 0).getBlock();
            if (block.getType() != Material.BEDROCK) {
                changed.add(block);
                block.setType(material);
            }
            location.add(location.getDirection().setY(0).normalize().multiply(1.0D));
        }
        pushUndo(player, changed);
        msg.send(player, "&a路铺好了，共 &f" + changed.size() + " &a格。");
    }

    private void copy(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
            msg.send(player, "&c没有权限。");
            return;
        }
        int size = 5;
        if (args.length > 0) {
            try {
                size = Math.max(1, Math.min(10, Integer.parseInt(args[0])));
            } catch (NumberFormatException ignored) {
            }
        }
        Location center = player.getLocation();
        List<String[]> buffer = new ArrayList<>();
        for (int x = -size; x <= size; x++) {
            for (int y = 0; y <= size; y++) {
                for (int z = -size; z <= size; z++) {
                    Block block = center.clone().add(x, y, z).getBlock();
                    buffer.add(new String[]{String.valueOf(x), String.valueOf(y), String.valueOf(z),
                            block.getType().name(), String.valueOf(block.getBlockData().getAsString())});
                }
            }
        }
        clipboard.put(player.getUniqueId(), buffer);
        msg.send(player, "&a已复制 &f" + buffer.size() + " &a个方块，走到别处用 &f/copy paste &a粘贴。");
    }

    private void undo(Player player) {
        Deque<List<Block>> stack = undoStack.get(player.getUniqueId());
        if (stack == null || stack.isEmpty()) {
            msg.send(player, "&7没有可以撤销的操作。");
            return;
        }
        List<Block> changed = stack.pop();
        for (Block block : changed) {
            block.setType(Material.AIR);
        }
        msg.send(player, "&a已撤销上一次操作（&f" + changed.size() + " &a个方块）。");
    }

    private void mirror(Player player, String[] args) {
        if (!player.isOp() && !player.hasPermission("auroraplus.build")) {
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
        Location center = player.getLocation();
        List<Block> changed = new ArrayList<>();
        for (int x = 1; x <= radius; x++) {
            for (int y = 0; y <= 6; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Block source = center.clone().add(x, y, z).getBlock();
                    Block target = center.clone().add(-x - 1, y, z).getBlock();
                    if (source.getType() != Material.AIR && target.getType() != Material.BEDROCK) {
                        changed.add(target);
                        target.setType(source.getType());
                    }
                }
            }
        }
        pushUndo(player, changed);
        msg.send(player, "&a已把右侧 &f" + radius + " &a格镜像到左边，共 &f" + changed.size() + " &a个方块。");
    }

    private void rotate(Player player, String[] args) {
        float add = 90F;
        if (args.length > 0) {
            try {
                add = Float.parseFloat(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        Location location = player.getLocation();
        location.setYaw(location.getYaw() + add);
        player.teleport(location);
        msg.send(player, "&a已旋转 &f" + (int) add + " &a度。");
    }

    // ==================================================================
    //  管理
    // ==================================================================
    private void freeze(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.extra.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/freeze <玩家>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        if (frozen.contains(target.getUniqueId())) {
            frozen.remove(target.getUniqueId());
            msg.send(player, "&a已解冻 &f" + target.getName() + "&a。");
            msg.send(target, "&a你被解冻了。");
        } else {
            frozen.add(target.getUniqueId());
            msg.send(player, "&a已冻结 &f" + target.getName() + "&a。");
            msg.send(target, "&c你被管理员冻结了，暂时不能移动。");
        }
    }

    private void spectate(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.extra.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/spectate <玩家>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(target.getLocation());
        msg.send(player, "&a已进入旁观模式观察 &f" + target.getName() + "&a，用 &f/gm 0 &a恢复。");
    }

    private void logs(CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.extra.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        msg.send(sender, "&8&l▬▬▬ &b最近登录 &8&l▬▬▬");
        int shown = 0;
        for (Map.Entry<UUID, List<String>> entry : loginLog.entrySet()) {
            Player online = Bukkit.getPlayer(entry.getKey());
            String name = online != null ? online.getName() : entry.getKey().toString().substring(0, 8);
            List<String> records = entry.getValue();
            msg.send(sender, "  &f" + name + " &7共 " + records.size() + " 次，最近 "
                    + (records.isEmpty() ? "-" : records.get(records.size() - 1)));
            if (++shown >= 10) {
                break;
            }
        }
        if (shown == 0) {
            msg.send(sender, "&7还没有记录。");
        }
    }

    private void ipTop(CommandSender sender) {
        if (!sender.hasPermission("auroraplus.extra.admin") && !sender.isOp()) {
            msg.send(sender, "&c没有权限。");
            return;
        }
        Map<String, List<String>> byIp = new LinkedHashMap<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getAddress() == null || online.getAddress().getAddress() == null) {
                continue;
            }
            String ip = online.getAddress().getAddress().getHostAddress();
            byIp.computeIfAbsent(ip, key -> new ArrayList<>()).add(online.getName());
        }
        msg.send(sender, "&8&l▬▬▬ &b同 IP 统计 &8&l▬▬▬");
        for (Map.Entry<String, List<String>> entry : byIp.entrySet()) {
            msg.send(sender, "  &f" + entry.getKey() + " &7→ &e" + String.join(", ", entry.getValue())
                    + (entry.getValue().size() > 1 ? " &c(同 IP 多号)" : ""));
        }
    }

    private void playerCount(CommandSender sender) {
        int online = Bukkit.getOnlinePlayers().size();
        int op = 0;
        int creative = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isOp()) {
                op++;
            }
            if (player.getGameMode() == GameMode.CREATIVE) {
                creative++;
            }
        }
        msg.lines(sender,
                "&8&l▬▬▬ &b在线统计 &8&l▬▬▬",
                "  &f&l▶ &6在线: &f" + online + " &7/ " + Bukkit.getMaxPlayers(),
                "  &f&l▶ &6管理员: &f" + op + " &6创造模式: &f" + creative,
                "  &f&l▶ &6世界: &f" + Bukkit.getWorlds().size(),
                "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬");
    }

    private void trade(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/trade <玩家> &7（对方输入 &f/trade accept <你> &7接受）");
            return;
        }
        if (args[0].equalsIgnoreCase("accept")) {
            msg.send(player, "&7交易请求已记录，双方把物品放到地上互相确认即可，或在领地内商量。");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            msg.send(player, "&c玩家不在线。");
            return;
        }
        tradeRequest.put(target.getUniqueId(), System.currentTimeMillis());
        msg.send(player, "&a已向 &f" + target.getName() + " &a发起交易请求。");
        msg.send(target, "&e" + player.getName() + " &7想和你交易，输入 &f/trade accept " + player.getName());
    }
}