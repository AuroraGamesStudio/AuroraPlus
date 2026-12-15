package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 趣味与展示（20 项）：坐骑、宠物、气泡、翅膀、粒子、表情、名字/聊天颜色、
 * 前后缀、全息文字、NPC、雕像、涂鸦、蓝图、建筑保存/复制、音乐、笑话、谜语。
 */
public final class FunPlus implements CommandExecutor, Listener {

    private final AuroraPlusPlugin plugin;
    private final Msg msg;
    private final Map<UUID, String> nameColor = new ConcurrentHashMap<>();
    private final Map<UUID, String> chatColor = new ConcurrentHashMap<>();
    private final Map<UUID, String> prefix = new ConcurrentHashMap<>();
    private final Map<UUID, String> suffix = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> wings = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> bubble = new ConcurrentHashMap<>();
    private final Map<UUID, String> petName = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> petEntity = new ConcurrentHashMap<>();
    private final List<String[]> jokes = new ArrayList<>();
    private final List<String[]> riddles = new ArrayList<>();

    public FunPlus(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
        jokes.add(new String[]{"为什么程序员分不清万圣节和圣诞节？", "因为 Oct 31 == Dec 25。"});
        jokes.add(new String[]{"一只苦力怕走进酒吧，酒保问：喝点什么？", "苦力怕：……（沉默三秒后炸了）"});
        jokes.add(new String[]{"钻石镐为什么总是很乐观？", "因为它相信「挖」到山前必有路。"});
        riddles.add(new String[]{"白天看不见，晚上到处跑，一碰就爆炸。是什么？", "苦力怕。"});
        riddles.add(new String[]{"越挖越少，越少越贵，越贵越挖。是什么？", "钻石。"});
        riddles.add(new String[]{"我有床但从不睡觉，我有门却从不进出。是什么？", "下界传送门旁边的房子（笑）。"});
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickEffects, 20L, 10L);
    }

    private void tickEffects() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (wings.getOrDefault(player.getUniqueId(), false)) {
                Location location = player.getLocation().add(0, 1.2, 0);
                player.getWorld().spawnParticle(Particle.CLOUD, location, 4, 0.5, 0.2, 0.5, 0.01);
            }
            if (bubble.getOrDefault(player.getUniqueId(), false)) {
                player.getWorld().spawnParticle(Particle.BUBBLE, player.getLocation().add(0, 2.2, 0),
                        2, 0.3, 0.1, 0.3, 0.01);
            }
            UUID pet = petEntity.get(player.getUniqueId());
            if (pet != null) {
                var entity = Bukkit.getEntity(pet);
                if (entity == null) {
                    petEntity.remove(player.getUniqueId());
                } else {
                    try {
                        if (entity.getWorld().equals(player.getWorld())
                                && entity.getLocation().distanceSquared(player.getLocation()) > 25) {
                            entity.teleport(player.getLocation().add(1, 0, 1));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (!(sender instanceof Player player)) {
            msg.send(sender, "&c这个命令只能玩家使用。");
            return true;
        }
        switch (name) {
            case "mount" -> mount(player, args);
            case "pet" -> pet(player, args);
            case "bubble" -> toggle(player, bubble, "气泡特效");
            case "wings" -> toggle(player, wings, "粒子翅膀");
            case "particle" -> particle(player, args);
            case "emoji" -> emoji(player, args);
            case "namecolor" -> nameColor(player, args);
            case "chatcolor" -> chatColor(player, args);
            case "prefix" -> tag(player, args, prefix, "前缀");
            case "suffix" -> tag(player, args, suffix, "后缀");
            case "hologram" -> hologram(player, args);
            case "npc" -> npc(player, args);
            case "statue" -> statue(player);
            case "paint" -> paint(player, args);
            case "blueprint" -> blueprint(player, args);
            case "schematic" -> schematic(player, args);
            case "buildcopy" -> buildCopy(player, args);
            case "music" -> music(player, args);
            case "joke" -> joke(player);
            case "riddle" -> riddle(player);
            default -> { }
        }
        return true;
    }

    private void toggle(Player player, Map<UUID, Boolean> map, String label) {
        boolean next = !map.getOrDefault(player.getUniqueId(), false);
        if (next) {
            map.put(player.getUniqueId(), true);
        } else {
            map.remove(player.getUniqueId());
        }
        msg.send(player, next ? "&a" + label + " 已开启。" : "&7" + label + " 已关闭。");
    }

    // ==================================================================
    //  聊天格式化
    // ==================================================================
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChatFormat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String pre = prefix.get(player.getUniqueId());
        String suf = suffix.get(player.getUniqueId());
        String nameCol = nameColor.get(player.getUniqueId());
        String chatCol = chatColor.get(player.getUniqueId());
        if (pre == null && suf == null && nameCol == null && chatCol == null) {
            return;
        }
        StringBuilder builder = new StringBuilder();
        if (pre != null) {
            builder.append(Text.color(pre)).append(' ');
        }
        builder.append(Text.color(nameCol == null ? "&f" : nameCol)).append("%1$s");
        if (suf != null) {
            builder.append(' ').append(Text.color(suf));
        }
        builder.append("&7: ").append(Text.color(chatCol == null ? "&f" : chatCol)).append("%2$s");
        event.setFormat(builder.toString());
    }

    private void nameColor(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/namecolor &c红 &7（支持 &0-&f 颜色码字母，如 red、gold）");
            return;
        }
        String code = colorCode(args[0]);
        if (code == null) {
            msg.send(player, "&c不认识的颜色，可用：&0black &1dark_blue &2dark_green &3dark_aqua &4dark_red "
                    + "&5dark_purple &6gold &7gray &8dark_gray &9blue &aaqua &c? 或直接写颜色码字母如 a、c、e。");
            return;
        }
        nameColor.put(player.getUniqueId(), code);
        msg.send(player, "&a名字颜色已设为 &f" + args[0] + "&a，说句话看看效果。");
    }

    private void chatColor(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/chatcolor &e 黄");
            return;
        }
        String code = colorCode(args[0]);
        if (code == null) {
            msg.send(player, "&c不认识的颜色。");
            return;
        }
        chatColor.put(player.getUniqueId(), code);
        msg.send(player, "&a聊天颜色已设为 &f" + args[0] + "&a。");
    }

    private String colorCode(String input) {
        String key = input.toLowerCase(Locale.ROOT).replace("&", "");
        Map<String, String> map = new LinkedHashMap<>();
        map.put("black", "&0");
        map.put("dark_blue", "&1");
        map.put("dark_green", "&2");
        map.put("dark_aqua", "&3");
        map.put("dark_red", "&4");
        map.put("dark_purple", "&5");
        map.put("gold", "&6");
        map.put("gray", "&7");
        map.put("dark_gray", "&8");
        map.put("blue", "&9");
        map.put("green", "&a");
        map.put("aqua", "&b");
        map.put("red", "&c");
        map.put("light_purple", "&d");
        map.put("yellow", "&e");
        map.put("white", "&f");
        if (map.containsKey(key)) {
            return map.get(key);
        }
        if (key.length() == 1 && "0123456789abcdef".contains(key)) {
            return "&" + key;
        }
        return null;
    }

    private void tag(Player player, String[] args, Map<UUID, String> map, String label) {
        if (args.length == 0) {
            String current = map.get(player.getUniqueId());
            msg.send(player, "&7当前" + label + "：" + (current == null ? "&7无" : Text.color(current))
                    + " &7| 用法 &f/" + (label.equals("前缀") ? "prefix" : "suffix") + " <文字> &7，写 &fclear &7清除");
            return;
        }
        if (args[0].equalsIgnoreCase("clear")) {
            map.remove(player.getUniqueId());
            msg.send(player, "&7" + label + "已清除。");
            return;
        }
        String value = String.join(" ", args);
        if (value.length() > 16) {
            msg.send(player, "&c太长了，最多 16 个字符。");
            return;
        }
        map.put(player.getUniqueId(), value);
        msg.send(player, "&a" + label + "已设为 " + Text.color(value));
    }

    // ==================================================================
    //  展示物
    // ==================================================================
    private void mount(Player player, String[] args) {
        String type = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "horse";
        EntityType entityType = switch (type) {
            case "horse", "马" -> EntityType.HORSE;
            case "pig", "猪" -> EntityType.PIG;
            case "camel", "骆驼" -> EntityType.CAMEL;
            case "boat", "船" -> null;
            default -> EntityType.HORSE;
        };
        if (entityType == null) {
            ItemStack boat = new ItemStack(Material.OAK_BOAT);
            player.getInventory().addItem(boat);
            msg.send(player, "&a给你一条船，放在水上就能坐。");
            return;
        }
        var entity = player.getWorld().spawnEntity(player.getLocation(), entityType);
        if (entity instanceof org.bukkit.entity.Ageable ageable) {
            ageable.setAdult();
        }
        try {
            entity.addPassenger(player);
        } catch (Throwable ignored) {
        }
        msg.send(player, "&a坐骑已召唤（&f" + entityType.name().toLowerCase(Locale.ROOT) + "&a）。");
    }

    private void pet(Player player, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("remove")) {
            UUID pet = petEntity.remove(player.getUniqueId());
            if (pet != null) {
                var entity = Bukkit.getEntity(pet);
                if (entity != null) {
                    entity.remove();
                }
            }
            petName.remove(player.getUniqueId());
            msg.send(player, "&7宠物已收回。");
            return;
        }
        if (petEntity.containsKey(player.getUniqueId()) && args.length == 0) {
            msg.send(player, "&7你已经有一只宠物了，用 &f/pet remove &7收回。");
            return;
        }
        String name = args.length > 0 ? String.join(" ", args) : (player.getName() + "的小宠物");
        var entity = player.getWorld().spawnEntity(player.getLocation(), EntityType.WOLF);
        if (entity instanceof org.bukkit.entity.Wolf wolf) {
            wolf.setTamed(true);
            wolf.setOwner(player);
            wolf.setCustomName(Text.color("&d" + name));
            wolf.setCustomNameVisible(true);
            wolf.setAdult();
        }
        petEntity.put(player.getUniqueId(), entity.getUniqueId());
        petName.put(player.getUniqueId(), name);
        msg.send(player, "&a宠物「&f" + name + "&a」已召唤，会跟着你。");
    }

    private void particle(Player player, String[] args) {
        String type = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "heart";
        Particle particle = switch (type) {
            case "flame", "火" -> Particle.FLAME;
            case "heart", "心" -> Particle.HEART;
            case "note", "音符" -> Particle.NOTE;
            case "snow", "雪" -> Particle.SNOWFLAKE;
            case "crit", "暴击" -> Particle.CRIT;
            default -> Particle.HEART;
        };
        player.getWorld().spawnParticle(particle, player.getLocation().add(0, 1, 0), 30, 1, 1, 1, 0.05);
        msg.send(player, "&a已播放粒子：&f" + particle.name().toLowerCase(Locale.ROOT));
    }

    private void emoji(Player player, String[] args) {
        if (args.length == 0) {
            msg.send(player, "&7可用表情：&fhappy sad angry love laugh cry cool shrug gg wp");
            return;
        }
        String emoji = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "happy" -> "ヾ(≧▽≦*)o";
            case "sad" -> "(´;ω;｀)";
            case "angry" -> "(╯°□°）╯︵ ┻━┻";
            case "love" -> "(♡˙︶˙♡)";
            case "laugh" -> "(*/ω＼*)";
            case "cry" -> "(╥﹏╥)";
            case "cool" -> "(⌐■_■)";
            case "shrug" -> "¯\\_(ツ)_/¯";
            case "gg" -> "( •̀ ω •́ )✧ gg";
            case "wp" -> "wp! (๑•̀ㅂ•́)و✧";
            default -> "(・∀・)";
        };
        player.chat(emoji);
    }

    private void hologram(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/hologram <文字> &7（生成漂浮文字），&f/hologram remove &7清除最近的");
            return;
        }
        if (args[0].equalsIgnoreCase("remove")) {
            int removed = 0;
            for (var entity : player.getWorld().getNearbyEntities(player.getLocation(), 10, 10, 10)) {
                if (entity instanceof ArmorStand stand && stand.isMarker()) {
                    entity.remove();
                    removed++;
                }
            }
            msg.send(player, "&a已清除附近 &f" + removed + " &a个全息文字。");
            return;
        }
        String text = String.join(" ", args);
        ArmorStand stand = player.getWorld().spawn(player.getLocation(), ArmorStand.class);
        stand.setInvisible(true);
        stand.setMarker(true);
        stand.setGravity(false);
        stand.setCustomName(Text.color(text));
        stand.setCustomNameVisible(true);
        msg.send(player, "&a全息文字已生成：&f" + text);
    }

    private void npc(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        if (args.length == 0) {
            msg.send(player, "&7用法：&f/npc <名字> &7（生成一个带名字的村民）");
            return;
        }
        String name = String.join(" ", args);
        var entity = player.getWorld().spawnEntity(player.getLocation(), EntityType.VILLAGER);
        entity.setCustomName(Text.color("&e" + name));
        entity.setCustomNameVisible(true);
        entity.setInvulnerable(true);
        entity.setPersistent(true);
        msg.send(player, "&aNPC「&f" + name + "&a」已生成。");
    }

    private void statue(Player player) {
        ArmorStand stand = player.getWorld().spawn(player.getLocation(), ArmorStand.class);
        stand.setArms(true);
        stand.setBasePlate(false);
        var inventory = stand.getEquipment();
        if (inventory != null) {
            inventory.setHelmet(player.getInventory().getHelmet());
            inventory.setChestplate(player.getInventory().getChestplate());
            inventory.setLeggings(player.getInventory().getLeggings());
            inventory.setBoots(player.getInventory().getBoots());
            inventory.setItemInMainHand(player.getInventory().getItemInMainHand());
        }
        stand.setCustomName(Text.color("&7" + player.getName() + " 的雕像"));
        stand.setCustomNameVisible(true);
        msg.send(player, "&a雕像已生成，穿的是你现在的装备。");
    }

    private void paint(Player player, String[] args) {
        if (!player.hasPermission("auroraplus.admin") && !player.isOp()) {
            msg.send(player, "&c没有权限。");
            return;
        }
        Material material = Material.matchMaterial(args.length > 0 ? args[0] : "white_wool");
        if (material == null || !material.isBlock()) {
            material = Material.WHITE_WOOL;
        }
        Location center = player.getLocation();
        int changed = 0;
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                var block = center.clone().add(x, -1, z).getBlock();
                if (block.getType() != Material.BEDROCK) {
                    block.setType(material);
                    changed++;
                }
            }
        }
        msg.send(player, "&a已给脚下 &f" + changed + " &a个方块上色。");
    }

    // ==================================================================
    //  蓝图 / 建筑
    // ==================================================================
    private File blueprintFile(Player player, String name) {
        File folder = new File(plugin.getDataFolder(), "blueprints");
        if (!folder.exists()) {
            folder.mkdirs();
        }
        return new File(folder, player.getUniqueId().toString().substring(0, 8) + "-" + name + ".txt");
    }

    private void blueprint(Player player, String[] args) {
        if (args.length == 0) {
            File folder = new File(plugin.getDataFolder(), "blueprints");
            String[] files = folder.list();
            msg.send(player, "&7已有蓝图：&f" + (files == null || files.length == 0 ? "无" : String.join(", ", files)));
            msg.send(player, "&7用法：&f/blueprint save <名字> &7| &f/blueprint load <名字>");
            return;
        }
        if (args[0].equalsIgnoreCase("save")) {
            if (args.length < 2) {
                msg.send(player, "&7用法：&f/blueprint save <名字>");
                return;
            }
            int radius = 6;
            Location center = player.getLocation();
            List<String> lines = new ArrayList<>();
            for (int x = -radius; x <= radius; x++) {
                for (int y = 0; y <= 6; y++) {
                    for (int z = -radius; z <= radius; z++) {
                        var block = center.clone().add(x, y, z).getBlock();
                        if (block.getType() == Material.AIR) {
                            continue;
                        }
                        lines.add(x + "," + y + "," + z + "=" + block.getType().name());
                    }
                }
            }
            try {
                Files.write(blueprintFile(player, args[1]).toPath(), lines, StandardCharsets.UTF_8);
                msg.send(player, "&a蓝图已保存（&f" + lines.size() + " &a个方块）。");
            } catch (IOException exception) {
                msg.send(player, "&c保存失败：" + exception.getMessage());
            }
            return;
        }
        if (args[0].equalsIgnoreCase("load") && args.length > 1) {
            File file = blueprintFile(player, args[1]);
            if (!file.exists()) {
                msg.send(player, "&c找不到这个蓝图。");
                return;
            }
            try {
                List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
                Location center = player.getLocation().add(0, 1, 0);
                int placed = 0;
                for (String line : lines) {
                    String[] split = line.split("=");
                    if (split.length != 2) {
                        continue;
                    }
                    String[] coords = split[0].split(",");
                    Material material = Material.matchMaterial(split[1]);
                    if (material == null || coords.length != 3) {
                        continue;
                    }
                    var block = center.clone().add(Integer.parseInt(coords[0]), Integer.parseInt(coords[1]),
                            Integer.parseInt(coords[2])).getBlock();
                    block.setType(material);
                    placed++;
                }
                msg.send(player, "&a蓝图已还原（&f" + placed + " &a个方块）。");
            } catch (IOException | NumberFormatException exception) {
                msg.send(player, "&c还原失败：" + exception.getMessage());
            }
            return;
        }
        msg.send(player, "&7用法：&f/blueprint save|load <名字>");
    }

    private void schematic(Player player, String[] args) {
        blueprint(player, args.length == 0 ? new String[]{"save", "default"} : args);
    }

    private void buildCopy(Player player, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("paste")) {
            blueprint(player, new String[]{"load", "default"});
            return;
        }
        blueprint(player, new String[]{"save", "default"});
    }

    // ==================================================================
    //  音乐 / 笑话
    // ==================================================================
    private void music(Player player, String[] args) {
        String track = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "scale";
        Location location = player.getLocation();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            float[] notes = switch (track) {
                case "levelup" -> new float[]{0.7F, 0.9F, 1.1F, 1.4F};
                case "sad" -> new float[]{1.4F, 1.1F, 0.9F, 0.7F};
                case "alert" -> new float[]{1.6F, 1.6F, 0.5F};
                default -> new float[]{0.5F, 0.7F, 0.9F, 1.1F, 1.3F};
            };
            for (float note : notes) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    player.getWorld().playSound(location, Sound.BLOCK_NOTE_BLOCK_PLING, 1F, note);
                    player.getWorld().spawnParticle(Particle.NOTE, location.clone().add(0, 1, 0), 3, 0.5, 0.5, 0.5, 1);
                });
                try {
                    Thread.sleep(260L);
                } catch (InterruptedException ignored) {
                }
            }
        });
        msg.send(player, "&a正在演奏：&f" + track);
    }

    private void joke(Player player) {
        String[] joke = jokes.get(ThreadLocalRandom.current().nextInt(jokes.size()));
        player.sendMessage(Text.color("&8&l▬▬▬ &b笑话 &8&l▬▬▬"));
        player.sendMessage(Text.color("  &7问：" + joke[0]));
        player.sendMessage(Text.color("  &f答：" + joke[1]));
    }

    private void riddle(Player player) {
        String[] riddle = riddles.get(ThreadLocalRandom.current().nextInt(riddles.size()));
        player.sendMessage(Text.color("&8&l▬▬▬ &b谜语 &8&l▬▬▬"));
        player.sendMessage(Text.color("  &7" + riddle[0]));
        player.sendMessage(Text.color("  &8答案：" + riddle[1]));
    }
}