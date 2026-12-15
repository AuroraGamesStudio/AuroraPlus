package com.aurora.studio.plus.minigame;

import com.aurora.studio.plus.AuroraPlusPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 小游戏引擎：排队、倒计时、世界加载、16 种玩法规则、结算奖励。 */
public final class MinigameManager implements Listener {

    public enum Phase { WAITING, COUNTDOWN, RUNNING, ENDING }

    private final AuroraPlusPlugin plugin;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();
    private final Map<String, Session> sessions = new HashMap<>();
    private final Map<UUID, Snapshot> snapshots = new HashMap<>();
    private final Map<UUID, String> playing = new HashMap<>();
    private BukkitTask ticker;
    private BukkitTask fast;

    public MinigameManager(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        loadArenas();
    }

    // ------------------------------------------------------------------
    //  地图
    // ------------------------------------------------------------------
    public void loadArenas() {
        arenas.clear();
        File dir = new MapPack(plugin).worldsDir();
        File[] folders = dir.listFiles();
        if (folders != null) {
            for (File folder : folders) {
                if (!folder.isDirectory()) {
                    continue;
                }
                Arena arena = Arena.load(folder);
                if (arena != null) {
                    arenas.put(arena.id(), arena);
                }
            }
        }
        plugin.getLogger().info("小游戏地图载入 " + arenas.size() + " 张。");
    }

    public Map<String, Arena> arenas() {
        return arenas;
    }

    public Arena arena(String id) {
        return arenas.get(id);
    }

