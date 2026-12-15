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
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.logging.Logger;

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
        File dir = new File(Bukkit.getWorldContainer(), worldName);
        if (!dir.isDirectory()) {
            getLogger().warning("地图世界目录不存在: " + dir.getAbsolutePath() + "，跳过自动挂载（可用 /gostadmin 手动圈区域）。");
            return;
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
        int minY = Math.max(Compat.minHeight(world), -64);
        int maxY = Math.min(Compat.maxHeight(world) - 1, spawn.getBlockY() + 32);
        Location pos1 = new Location(world, spawn.getX() - radius, minY, spawn.getZ() - radius);
        Location pos2 = new Location(world, spawn.getX() + radius, maxY, spawn.getZ() + radius);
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
