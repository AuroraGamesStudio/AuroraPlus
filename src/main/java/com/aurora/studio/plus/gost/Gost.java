package com.aurora.studio.plus.gost;

import com.aurora.studio.plus.gost.util.Compat;
import com.aurora.studio.plus.gost.commands.GostCommand;
import com.aurora.studio.plus.gost.commands.GostAdminCommand;
import com.aurora.studio.plus.gost.listeners.*;
import com.aurora.studio.plus.gost.managers.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import com.aurora.studio.plus.AuroraPlusPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.logging.Logger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Gost 极限生存对抗小游戏 —— 内置模块。
 *
 * <p>原本是独立插件（extends JavaPlugin），现在作为 AuroraPlus 的 feature 模块运行：
 * 由 {@link AuroraPlusPlugin} 构造并调用 {@link #enable()}，配置/资源/日志全部走 AuroraPlus 的通道，
 * 数据目录独立为 {@code plugins/AuroraPlus/gost/}，命令注册在 AuroraPlus 的 plugin.yml 里。
 * 这样腐竹只需要装 AuroraPlus 一个 jar。</p>
 */
public class Gost {
    
    private static Gost instance;
    
    /** 宿主插件，代替原来 JavaPlugin 的 this */
    private final AuroraPlusPlugin core;
    
    /** 模块自己的数据目录：plugins/AuroraPlus/gost/ */
    private final File dataFolder;
    
    private FileConfiguration config;
    
    private final Logger logger;
    
    private boolean enabled = false;
    
    private boolean spearRushEnabled = false;
    
    private ConfigManager configManager;
    private GameManager gameManager;
    private PlayerManager playerManager;
    private ItemManager itemManager;
    private TeamManager teamManager;
    private AreaManager areaManager;
    private SelectionManager selectionManager;
    private EconomyManager economyManager;
    private ActionBarManager actionBarManager;
    private LanguageManager languageManager;
    private ItemSpawnManager itemSpawnManager;
    private SecondChanceListener secondChanceListener;
    private DarkEffectManager darkEffectManager;
    private HeartbeatManager heartbeatManager;
    private DivineGuardianManager divineGuardianManager;
    private GhostParticleManager ghostParticleManager;
    private SaturationManager saturationManager;
    
    public Gost(AuroraPlusPlugin core) {
        this.core = core;
        this.logger = core.getLogger();
        this.dataFolder = new File(core.getDataFolder(), "gost");
        if (!this.dataFolder.exists() && !this.dataFolder.mkdirs()) {
            logger.warning("[Gost] 无法创建数据目录: " + this.dataFolder.getAbsolutePath());
        }
    }
    
    // ---------------- 替代原 JavaPlugin 的宿主接口 ----------------
    
    public AuroraPlusPlugin core() {
        return core;
    }
    
    public Logger getLogger() {
        return logger;
    }
    
    public org.bukkit.Server getServer() {
        return core.getServer();
    }
    
    public String getName() {
        return "Gost";
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public File getDataFolder() {
        return dataFolder;
    }
    
    public FileConfiguration getConfig() {
        if (config == null) {
            File file = new File(dataFolder, "config.yml");
            if (!file.exists()) {
                saveDefaultConfig();
            }
            config = YamlConfiguration.loadConfiguration(file);
        }
        return config;
    }
    
    public void saveConfig() {
        if (config == null) {
            return;
        }
        try {
            config.save(new File(dataFolder, "config.yml"));
        } catch (Exception e) {
            logger.warning("[Gost] 保存 config.yml 失败: " + e.getMessage());
        }
    }
    
    public void reloadConfig() {
        config = YamlConfiguration.loadConfiguration(new File(dataFolder, "config.yml"));
    }
    
    /** 首次启动时把 jar 里的 gost/config.yml 释放到数据目录 */
    public void saveDefaultConfig() {
        saveResource("config.yml", false);
    }
    
    public void saveResource(String resourcePath, boolean replace) {
        if (resourcePath == null || resourcePath.isEmpty()) {
            return;
        }
        File outFile = new File(dataFolder, resourcePath);
        if (outFile.exists() && !replace) {
            return;
        }
        try (InputStream in = getResource(resourcePath)) {
            if (in == null) {
                return;
            }
            File parent = outFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.copy(in, outFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            logger.warning("[Gost] 释放资源 " + resourcePath + " 失败: " + e.getMessage());
        }
    }
    
    /** jar 内置资源统一放在 gost/ 子目录，避免和 AuroraPlus 自己的 config.yml 等同名文件冲突 */
    public InputStream getResource(String filename) {
        if (filename == null) {
            return null;
        }
        ClassLoader loader = core.getClass().getClassLoader();
        InputStream in = loader.getResourceAsStream("gost/" + filename);
        return in != null ? in : loader.getResourceAsStream(filename);
    }
    
    /**
     * 从 AuroraPlus 的小游戏地图库里找 type=GOST 的地图，复制成 Gost 的游戏世界。
     *
     * <p>地图库路径：plugins/AuroraPlus/minigames/worlds/mg_&lt;id&gt;/，由 MapPack 从
     * maps.json 下载解压。这样 Gost 的地图和其他 19 种小游戏走同一套分发：腐竹更新地图库就能换图，
     * 不需要重新下载插件。</p>
     *
     * @return 是否成功准备好世界目录
     */
    private boolean installLibraryMap(String worldName) {
        if (!getConfig().getBoolean("map.use-library", true)) {
            return false;
        }
        File worldsDir = new File(core.getDataFolder(), "minigames/worlds");
        if (!worldsDir.isDirectory()) {
            return false;
        }
        File[] folders = worldsDir.listFiles();
        if (folders == null) {
            return false;
        }
        File target = new File(Bukkit.getWorldContainer(), worldName);
        for (File folder : folders) {
            if (!folder.isDirectory()) {
                continue;
            }
            String arenaType = readArenaType(folder);
            if (!"GOST".equalsIgnoreCase(arenaType)) {
                continue;
            }
            // 用来源地图的时间戳做标记，地图库更新过才重新复制
            File stamp = new File(target, ".gost-source");
            String latest = String.valueOf(new File(folder, "arena.yml").lastModified());
            if (new File(target, "region").isDirectory() && stamp.isFile()) {
                try {
                    if (latest.equals(Files.readString(stamp.toPath()).trim())) {
                        return true;
                    }
                } catch (Throwable ignored) {
                }
            }
            try {
                deleteTree(target);
                copyTree(folder, target);
                new File(target, "session.lock").delete();
                new File(target, "uid.dat").delete();
                Files.writeString(new File(target, ".gost-source").toPath(), latest);
                getLogger().info("已从小地图库安装 Gost 地图: " + folder.getName() + " → " + worldName);
                return true;
            } catch (Throwable t) {
                getLogger().warning("安装地图库地图失败: " + t.getMessage());
                return false;
            }
        }
        return false;
    }
    
    /** 只读 arena.yml 的 type 字段，避免依赖 minigame 包的 Arena 类（那个类会校验地形标签） */
    private String readArenaType(File folder) {
        File file = new File(folder, "arena.yml");
        if (!file.isFile()) {
            return null;
        }
        try {
            return org.bukkit.configuration.file.YamlConfiguration
                    .loadConfiguration(file).getString("type", "");
        } catch (Throwable t) {
            return null;
        }
    }
    
    private void copyTree(File from, File to) throws java.io.IOException {
        if (from.isDirectory()) {
            if (!to.exists() && !to.mkdirs()) {
                throw new java.io.IOException("无法创建目录 " + to);
            }
            File[] children = from.listFiles();
            if (children != null) {
                for (File child : children) {
                    copyTree(child, new File(to, child.getName()));
                }
            }
        } else {
            File parent = to.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            Files.copy(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
    
    private void deleteTree(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteTree(child);
                }
            }
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
    
    /** 采样区域中心与四角，取最高的地表，避免地图中心正好是水池/悬崖导致区域高度算错 */
    private int surfaceY(World world, int cx, int cz, int radius) {
        int[] xs = {cx, cx - radius / 2, cx + radius / 2, cx - radius / 2, cx + radius / 2};
        int[] zs = {cz, cz - radius / 2, cz - radius / 2, cz + radius / 2, cz + radius / 2};
        int best = Integer.MIN_VALUE;
        for (int i = 0; i < xs.length; i++) {
            try {
                world.getChunkAt(xs[i] >> 4, zs[i] >> 4).load(true);
                int y = world.getHighestBlockYAt(xs[i], zs[i]);
                if (y > best) {
                    best = y;
                }
            } catch (Throwable ignored) {
            }
        }
        if (best == Integer.MIN_VALUE) {
            best = Math.max(Compat.minHeight(world) + 64, 64);
        }
        return best;
    }
    
    /** jar 里内置的地图包路径 */
    private static final String BUNDLED_MAP = "map/gost_map.zip";
    
    /**
     * 把 jar 内置的 Gost 地图世界解压到服务端根目录。
     *
     * <p>地图以 zip 形式塞在 jar 的 gost/map/gost_map.zip 里（约 3MB，解压后 18MB），
     * 腐竹不需要额外下载或手动放世界文件夹，开箱即用。只在目标目录不存在时执行一次。</p>
     *
     * @return 是否成功释放出可用的世界目录
     */
    private boolean extractBundledMap(String worldName) {
        if (!getConfig().getBoolean("map.auto-extract", true)) {
            getLogger().info("map.auto-extract 已关闭，跳过内置地图释放。");
            return false;
        }
        File jar = null;
        try {
            jar = new File(core.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (Throwable t) {
            getLogger().warning("无法定位插件 jar 路径: " + t.getMessage());
            return false;
        }
        if (!jar.isFile()) {
            getLogger().warning("插件不是以 jar 形式运行（可能是开发环境），跳过内置地图释放。");
            return false;
        }
        File target = new File(Bukkit.getWorldContainer(), worldName);
        long start = System.currentTimeMillis();
        int files = 0;
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry entry = zip.getEntry("gost/" + BUNDLED_MAP);
            if (entry == null) {
                getLogger().warning("jar 内未找到内置地图包 gost/" + BUNDLED_MAP + "。");
                return false;
            }
            File tempZip = new File(getDataFolder(), "gost_map.zip");
            try (InputStream in = zip.getInputStream(entry);
                 OutputStream out = new FileOutputStream(tempZip)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            getLogger().info("正在释放内置地图（首次启动需要几秒）...");
            if (!target.isDirectory() && !target.mkdirs()) {
                getLogger().warning("无法创建世界目录: " + target.getAbsolutePath());
                return false;
            }
            try (ZipFile mapZip = new ZipFile(tempZip)) {
                Enumeration<? extends ZipEntry> entries = mapZip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String name = e.getName();
                    // 防路径穿越
                    if (name.contains("..") || name.startsWith("/")) {
                        continue;
                    }
                    // 地图库格式：zip 根就是世界内容；旧内置格式：外面包一层 gost_map/
                    String rel = name.startsWith(worldName + "/")
                            ? name.substring(worldName.length() + 1)
                            : name;
                    if (rel.isEmpty()) {
                        continue;
                    }
                    File outFile = new File(target, rel);
                    if (e.isDirectory()) {
                        outFile.mkdirs();
                        continue;
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null && !parent.exists()) {
                        parent.mkdirs();
                    }
                    try (InputStream in = mapZip.getInputStream(e);
                         OutputStream out = new FileOutputStream(outFile)) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                    }
                    files++;
                }
            }
            if (!target.isDirectory()) {
                getLogger().warning("解压后仍未找到世界目录: " + target.getAbsolutePath());
                return false;
            }
            if (!usesDimensionLayout()) {
                flattenOverworld(target);
            }
            tempZip.delete();
            getLogger().info("内置地图已释放：" + files + " 个文件，耗时 "
                    + (System.currentTimeMillis() - start) + " ms → " + target.getAbsolutePath());
            return true;
        } catch (Throwable t) {
            getLogger().warning("释放内置地图失败: " + t.getMessage());
            return false;
        }
    }
    
    /** Paper 1.21.2 起世界存档改用 dimensions/minecraft/<维度>/ 布局 */
    private boolean usesDimensionLayout() {
        try {
            String ver = Bukkit.getBukkitVersion().split("-")[0];
            String[] p = ver.split("\\.");
            int minor = Integer.parseInt(p[1]);
            int patch = p.length > 2 ? Integer.parseInt(p[2]) : 0;
            return minor > 21 || (minor == 21 && patch >= 2);
        } catch (Throwable t) {
            return true;
        }
    }
    
    /** 老版本兼容：把 dimensions/minecraft/overworld 下的内容复制到世界根目录 */
    private void flattenOverworld(File worldDir) {
        File src = new File(worldDir, "dimensions/minecraft/overworld");
        if (!src.isDirectory()) {
            return;
        }
        for (String sub : new String[]{"region", "entities", "poi", "data"}) {
            File from = new File(src, sub);
            if (!from.isDirectory()) {
                continue;
            }
            File to = new File(worldDir, sub);
            to.mkdirs();
            File[] children = from.listFiles();
            if (children == null) {
                continue;
            }
            for (File child : children) {
                try {
                    Files.copy(child.toPath(), new File(to, child.getName()).toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (Throwable ignored) {
                }
            }
        }
        getLogger().info("已把主世界数据展开到世界根目录（兼容 1.21.2 之前的存档布局）。");
    }
    
    /**
     * 地图世界自动挂载：把 Gost 地图存档（含 dimensions/ 的子目录结构）当作独立世界加载。
     * 腐竹只需把地图文件夹放进服务端根目录，config.yml 的 map.world 填文件夹名即可。
     */
    private void loadMapWorld() {
        String worldName = getConfig().getString("map.world", "gost_map");
        if (worldName == null || worldName.trim().isEmpty()) {
            return;
        }
        worldName = worldName.trim();
        if (Bukkit.getWorld(worldName) != null) {
            getLogger().info("地图世界已在运行: " + worldName);
            return;
        }
        if (!getConfig().getBoolean("map.auto-load", true)) {
            return;
        }
        // 第一优先：地图库（minigames/maps.json 里 type=GOST 的地图），和另外 19 种小游戏同一个来源
        if (installLibraryMap(worldName)) {
            getLogger().info("使用地图库中的 Gost 地图: " + worldName);
        }
        File dir = new File(Bukkit.getWorldContainer(), worldName);
        if (!dir.isDirectory()) {
            // jar 内自带地图包，首次启动自动铺到服务端根目录
            if (!extractBundledMap(worldName)) {
                getLogger().warning("地图世界目录不存在: " + dir.getAbsolutePath() + "，且内置地图包释放失败，跳过自动挂载。");
                return;
            }
        }
        try {
            World world = new WorldCreator(worldName)
                    .environment(World.Environment.NORMAL)
                    .type(WorldType.NORMAL)
                    .createWorld();
            if (world != null) {
                world.setAutoSave(true);
                world.setKeepSpawnInMemory(false);
                Location spawn = world.getSpawnLocation();
                getLogger().info("地图世界已挂载: " + worldName
                        + "（出生点 " + spawn.getBlockX() + ", " + spawn.getBlockY() + ", " + spawn.getBlockZ() + "）");
            } else {
                getLogger().warning("地图世界挂载返回空: " + worldName);
            }
        } catch (Throwable t) {
            getLogger().warning("地图世界挂载失败: " + worldName + " - " + t.getMessage());
        }
    }

    /**
     * 首次启动时按地图出生点自动圈一个默认游戏区域，腐竹开箱即用；
     * 之后可用 /gostadmin pos1 pos2 save <名字> 自行调整。
     */
    private void setupDefaultArea() {
        String worldName = getConfig().getString("map.world", "gost_map");
        if (worldName == null || worldName.trim().isEmpty() || !getConfig().getBoolean("map.auto-area", true)) {
            return;
        }
        World world = Bukkit.getWorld(worldName.trim());
        if (world == null) {
            return;
        }
        String areaName = getConfig().getString("map.default-area", "default");
        if (areaManager.getArea(areaName) != null) {
            getLogger().info("默认区域已存在: " + areaName);
            return;
        }
        Location spawn = world.getSpawnLocation();
        int radius = Math.max(16, getConfig().getInt("map.region-radius", 100));
        int centerX = spawn.getBlockX();
        int centerZ = spawn.getBlockZ();
        // 地图是别人建好的存档，world.getSpawnLocation() 可能落在虚空（尤其是没有 level.dat 的地图包），
        // 所以自己按地表演算中心高度，别信 spawn 的 Y。
        int ground = surfaceY(world, centerX, centerZ, radius);
        int floor = Math.max(Compat.minHeight(world), ground - 40);
        int ceiling = Math.min(Compat.maxHeight(world) - 1, ground + 32);
        world.setSpawnLocation(centerX, ground + 1, centerZ);
        Location pos1 = new Location(world, centerX - radius, floor, centerZ - radius);
        Location pos2 = new Location(world, centerX + radius, ceiling, centerZ + radius);
        if (areaManager.saveArea(areaName, pos1, pos2)) {
            getLogger().info("已自动创建默认区域 " + areaName + "（" + (radius * 2) + "×" + (radius * 2)
                    + "，中心 " + spawn.getBlockX() + ", " + spawn.getBlockY() + ", " + spawn.getBlockZ() + "）");
        }
    }

    /**
     * 由 AuroraPlus 在主类 onEnable 中调用（旧版的 onEnable）。
     */
    public void enable() {
        if (enabled) {
            return;
        }
        instance = this;
        
        checkSpearRushSupport();
        
        try {
            configManager = new ConfigManager(this);
            loadMapWorld();
            economyManager = new EconomyManager(this);
            areaManager = new AreaManager(this);
            setupDefaultArea();
            selectionManager = new SelectionManager(this);
            teamManager = new TeamManager(this);
            itemManager = new ItemManager(this);
            playerManager = new PlayerManager(this);
            gameManager = new GameManager(this);
            actionBarManager = new ActionBarManager(this);
            
            try {
                languageManager = new LanguageManager(this);
            } catch (NoClassDefFoundError | Exception e) {
                getLogger().warning("无法初始化 LanguageManager: " + e.getMessage());
                getLogger().warning("语言功能将不可用，但插件会继续运行");
                languageManager = null;
            }
            
            itemSpawnManager = new ItemSpawnManager(this);
            secondChanceListener = new SecondChanceListener(this);
            darkEffectManager = new DarkEffectManager(this);
            heartbeatManager = new HeartbeatManager(this);
            divineGuardianManager = new DivineGuardianManager(this);
            ghostParticleManager = new GhostParticleManager(this);
            saturationManager = new SaturationManager(this);
        } catch (Exception e) {
            getLogger().severe("初始化管理器时发生错误: " + e.getMessage());
            e.printStackTrace();
            gameManager = null;
            return;
        }
        
        try {
            enabled = true;
            if (languageManager != null) {
                languageManager.reload();
            }
            
            divineGuardianManager.loadConfig();
            ghostParticleManager.loadConfig();
            darkEffectManager.loadConfig();
            
            getLogger().info("==========================================");
            
            PluginCommand gostCmd = core.getCommand("gost");
            PluginCommand adminCmd = core.getCommand("gostadmin");
            if (gostCmd != null) {
                GostCommand gostExecutor = new GostCommand(this);
                gostCmd.setExecutor(gostExecutor);
                gostCmd.setTabCompleter(gostExecutor);
            } else {
                getLogger().warning("plugin.yml 缺少 gost 命令声明，玩家命令不可用。");
            }
            if (adminCmd != null) {
                GostAdminCommand adminExecutor = new GostAdminCommand(this);
                adminCmd.setExecutor(adminExecutor);
                adminCmd.setTabCompleter(adminExecutor);
            } else {
                getLogger().warning("plugin.yml 缺少 gostadmin 命令声明，管理命令不可用。");
            }
            
            getServer().getPluginManager().registerEvents(new PlayerListener(this), core);
            getServer().getPluginManager().registerEvents(new GameListener(this), core);
            getServer().getPluginManager().registerEvents(new InfectionListener(this), core);
            getServer().getPluginManager().registerEvents(new ItemListener(this), core);
            getServer().getPluginManager().registerEvents(new SelectionListener(this), core);
            getServer().getPluginManager().registerEvents(secondChanceListener, core);
            getServer().getPluginManager().registerEvents(new HolyRedemptionListener(this), core);
            getServer().getPluginManager().registerEvents(new DemonHunterPhaseListener(this), core);
            getServer().getPluginManager().registerEvents(gameManager, core);
            getServer().getPluginManager().registerEvents(saturationManager, core);
            
            getLogger().info("==========================================");
            getLogger().info("作者: 猫猫虫出动");
            getLogger().info("主页: https://space.bilibili.com/3707048686520967");
            getLogger().info("==========================================");
            
            Bukkit.getScheduler().runTaskLater(core, () -> {
                configManager.printMigrationReport();
            }, 20L);
        } catch (Exception e) {
            getLogger().severe("注册命令和监听器时发生错误: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * 由 AuroraPlus 在 onDisable 中调用（旧版的 onDisable）。
     */
    public void disable() {
        if (!enabled) {
            return;
        }
        enabled = false;
        if (gameManager != null && gameManager.isGameRunning()) {
            gameManager.forceStopGame();
        }
        if (teamManager != null) {
            teamManager.cleanup();
        }
        if (divineGuardianManager != null) {
            divineGuardianManager.cleanup();
        }
        if (ghostParticleManager != null) {
            ghostParticleManager.cleanup();
        }
        if (saturationManager != null) {
            saturationManager.shutdown();
        }
        getLogger().info("Gost 模块已停止。");
    }
    
    public static Gost getInstance() {
        return instance;
    }
    
    public ConfigManager getConfigManager() { return configManager; }
    public GameManager getGameManager() { return gameManager; }
    public PlayerManager getPlayerManager() { return playerManager; }
    public ItemManager getItemManager() { return itemManager; }
    public TeamManager getTeamManager() { return teamManager; }
    public AreaManager getAreaManager() { return areaManager; }
    public SelectionManager getSelectionManager() { return selectionManager; }
    public EconomyManager getEconomyManager() { return economyManager; }
    public ActionBarManager getActionBarManager() { return actionBarManager; }
    public LanguageManager getLanguageManager() {
        if (languageManager == null) {
            languageManager = new LanguageManager(this);
        }
        return languageManager;
    }
    public ItemSpawnManager getItemSpawnManager() { return itemSpawnManager; }
    public SecondChanceListener getSecondChanceListener() { return secondChanceListener; }
    public DarkEffectManager getDarkEffectManager() { return darkEffectManager; }
    public HeartbeatManager getHeartbeatManager() { return heartbeatManager; }
    public DivineGuardianManager getDivineGuardianManager() { return divineGuardianManager; }
    public GhostParticleManager getGhostParticleManager() { return ghostParticleManager; }
    public SaturationManager getSaturationManager() { return saturationManager; }
    
    public boolean isSpearRushEnabled() {
        return spearRushEnabled;
    }
    
    private void checkSpearRushSupport() {
        String version = Bukkit.getBukkitVersion();
        getLogger().info("检测到服务器版本: " + version);
        try {
            String verNum = version.split("-")[0];
            String[] parts = verNum.split("\\.");
            int major = Integer.parseInt(parts[0]);
            int minor = Integer.parseInt(parts[1]);
            int patch = (parts.length > 2) ? Integer.parseInt(parts[2]) : 0;
            if (major > 1 || (major == 1 && minor > 21) || (major == 1 && minor == 21 && patch >= 4)) {
                // ≥1.21.4：矛（GOLDEN_SPEAR）存在，使用矛外观
                spearRushEnabled = true;
                getLogger().info("✓ 冲刺矛功能已启用（服务器版本 ≥ 1.21.4，使用长矛外观）");
            } else {
                // <1.21.4：矛不存在，使用三叉戟外观（TRIDENT），功能不变
                spearRushEnabled = true;
                getLogger().info("✓ 冲刺矛功能已启用（服务器版本 < 1.21.4，使用三叉戟外观）");
            }
        } catch (Exception e) {
            spearRushEnabled = false;
            getLogger().warning("无法解析服务器版本，冲刺矛功能已禁用: " + e.getMessage());
        }
    }
}