    public void start() {
        stop();
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        fast = Bukkit.getScheduler().runTaskTimer(plugin, this::fastTick, 5L, 5L);
        if (plugin.getConfig().getBoolean("minigames.auto-download", true)) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                MapPack pack = new MapPack(plugin);
                int remote = pack.manifestVersion();
                java.io.File stamp = new java.io.File(pack.root(), "pack-version.txt");
                int local = 0;
                if (stamp.isFile()) {
                    try {
                        local = Integer.parseInt(java.nio.file.Files.readString(stamp.toPath()).trim());
                    } catch (Throwable ignored) {
                    }
                }
                if (arenas.isEmpty() || (remote > 0 && remote != local)) {
                    plugin.getLogger().info("地图库版本 " + local + " → " + remote + "，开始同步地图");
                    int count = pack.downloadAll(message -> plugin.getLogger().info("[地图库] " + message));
                    if (count > 0) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            loadArenas();
                            settle();
                        });
                    }
                }
            });
        }
    }

    /** 地图更新后把已加载的旧世界全卸掉，保证下次开局用新地图。 */
    private void settle() {
        for (String name : new ArrayList<>(new java.util.HashSet<>(worldNames()))) {
            org.bukkit.World world = Bukkit.getWorld(name);
            if (world != null) {
                for (Player player : new ArrayList<>(world.getPlayers())) {
                    player.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
                }
                Bukkit.unloadWorld(world, false);
            }
        }
    }

    private java.util.List<String> worldNames() {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (Arena arena : arenas.values()) {
            list.add(arena.worldName());
        }
        return list;
    }

    public void stop() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        if (fast != null) {
            fast.cancel();
            fast = null;
        }
        for (Session session : new ArrayList<>(sessions.values())) {
            end(session, null, "服务器关闭");
        }
        sessions.clear();
        playing.clear();
    }

    // ------------------------------------------------------------------
    //  会话
    // ------------------------------------------------------------------
    public static final class Session {
        final Arena arena;
        final Set<UUID> players = new LinkedHashSet<>();
        final Set<UUID> alive = new HashSet<>();
        final Set<UUID> spectators = new HashSet<>();
        final java.util.Map<String, Material> changes = new java.util.concurrent.ConcurrentHashMap<>();
        final Map<UUID, Integer> score = new HashMap<>();
        final Map<UUID, Integer> koth = new HashMap<>();
        final Set<UUID> fallen = new HashSet<>();
        final Map<UUID, Integer> teams = new HashMap<>();
        final Set<Integer> bedsAlive = new HashSet<>();
        final Map<UUID, Integer> respawn = new HashMap<>();
        int waterX;
        int waterY;
        int waterZ;
        boolean waterSet;
        Phase phase = Phase.WAITING;
        int countdown = 15;
        int timer;
        int lavaY;
        int phaseTimer;
        int fastCounter;
        boolean green;
        UUID holder;
        UUID seeker;
        World world;
        String winner;
        int round;

        Session(Arena arena) {
            this.arena = arena;
        }

        public Arena arena() {
            return arena;
        }

        public Phase phase() {
            return phase;
        }

        public int countdown() {
            return countdown;
        }

        public int aliveCount() {
            return alive.size();
        }

        public int playerCount() {
            return players.size();
        }

        public String winner() {
            return winner;
        }
    }

    public Session session(String arenaId) {
        return sessions.get(arenaId);
    }

    public Session sessionOf(Player player) {
        String arenaId = playing.get(player.getUniqueId());
        return arenaId == null ? null : sessions.get(arenaId);
    }

    private Session ensure(Arena arena) {
        return sessions.computeIfAbsent(arena.id(), id -> new Session(arena));
    }

    public boolean join(Player player, String arenaId) {
        Arena arena = arenas.get(arenaId);
        if (arena == null) {
            plugin.msg().send(player, "&c没有这张地图。");
            return false;
        }
        if (playing.containsKey(player.getUniqueId())) {
            plugin.msg().send(player, "&c你已经在游戏里了，先 &e/mg leave");
            return false;
        }
        Session session = ensure(arena);
        if (session.phase == Phase.RUNNING || session.phase == Phase.ENDING) {
            plugin.msg().send(player, "&c这局已经开始了，等下一局。");
            return false;
        }
        if (session.players.size() >= arena.maxPlayers()) {
            plugin.msg().send(player, "&c满了。");
            return false;
        }
        snapshots.put(player.getUniqueId(), Snapshot.of(player));
        session.players.add(player.getUniqueId());
        session.alive.add(player.getUniqueId());
        playing.put(player.getUniqueId(), arenaId);
        player.setGameMode(GameMode.ADVENTURE);
        player.getInventory().clear();
        player.setHealth(20.0);
        player.setFoodLevel(20);
        broadcast(session, "&e" + player.getName() + " &7加入了游戏 &7(" + session.players.size() + "/"
                + arena.maxPlayers() + ")");
        plugin.msg().send(player, "&a已加入 &f" + arena.name() + "&a，等待其它玩家……");
        if (session.phase == Phase.WAITING) {
            session.phase = Phase.COUNTDOWN;
            session.countdown = plugin.getConfig().getInt("minigames.countdown-seconds", 15);
        }
        return true;
    }

    public boolean leave(Player player) {
        Session session = sessionOf(player);
        if (session == null) {
            return false;
        }
        session.players.remove(player.getUniqueId());
        session.alive.remove(player.getUniqueId());
        session.spectators.remove(player.getUniqueId());
        playing.remove(player.getUniqueId());
        restore(player);
        broadcast(session, "&7" + player.getName() + " &7离开了游戏。");
        if (session.phase == Phase.RUNNING) {
            checkEnd(session);
        }
        return true;
    }

    public boolean forceStart(Player admin, String arenaId) {
        Arena arena = arenas.get(arenaId);
        if (arena == null) {
            plugin.msg().send(admin, "&c没有这张地图。");
            return false;
        }
        Session session = ensure(arena);
        if (session.phase == Phase.RUNNING) {
            plugin.msg().send(admin, "&c已经在运行了。");
            return false;
        }
        if (session.players.isEmpty()) {
            plugin.msg().send(admin, "&c先 /mg join " + arenaId);
            return false;
        }
        session.countdown = 3;
        session.phase = Phase.COUNTDOWN;
        broadcast(session, "&e管理员强制开始，3 秒后进入游戏！");
        return true;
    }

    public boolean stopSession(Player admin, String arenaId) {
        Session session = sessions.get(arenaId);
        if (session == null) {
            plugin.msg().send(admin, "&c这张地图没有正在进行的对局。");
            return false;
        }
        end(session, null, "管理员终止");
        plugin.msg().send(admin, "&7已结束 &f" + arenaId);
        return true;
    }

    private void begin(Session session) {
        session.world = loadWorld(session.arena);
        session.changes.clear();
        clearArena(session.world);
        if (session.world == null) {
            broadcast(session, "&c地图加载失败，看控制台。");
            session.phase = Phase.WAITING;
            return;
        }
        rebuildPlatform(session);
        session.phase = Phase.RUNNING;
        session.round++;
        session.alive.clear();
        session.alive.addAll(session.players);
        session.fallen.clear();
        session.timer = plugin.getConfig().getInt("minigames.round-seconds", 300);
        session.lavaY = session.arena.floorY() + 2;
        session.green = true;
        session.phaseTimer = 0;
        session.koth.clear();
        session.score.clear();
        session.teams.clear();
        session.bedsAlive.clear();
        session.respawn.clear();
        session.waterSet = false;
        if (session.arena.type() == GameType.BEDWARS) {
            int teamCount = Math.max(1, session.arena.teams());
            int index = 0;
            for (UUID uuid : session.players) {
                session.teams.put(uuid, index++ % teamCount);
            }
            for (String bed : session.arena.beds()) {
                String[] parts = bed.split(",");
                if (parts.length >= 4) {
                    try {
                        session.bedsAlive.add(Integer.parseInt(parts[3]));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        if (session.arena.type() == GameType.WATER_CUBE) {
            String[] parts = session.arena.water().split(",");
            if (parts.length >= 3) {
                try {
                    session.waterX = Integer.parseInt(parts[0]);
                    session.waterY = Integer.parseInt(parts[1]);
                    session.waterZ = Integer.parseInt(parts[2]);
                    session.waterSet = true;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        for (UUID uuid : session.players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            player.setGameMode(GameMode.SURVIVAL);
            player.getInventory().clear();
            player.setHealth(20.0);
            player.setFoodLevel(20);
            player.setFireTicks(0);
            for (PotionEffect effect : player.getActivePotionEffects()) {
                player.removePotionEffect(effect.getType());
            }
            player.teleport(spawnAt(session, new ArrayList<>(session.players).indexOf(uuid)));
        }
        if (session.arena.type() == GameType.BEDWARS) {
            for (UUID uuid : session.players) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null) {
                    player.teleport(spawnAt(session, teamSpawnIndex(session, uuid)));
                    player.sendMessage("§7你是 §f" + teamName(session.teams.getOrDefault(uuid, 0)) + " §7队。");
                }
            }
        }
        kit(session);
        broadcast(session, "&a&l游戏开始！ &7玩法：&f" + session.arena.type().display());
        broadcast(session, "&7" + session.arena.type().description());
    }

    static String teamName(int team) {
        return switch (team) {
            case 0 -> "红";
            case 1 -> "蓝";
            case 2 -> "绿";
            default -> "黄";
        };
    }

    private Location spawnAt(Session session, int index) {
        Location base = session.arena.spawn(index);
        if (base == null) {
            return Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        World world = session.world != null ? session.world : base.getWorld();
        if (world == null) {
            return Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        return new Location(world, base.getX(), base.getY(), base.getZ(), base.getYaw(), base.getPitch());
    }

    private int teamSpawnIndex(Session session, UUID uuid) {
        int team = session.teams.getOrDefault(uuid, 0);
        int count = 0;
        for (java.util.Map.Entry<UUID, Integer> entry : session.teams.entrySet()) {
            if (entry.getValue() == team && entry.getKey().equals(uuid)) {
                break;
            }
            if (entry.getValue() == team) {
                count++;
            }
        }
        return Math.min(session.arena.spawns().size() - 1, team * 2 + Math.min(1, count));
    }

    private void rebuildPlatform(Session session) {
        Arena arena = session.arena;
        if (session.world == null) {
            return;
        }
        String raw = arena.platform();
        if (raw == null || raw.isBlank()) {
            raw = switch (arena.type()) {
                case SPLEEF -> "-14,-14,14,14," + arena.floorY() + ",SNOW_BLOCK";
                case TNTRUN -> "-15,-15,15,15," + arena.floorY() + ",SAND";
                case SUMO -> "-12,-12,12,12," + arena.floorY() + ",SMOOTH_QUARTZ";
                case LMS -> "-15,-15,15,15," + arena.floorY() + ",STONE_BRICKS";
                case KOTH -> "-12,-12,12,12," + arena.floorY() + ",SMOOTH_STONE";
                case OITC -> "-12,-12,12,12," + arena.floorY() + ",OAK_PLANKS";
                case TNT_TAG, HOT_POTATO -> "-10,-10,10,10," + arena.floorY() + ",RED_CONCRETE";
                case MUSICAL_CHAIRS -> "-10,-10,10,10," + arena.floorY() + ",SPRUCE_PLANKS";
                case HIDE_SEEK -> "-14,-14,14,14," + arena.floorY() + ",GRASS_BLOCK";
                case DUEL -> "-7,-7,7,7," + arena.floorY() + ",STONE_BRICKS";
                default -> "";
            };
        }
        if (raw.isBlank()) {
            return;
        }
        String[] parts = raw.split(",");
        if (parts.length < 6) {
            return;
        }
        try {
            int x1 = Integer.parseInt(parts[0]);
            int z1 = Integer.parseInt(parts[1]);
            int x2 = Integer.parseInt(parts[2]);
            int z2 = Integer.parseInt(parts[3]);
            int y = Integer.parseInt(parts[4]);
            Material material = Material.matchMaterial(parts[5]);
            if (material == null) {
                return;
            }
            for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                    Block block = session.world.getBlockAt(x, y, z);
                    if (block.getType() == Material.AIR || block.isLiquid()) {
                        block.setType(material);
                    }
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("重建场地失败：" + throwable.getMessage());
        }
    }

    private void bedwarsTick(Session session) {
        int second = session.fastCounter / 4;
        if (session.fastCounter % 4 != 0) {
            return;
        }
        if (second % 10 == 0 && session.world != null) {
            org.bukkit.Location center = new org.bukkit.Location(session.world, 0.5,
                    session.arena.floorY() + 2, 0.5);
            session.world.dropItem(center, new ItemStack(Material.IRON_INGOT, 2));
        }
        if (second % 30 == 15 && session.world != null) {
            org.bukkit.Location center = new org.bukkit.Location(session.world, 0.5,
                    session.arena.floorY() + 2, 0.5);
            session.world.dropItem(center, new ItemStack(Material.GOLD_INGOT, 1));
        }
        if (session.respawn.isEmpty()) {
            return;
        }
        for (UUID uuid : new ArrayList<>(session.respawn.keySet())) {
            if (session.respawn.get(uuid) <= second) {
                session.respawn.remove(uuid);
                Player player = Bukkit.getPlayer(uuid);
                if (player == null || !session.alive.contains(uuid)) {
                    continue;
                }
                player.setGameMode(GameMode.SURVIVAL);
                player.setHealth(20.0);
                player.setFoodLevel(20);
                player.getInventory().clear();
                giveBedwarsKit(session, player);
                player.teleport(spawnAt(session, teamSpawnIndex(session, uuid)));
                plugin.msg().send(player, "&a复活了，床还在就还能打。");
            }
        }
    }

    private void luckyTick(Session session) {
        if (session.fastCounter % 32 != 0) {
            return;
        }
        List<Material> pool = List.of(Material.GOLDEN_APPLE, Material.IRON_SWORD,
                Material.DIAMOND_SWORD, Material.ENDER_PEARL, Material.SNOWBALL,
                Material.BOW, Material.FIREWORK_ROCKET, Material.GOLDEN_PICKAXE,
                Material.SLIME_BALL, Material.SPECTRAL_ARROW, Material.TNT,
                Material.DIAMOND_BOOTS, Material.SHIELD, Material.FISHING_ROD);
        for (UUID uuid : new ArrayList<>(session.alive)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            Material gift = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
            if (gift == Material.BOW) {
                player.getInventory().addItem(new ItemStack(Material.BOW, 1));
                player.getInventory().addItem(new ItemStack(Material.ARROW, 8));
            } else if (gift == Material.FIREWORK_ROCKET) {
                player.getInventory().addItem(new ItemStack(Material.FIREWORK_ROCKET, 4));
            } else {
                player.getInventory().addItem(new ItemStack(gift, 1));
            }
            plugin.msg().send(player, "&d天降道具：&f" + gift.name().toLowerCase().replace('_', ' '));
        }
    }

    private void waterCubeTick(Session session) {
        if (!session.waterSet) {
            return;
        }
        for (UUID uuid : new ArrayList<>(session.alive)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            org.bukkit.Location location = player.getLocation();
            if (location.getY() > session.waterY + 4) {
                continue;
            }
            double dx = location.getX() - (session.waterX + 0.5);
            double dz = location.getZ() - (session.waterZ + 0.5);
            boolean inWater = dx * dx + dz * dz <= 6.25;
            if (inWater) {
                session.score.merge(uuid, 1, Integer::sum);
                plugin.msg().send(player, "&b进水成功！当前得分 &e" + session.score.get(uuid));
                player.teleport(spawnAt(session, 0));
                player.setFallDistance(0);
            } else {
                eliminate(session, player, "跳偏了，没进水池");
            }
        }
    }

    private void kit(Session session) {
        List<UUID> list = new ArrayList<>(session.players);
        switch (session.arena.type()) {
            case SPLEEF -> {
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player == null) {
                        continue;
                    }
                    player.getInventory().addItem(new ItemStack(Material.SNOWBALL, 16));
                    if (session.arena.id().contains("arrow")) {
                        player.getInventory().addItem(new ItemStack(Material.BOW, 1));
                        player.getInventory().addItem(new ItemStack(Material.ARROW, 16));
                    }
                }
            }
            case TNTRUN -> {
            }
            case SUMO -> {
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null) {
                        player.getInventory().addItem(new ItemStack(Material.SLIME_BALL, 1));
                    }
                }
            }
            case LMS, DUEL -> {
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player == null) {
                        continue;
                    }
                    player.getInventory().addItem(new ItemStack(Material.IRON_SWORD, 1));
                    player.getInventory().addItem(new ItemStack(Material.BREAD, 8));
                    player.getInventory().setChestplate(new ItemStack(Material.IRON_CHESTPLATE, 1));
                }
            }
            case OITC -> {
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player == null) {
                        continue;
                    }
                    player.getInventory().addItem(new ItemStack(Material.BOW, 1));
                    player.getInventory().addItem(new ItemStack(Material.ARROW, 1));
                }
            }
            case SNOWBALL -> {
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null) {
                        player.getInventory().addItem(new ItemStack(Material.SNOWBALL, 32));
                    }
                }
            }
            case HOT_POTATO -> {
                session.holder = list.get(0);
                Player holder = Bukkit.getPlayer(session.holder);
                if (holder != null) {
                    holder.getInventory().setItemInMainHand(new ItemStack(Material.POTATO, 1));
                }
            }
            case TNT_TAG -> session.holder = list.get(0);
            case HIDE_SEEK -> {
                session.seeker = list.get(0);
                Player seeker = Bukkit.getPlayer(session.seeker);
                if (seeker != null) {
                    seeker.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 20, 1));
                    seeker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 20 * 20, 10));
                    seeker.sendMessage("§6你是抓人的一方，20 秒后出发！");
                }
            }
            case BEDWARS -> {
                restoreBeds(session);
                for (UUID uuid : list) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player != null) {
                        giveBedwarsKit(session, player);
                    }
                }
            }
            default -> {
            }
        }
    }

    /** 每局重铺床，避免上一局拆掉后永久消失。 */
    private void restoreBeds(Session session) {
        World world = Bukkit.getWorld(session.arena.worldName());
        if (world == null) {
            return;
        }
        for (String raw : session.arena.beds()) {
            String[] parts = raw.split(",");
            if (parts.length < 4) {
                continue;
            }
            try {
                int bx = Integer.parseInt(parts[0]);
                int by = Integer.parseInt(parts[1]);
                int bz = Integer.parseInt(parts[2]);
                int team = Integer.parseInt(parts[3]);
                Material bed = switch (team) {
                    case 0 -> Material.RED_BED;
                    case 1 -> Material.BLUE_BED;
                    case 2 -> Material.GREEN_BED;
                    default -> Material.YELLOW_BED;
                };
                org.bukkit.block.data.type.Bed head = (org.bukkit.block.data.type.Bed) bed.createBlockData();
                head.setPart(org.bukkit.block.data.type.Bed.Part.HEAD);
                head.setFacing(BlockFace.NORTH);
                org.bukkit.block.data.type.Bed foot = (org.bukkit.block.data.type.Bed) bed.createBlockData();
                foot.setPart(org.bukkit.block.data.type.Bed.Part.FOOT);
                foot.setFacing(BlockFace.NORTH);
                world.getBlockAt(bx, by, bz).setBlockData(head, false);
                world.getBlockAt(bx, by, bz + 1).setBlockData(foot, false);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void giveBedwarsKit(Session session, Player player) {
        int team = session.teams.getOrDefault(player.getUniqueId(), 0);
        Material wool = switch (team) {
            case 0 -> Material.RED_WOOL;
            case 1 -> Material.BLUE_WOOL;
            case 2 -> Material.GREEN_WOOL;
            default -> Material.YELLOW_WOOL;
        };
        player.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD, 1));
        player.getInventory().addItem(new ItemStack(Material.WOODEN_PICKAXE, 1));
        player.getInventory().addItem(new ItemStack(wool, 16));
        player.getInventory().addItem(new ItemStack(Material.APPLE, 4));
    }

    // ------------------------------------------------------------------
    //  主循环
    // ------------------------------------------------------------------
    private void tick() {
        for (Session session : new ArrayList<>(sessions.values())) {
            switch (session.phase) {
                case WAITING -> {
                    if (session.players.isEmpty() && session.world != null) {
                        cleanupWorld(session);
                    }
                }
                case COUNTDOWN -> {
                    if (session.players.size() < session.arena.type().minPlayers()
                            && session.countdown <= plugin.getConfig().getInt("minigames.countdown-seconds", 15)) {
                        session.countdown = Math.min(session.countdown + 1,
                                plugin.getConfig().getInt("minigames.countdown-seconds", 15));
                    }
                    session.countdown--;
                    if (session.countdown <= 0) {
                        if (session.players.size() < session.arena.type().minPlayers()) {
                            session.countdown = 5;
                            continue;
                        }
                        begin(session);
                    } else if (session.countdown <= 5 || session.countdown % 5 == 0) {
                        broadcast(session, "&e" + session.countdown + " &7秒后开始……");
                    }
                }
                case RUNNING -> {
                    session.timer--;
                    session.phaseTimer++;
                    updateHud(session);
                    rulesTick(session);
                    if (session.phase != Phase.RUNNING) {
                        continue;
                    }
                    checkEnd(session);
                    if (session.phase != Phase.RUNNING) {
                        continue;
                    }
                    if (session.timer <= 0) {
                        end(session, healthWinner(session), "时间到");
                    }
                }
                case ENDING -> {
                }
            }
        }
    }

    private void fastTick() {
        for (Session session : new ArrayList<>(sessions.values())) {
            if (session.phase != Phase.RUNNING) {
                continue;
            }
            session.fastCounter++;
            switch (session.arena.type()) {
                case BEDWARS -> bedwarsTick(session);
                case LUCKY_PILLARS -> luckyTick(session);
                case WATER_CUBE -> waterCubeTick(session);
                case TNTRUN -> {
                    if (session.fastCounter % 8 != 0) {
                        break;
                    }
                    for (UUID uuid : new ArrayList<>(session.alive)) {
                        Player player = Bukkit.getPlayer(uuid);
                        if (player == null) {
                            continue;
                        }
                        Block below = player.getLocation().subtract(0, 1, 0).getBlock();
                        if (below.getType() != Material.AIR) {
                            below.setType(Material.AIR);
                            player.getWorld().spawnParticle(org.bukkit.Particle.BLOCK, below.getLocation().add(0.5, 1, 0.5),
                                    8, 0.3, 0.1, 0.3, 0.01, below.getBlockData());
                        }
                    }
                }
                case SPLEEF, PILLARS, DEATH_RUN -> {
                    if (session.arena.type() == GameType.PILLARS && session.fastCounter % 24 == 0) {
                        int y = session.arena.floorY() + session.fastCounter / 24;
                        for (int x = -20; x <= 20; x++) {
                            for (int z = -20; z <= 20; z++) {
                                Block block = session.world.getBlockAt(x, y, z);
                                if (block.getType() == Material.SANDSTONE) {
                                    block.setType(Material.AIR);
                                }
                            }
                        }
                    }
                    if (session.fastCounter % 16 == 0) {
                        for (UUID uuid : new ArrayList<>(session.alive)) {
                            Player player = Bukkit.getPlayer(uuid);
                            if (player == null) {
                                continue;
                            }
                            if (player.getLocation().getY() < session.arena.floorY() - 3) {
                                eliminate(session, player, "掉下去了");
                            }
                        }
                    }
                }
                default -> {
                }
            }
        }
    }

    /** 每秒给局内玩家刷一次动作栏：玩法 / 剩余时间 / 存活人数。 */
    private void updateHud(Session session) {
        int remain = Math.max(0, session.timer);
        String clock = String.format("%02d:%02d", remain / 60, remain % 60);
        String base = "§b" + session.arena.type().display() + " §8| §e" + clock
                + " §8| §a存活 " + session.alive.size() + "§7/§f" + session.players.size();
        if (session.arena.type() == GameType.BEDWARS) {
            StringBuilder beds = new StringBuilder();
            for (int team = 0; team < session.arena.teams(); team++) {
                beds.append(session.bedsAlive.contains(team) ? "§a床" : "§c无床").append("§7 ");
            }
            base = base + " §8| " + beds.toString().trim();
        }
        if (session.arena.type() == GameType.WATER_CUBE && !session.score.isEmpty()) {
            int best = 0;
            for (int value : session.score.values()) {
                best = Math.max(best, value);
            }
            base = base + " §8| §e最高分 " + best;
        }
        net.md_5.bungee.api.chat.BaseComponent[] bar =
                net.md_5.bungee.api.chat.TextComponent.fromLegacyText(
                        com.aurora.studio.plus.util.Text.color(base));
        for (UUID uuid : session.players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR, bar);
            }
        }
    }

    private void rulesTick(Session session) {
        switch (session.arena.type()) {
            case KOTH -> {
                if (session.world == null) {
                    return;
                }
                Location center = session.arena.spawn(0).clone();
                center.setY(session.arena.floorY() + 2);
                for (UUID uuid : new ArrayList<>(session.alive)) {
                    Player player = Bukkit.getPlayer(uuid);
                    if (player == null || !player.getWorld().equals(session.world)) {
                        continue;
                    }
                    Location location = player.getLocation();
                    if (Math.abs(location.getX()) <= 4 && Math.abs(location.getZ()) <= 4) {
                        int score = session.koth.merge(uuid, 1, Integer::sum);
                        if (score == 10 || score == 20 || score == 30) {
                            broadcast(session, "&e" + player.getName() + " &7已占点 &e" + score + " 秒");
                        }
                        if (score >= 30) {
                            end(session, player, "占点 30 秒");
                            return;
                        }
                    }
                }
            }
            case RED_LIGHT -> {
                if (session.phaseTimer % 8 == 0) {
                    session.green = !session.green;
                    broadcast(session, session.green ? "&a绿灯，快跑！" : "&c红灯，别动！");
                }
            }
            case MUSICAL_CHAIRS -> {
                if (session.phaseTimer % 12 == 0) {
                    session.green = !session.green;
                    broadcast(session, session.green ? "&a音乐响起，随便走" : "&c音乐停了，快找椅子坐下！");
                }
                if (!session.green) {
                    for (UUID uuid : new ArrayList<>(session.alive)) {
                        Player player = Bukkit.getPlayer(uuid);
                        if (player == null) {
                            continue;
                        }
                        Block below = player.getLocation().subtract(0, 1, 0).getBlock();
                        if (below.getType() != Material.OAK_STAIRS) {
                            eliminate(session, player, "没抢到椅子");
                        }
                    }
                }
            }
            case TNT_TAG -> {
                if (!session.alive.contains(session.holder) && !session.alive.isEmpty()) {
                    session.holder = new ArrayList<>(session.alive).get(0);
                }
                if (session.phaseTimer % 30 == 0 && session.holder != null) {
                    Player holder = Bukkit.getPlayer(session.holder);
                    if (holder != null) {
                        holder.getWorld().createExplosion(holder.getLocation(), 0F, false, false);
                        eliminate(session, holder, "TNT 爆炸了");
                        if (!session.alive.isEmpty()) {
                            session.holder = new ArrayList<>(session.alive).get(0);
                        }
                    }
                }
            }
            case HOT_POTATO -> {
                if (!session.alive.contains(session.holder) && !session.alive.isEmpty()) {
                    session.holder = new ArrayList<>(session.alive).get(0);
                }
                if (session.phaseTimer % 15 == 0 && session.holder != null) {
                    Player holder = Bukkit.getPlayer(session.holder);
                    if (holder != null) {
                        holder.damage(6.0);
                        broadcast(session, "&c" + holder.getName() + " &7手里的土豆太烫了！");
                    }
                }
            }
            case DEATH_RUN -> {
                if (session.phaseTimer % 6 == 0) {
                    session.lavaY++;
                    for (UUID uuid : new ArrayList<>(session.alive)) {
                        Player player = Bukkit.getPlayer(uuid);
                        if (player != null && player.getLocation().getY() < session.lavaY) {
                            eliminate(session, player, "被岩浆淹了");
                        }
                    }
                }
            }
            case HIDE_SEEK -> {
                if (session.phaseTimer == 20) {
                    broadcast(session, "&c抓的人出发了！");
                    Player seeker = session.seeker == null ? null : Bukkit.getPlayer(session.seeker);
                    if (seeker != null) {
                        seeker.removePotionEffect(PotionEffectType.BLINDNESS);
                        seeker.removePotionEffect(PotionEffectType.SLOWNESS);
                    }
                }
            }
            default -> {
            }
        }
    }

    private void checkEnd(Session session) {
        if (session.phase != Phase.RUNNING) {
            return;
        }
        switch (session.arena.type()) {
            case SNOWBALL -> {
                int teamA = 0;
                int teamB = 0;
                List<UUID> list = new ArrayList<>(session.players);
                for (UUID uuid : session.alive) {
                    int index = list.indexOf(uuid);
                    if (index >= 0 && index % 2 == 0) {
                        teamA++;
                    } else {
                        teamB++;
                    }
                }
                if (teamA == 0 || teamB == 0) {
                    end(session, null, "一方的雪球全部命中");
                }
            }
            case BEDWARS -> {
                java.util.Set<Integer> aliveTeams = new java.util.HashSet<>();
                for (UUID uuid : session.alive) {
                    aliveTeams.add(session.teams.getOrDefault(uuid, 0));
                }
                if (aliveTeams.size() <= 1 && session.players.size() >= 2) {
                    Player winner = session.alive.isEmpty() ? null
                            : Bukkit.getPlayer(session.alive.iterator().next());
                    end(session, winner, winner == null ? "全员阵亡"
                            : teamName(session.teams.getOrDefault(winner.getUniqueId(), 0)) + "队获胜");
                }
            }
            default -> {
                if (session.alive.size() <= 1 && session.players.size() >= 2) {
                    end(session, session.alive.isEmpty() ? null
                            : Bukkit.getPlayer(session.alive.iterator().next()), "最后一人存活");
                }
            }
        }
    }

    private Player healthWinner(Session session) {
        Player best = null;
        for (UUID uuid : session.alive) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && (best == null || player.getHealth() > best.getHealth())) {
                best = player;
            }
        }
        return best;
    }

    public void eliminate(Session session, Player player, String reason) {
        if (!session.alive.remove(player.getUniqueId())) {
            return;
        }
        session.fallen.add(player.getUniqueId());
        player.setGameMode(GameMode.SPECTATOR);
        player.teleport(spawnAt(session, 0));
        broadcast(session, "&c" + player.getName() + " &7被淘汰（" + reason + "），还剩 &e"
                + session.alive.size() + " &7人");
        if (session.alive.size() <= 1) {
            checkEnd(session);
        }
    }

    private void end(Session session, Player winner, String reason) {
        if (session.phase == Phase.ENDING) {
            return;
        }
        session.phase = Phase.ENDING;
        session.winner = winner == null ? null : winner.getName();
        String title = winner == null ? "没有赢家" : winner.getName();
        broadcast(session, "&6&l游戏结束 &7（" + reason + "）");
        broadcast(session, "&e赢家：&f" + title);
        double winReward = plugin.getConfig().getDouble("minigames.reward-win", 500.0);
        double playReward = plugin.getConfig().getDouble("minigames.reward-play", 50.0);
        for (UUID uuid : new ArrayList<>(session.players)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                continue;
            }
            if (winner != null && winner.getUniqueId().equals(uuid)) {
                plugin.economy().deposit(uuid, winReward);
                plugin.msg().send(player, "&a你赢了，奖励 &e" + plugin.economy().format(winReward));
            } else {
                plugin.economy().deposit(uuid, playReward);
                plugin.msg().send(player, "&7参与奖励 &e" + plugin.economy().format(playReward));
            }
        }
        for (UUID uuid : new ArrayList<>(session.players)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                playing.remove(uuid);
                restore(player);
            }
        }
        session.players.clear();
        session.alive.clear();
        session.phase = Phase.WAITING;
        session.countdown = plugin.getConfig().getInt("minigames.countdown-seconds", 15);
        session.phaseTimer = 0;
        resetArena(session);
    }

    private void resetArena(Session session) {
        World world = session.world;
        if (world == null) {
            return;
        }
        for (java.util.Map.Entry<String, Material> entry : session.changes.entrySet()) {
            String[] parts = entry.getKey().split(":");
            if (parts.length != 4) {
                continue;
            }
            try {
                Block block = world.getBlockAt(Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
                block.setType(entry.getValue());
            } catch (Throwable ignored) {
            }
        }
        session.changes.clear();
        rebuildPlatform(session);
        clearArena(world);
    }

    private void clearArena(World world) {
        if (world == null) {
            return;
        }
        for (org.bukkit.entity.Entity entity : world.getEntities()) {
            if (entity instanceof Player) {
                continue;
            }
            entity.remove();
        }
        world.setTime(6000);
        world.setStorm(false);
    }

    private void cleanupWorld(Session session) {
        if (session.world == null) {
            return;
        }
        World world = session.world;
        session.world = null;
        for (Player player : new ArrayList<>(world.getPlayers())) {
            player.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
        }
        Bukkit.unloadWorld(world, false);
        deleteFolder(new File(Bukkit.getWorldContainer(), world.getName()));
    }

    private void copyFolder(File source, File target) {
        try {
            java.nio.file.Files.walk(source.toPath()).forEach(path -> {
                try {
                    java.nio.file.Path destination = target.toPath()
                            .resolve(source.toPath().relativize(path).toString());
                    if (java.nio.file.Files.isDirectory(path)) {
                        java.nio.file.Files.createDirectories(destination);
                    } else {
                        java.nio.file.Files.copy(path, destination,
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable throwable) {
            plugin.getLogger().warning("复制地图失败：" + throwable.getMessage());
        }
    }

    private void deleteFolder(File folder) {
        if (folder == null || !folder.isDirectory()) {
            return;
        }
        File[] files = folder.listFiles();
        if (files != null) {
            for (File file : files) {
                deleteFolder(file);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        folder.delete();
    }

    private World freshWorld(Arena arena) {
        World existing = Bukkit.getWorld(arena.worldName());
        if (existing != null) {
            for (Player player : new ArrayList<>(existing.getPlayers())) {
                player.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
            }
            Bukkit.unloadWorld(existing, false);
        }
        File target = new File(Bukkit.getWorldContainer(), arena.worldName());
        deleteFolder(target);
        if (arena.folder() != null && arena.folder().isDirectory()) {
            copyFolder(arena.folder(), target);
        }
        return loadWorld(arena);
    }

    private World loadWorld(Arena arena) {
        World world = Bukkit.getWorld(arena.worldName());
        if (world != null) {
            return world;
        }
        File source = arena.folder();
        File target = new File(Bukkit.getWorldContainer(), arena.worldName());
        if (source != null && source.isDirectory()) {
            File sourceStamp = new File(source, "arena.yml");
            File targetStamp = new File(target, "arena.yml");
            boolean stale = target.isDirectory() && (!targetStamp.isFile()
                    || (sourceStamp.isFile() && sourceStamp.length() != targetStamp.length()));
            if (!target.isDirectory() || stale) {
                World loaded = Bukkit.getWorld(arena.worldName());
                if (loaded != null) {
                    Bukkit.unloadWorld(loaded, false);
                }
                deleteFolder(target);
                copyFolder(source, target);
            }
        }
        world = Bukkit.createWorld(new org.bukkit.WorldCreator(arena.worldName())
                .generateStructures(false));
        if (world != null) {
            world.setGameRule(org.bukkit.GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(org.bukkit.GameRule.DO_DAYLIGHT_CYCLE, false);
            world.setGameRule(org.bukkit.GameRule.KEEP_INVENTORY, true);
            world.setGameRule(org.bukkit.GameRule.ANNOUNCE_ADVANCEMENTS, false);
            world.setTime(6000);
            world.setStorm(false);
        }
        return world;
    }

    // ------------------------------------------------------------------
    //  玩家状态快照
    // ------------------------------------------------------------------
    public record Snapshot(ItemStack[] contents, ItemStack[] armor, Location location,
                           GameMode mode, int level, float exp, double health, int food) {
        static Snapshot of(Player player) {
            return new Snapshot(player.getInventory().getContents().clone(),
                    player.getInventory().getArmorContents().clone(),
                    player.getLocation().clone(), player.getGameMode(), player.getLevel(),
                    player.getExp(), player.getHealth(), player.getFoodLevel());
        }
    }

    private void restore(Player player) {
        Snapshot snapshot = snapshots.remove(player.getUniqueId());
        if (snapshot == null) {
            player.setGameMode(GameMode.SURVIVAL);
            player.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
            return;
        }
        player.getInventory().setContents(snapshot.contents());
        player.getInventory().setArmorContents(snapshot.armor());
        player.setGameMode(snapshot.mode());
        player.setLevel(snapshot.level());
        player.setExp(snapshot.exp());
        player.teleport(snapshot.location());
        player.setHealth(Math.max(1.0, Math.min(snapshot.health(), 20.0)));
        player.setFoodLevel(snapshot.food());
    }

    private void broadcast(Session session, String text) {
        for (UUID uuid : session.players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                plugin.msg().send(player, text);
            }
        }
    }

    // ------------------------------------------------------------------
    //  事件
    // ------------------------------------------------------------------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Session session = sessionOf(event.getPlayer());
        if (session == null || session.phase != Phase.RUNNING) {
            return;
        }
        Player player = event.getPlayer();
        GameType type = session.arena.type();
        if (!session.alive.contains(player.getUniqueId())) {
            return;
        }
        if (type == GameType.PARKOUR || type == GameType.RED_LIGHT) {
            Location finish = session.arena.finish();
            if (finish != null && player.getWorld().equals(finish.getWorld())
                    && player.getLocation().distanceSquared(finish) < 4.0) {
                end(session, player, "到达终点");
                return;
            }
        }
        if (type == GameType.RED_LIGHT && !session.green) {
            Location from = event.getFrom();
            Location to = event.getTo();
            if (from.distanceSquared(to) > 0.04) {
                eliminate(session, player, "红灯乱动");
                return;
            }
        }
        if (type == GameType.PARKOUR && player.getLocation().getY() < session.arena.floorY() - 5) {
            player.teleport(session.arena.spawn(0));
            plugin.msg().send(player, "&7掉下去了，回到起点。");
        }
        if (type.fallEliminates() && type != GameType.PARKOUR
                && player.getLocation().getY() < session.arena.floorY() - 4) {
            eliminate(session, player, "掉出场地");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Session session = sessionOf(event.getPlayer());
        if (session == null || session.phase != Phase.RUNNING) {
            return;
        }
        GameType type = session.arena.type();
        if (type == GameType.BEDWARS) {
            Block block = event.getBlock();
            if (block.getType().name().endsWith("_BED")) {
                for (String raw : session.arena.beds()) {
                    String[] parts = raw.split(",");
                    if (parts.length < 4) {
                        continue;
                    }
                    try {
                        int bx = Integer.parseInt(parts[0]);
                        int by = Integer.parseInt(parts[1]);
                        int bz = Integer.parseInt(parts[2]);
                        int team = Integer.parseInt(parts[3]);
                        if (Math.abs(block.getX() - bx) <= 3 && Math.abs(block.getY() - by) <= 2
                                && Math.abs(block.getZ() - bz) <= 3) {
                            event.setDropItems(false);
                            if (session.bedsAlive.remove(team)) {
                                broadcast(session, "&c&l" + teamName(team) + "队的床被拆了！&7（"
                                        + event.getPlayer().getName() + " 干的）");
                                if (!session.alive.isEmpty()) {
                                    checkEnd(session);
                                }
                            }
                            return;
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return;
        }
        if (type != GameType.SPLEEF && type != GameType.TNTRUN) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getBlock();
        Material material = block.getType();
        session.changes.putIfAbsent(key(block.getLocation()), material);
        if (material == Material.SNOW_BLOCK || material == Material.SAND || material == Material.ICE
                || material == Material.WHITE_WOOL) {
            event.setDropItems(false);
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        Session session = sessionOf(event.getPlayer());
        if (session == null || session.phase != Phase.RUNNING) {
            return;
        }
        GameType type = session.arena.type();
        if (type != GameType.PILLARS && type != GameType.SPLEEF && type != GameType.TNTRUN
                && type != GameType.BEDWARS) {
            event.setCancelled(true);
            return;
        }
        session.changes.putIfAbsent(key(event.getBlock().getLocation()), Material.AIR);
    }

    private static String key(Location location) {
        return location.getWorld().getName() + ":" + location.getBlockX() + ":"
                + location.getBlockY() + ":" + location.getBlockZ();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Session session = sessionOf(victim);
        if (session == null || session.phase != Phase.RUNNING) {
            return;
        }
        Player attacker = event.getDamager() instanceof Player player ? player
                : event.getDamager() instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player shooter ? shooter : null;
        GameType type = session.arena.type();
        if (type == GameType.SUMO) {
            event.setDamage(0.0);
            if (attacker != null) {
                org.bukkit.util.Vector vector = victim.getLocation().toVector()
                        .subtract(attacker.getLocation().toVector()).normalize().multiply(1.2).setY(0.5);
                victim.setVelocity(vector);
            }
            return;
        }
        if (type == GameType.TNT_TAG && attacker != null && attacker != victim) {
            event.setCancelled(true);
            if (session.holder != null && session.holder.equals(attacker.getUniqueId())) {
                session.holder = victim.getUniqueId();
                broadcast(session, "&c" + victim.getName() + " &7被点到了，现在是 TNT！");
            }
            return;
        }
        if (type == GameType.HOT_POTATO && attacker != null && attacker != victim) {
            event.setCancelled(true);
            if (session.holder != null && session.holder.equals(attacker.getUniqueId())) {
                attacker.getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                victim.getInventory().setItemInMainHand(new ItemStack(Material.POTATO, 1));
                session.holder = victim.getUniqueId();
                broadcast(session, "&e" + victim.getName() + " &7接到土豆了！");
            }
            return;
        }
        if (type == GameType.HIDE_SEEK && attacker != null && session.seeker != null
                && session.seeker.equals(attacker.getUniqueId())) {
            eliminate(session, victim, "被抓到");
            return;
        }
        if (type == GameType.SNOWBALL) {
            event.setDamage(0.0);
            eliminate(session, victim, "被雪球砸中");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Session session = sessionOf(player);
        if (session == null) {
            return;
        }
        event.setKeepInventory(false);
        event.getDrops().clear();
        if (session.phase != Phase.RUNNING) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(player.getUniqueId());
                if (online != null) {
                    online.spigot().respawn();
                    online.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
                }
            });
            return;
        }
        if (session.arena.type() == GameType.BEDWARS) {
            int team = session.teams.getOrDefault(player.getUniqueId(), 0);
            boolean bedAlive = session.bedsAlive.contains(team);
            event.setDeathMessage(null);
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(player.getUniqueId());
                if (online == null) {
                    return;
                }
                online.spigot().respawn();
                online.setHealth(20.0);
                online.setFoodLevel(20);
                if (!bedAlive) {
                    eliminate(session, online, "床没了，阵亡出局");
                } else {
                    online.setGameMode(GameMode.SPECTATOR);
                    session.respawn.put(online.getUniqueId(), session.phaseTimer + 5);
                    plugin.msg().send(online, "&7你阵亡了，5 秒后在队伍出生点复活。");
                }
            });
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player online = Bukkit.getPlayer(player.getUniqueId());
            if (online != null) {
                online.spigot().respawn();
                if (session.alive.contains(online.getUniqueId())) {
                    eliminate(session, online, "阵亡");
                } else {
                    online.teleport(session.arena.spawn(0));
                }
            }
        });
    }

    @EventHandler
    public void onProjectile(ProjectileHitEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player shooter)
                || !(event.getEntity() instanceof org.bukkit.entity.Projectile projectile)) {
            return;
        }
        Session session = sessionOf(shooter);
        if (session == null || session.phase != Phase.RUNNING) {
            return;
        }
        if (session.arena.type() == GameType.SPLEEF && event.getHitBlock() != null) {
            Block block = event.getHitBlock();
            if (block.getType() == Material.SNOW_BLOCK || block.getType() == Material.ICE) {
                block.setType(Material.AIR);
            }
            return;
        }
        if (session.arena.type() == GameType.OITC && event.getHitEntity() instanceof Player victim) {
            eliminate(session, victim, "中箭");
            plugin.msg().send(shooter, "&a命中！");
        }
        if (session.arena.type() == GameType.SNOWBALL && event.getHitEntity() instanceof Player victim) {
            eliminate(session, victim, "被雪球砸中");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessionOf(event.getPlayer());
        if (session == null) {
            return;
        }
        session.players.remove(event.getPlayer().getUniqueId());
        session.alive.remove(event.getPlayer().getUniqueId());
        session.spectators.remove(event.getPlayer().getUniqueId());
        playing.remove(event.getPlayer().getUniqueId());
        snapshots.remove(event.getPlayer().getUniqueId());
        if (session.phase == Phase.RUNNING) {
            checkEnd(session);
        }
    }
}