package com.aurora.studio.plus;

import com.aurora.studio.plus.command.MarketCommand;
import com.aurora.studio.plus.config.ConfigManager;
import com.aurora.studio.plus.config.MessageManager;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyFactory;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.economy.EconomyRegistry;
import com.aurora.studio.plus.gui.GuiManager;
import com.aurora.studio.plus.service.RecordService;
import com.aurora.studio.plus.service.SignShopService;
import com.aurora.studio.plus.service.StockService;
import com.aurora.studio.plus.task.StockTask;
import com.aurora.studio.plus.finance.FinanceService;
import com.aurora.studio.plus.finance.GambleService;
import com.aurora.studio.plus.finance.LotteryService;
import com.aurora.studio.plus.finance.FinanceGui;
import com.aurora.studio.plus.task.FinanceTask;
import com.aurora.studio.plus.listener.SignShopListener;
import com.aurora.studio.plus.listener.PlayerListener;
import com.aurora.studio.plus.service.MarketService;
import com.aurora.studio.plus.task.ExpiryTask;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * AuroraMarket - 极光全球市场
 *
 * 一个完全独立编写的玩家交易市场插件：上架、浏览、搜索、购买、邮箱、
 * 统计、税率、过期回收与多数据库支持。代码不依赖任何第三方市场插件。
 */
public final class AuroraPlusPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private MessageManager messageManager;
    private com.aurora.studio.plus.util.FeatureFlags features;
    private com.aurora.studio.plus.util.AuroraUtils auroraUtils;
    private SqlDatabase database;
    private com.aurora.studio.plus.feature.Auxiliary auxiliary;
    private com.aurora.studio.plus.feature.OpsTools opsTools;
    private com.aurora.studio.plus.feature.PlayerExtras playerExtras;
    private com.aurora.studio.plus.feature.Achievements achievements;
    private com.aurora.studio.plus.stock.StockOrders stockOrders;
    private com.aurora.studio.plus.economy.Treasury treasury;
    private EconomyRegistry economies;
    private MarketService marketService;
    private RecordService recordService;
    private SignShopService signShopService;
    private StockService stockService;
    private StockTask stockTask;
    private FinanceService financeService;
    private GambleService gambleService;
    private LotteryService lotteryService;
    private FinanceGui financeGui;
    private FinanceTask financeTask;
    private GuiManager guiManager;
    private com.aurora.studio.plus.mail.MailGui mailGui;
    private com.aurora.studio.plus.menu.MenuGui menuGui;
    private com.aurora.studio.plus.minigame.BedwarsShop bedwarsShop;
    private com.aurora.studio.plus.feature.AdminTools adminTools;
    private com.aurora.studio.plus.feature.Daily daily;
    private com.aurora.studio.plus.feature.QuickSell quickSell;
    private com.aurora.studio.plus.feature.ExtraGui extraGui;
    private com.aurora.studio.plus.feature.BanSystem banSystem;
    private com.aurora.studio.plus.feature.Jail jail;
    private com.aurora.studio.plus.feature.ItemTools itemTools;
    private com.aurora.studio.plus.feature.MiscTools miscTools;
    private com.aurora.studio.plus.feature.MoreTools moreTools;
    private com.aurora.studio.plus.feature.QolCommands qolCommands;
    private com.aurora.studio.plus.residence.ResService resService;
    private com.aurora.studio.plus.residence.ResGui resGui;
    private com.aurora.studio.plus.feature.ExtraListen extraListen;
    private com.aurora.studio.plus.feature.ExtraCmds extraCmds;
    private com.aurora.studio.plus.feature.WorldTools worldTools;
    private com.aurora.studio.plus.feature.PlayerUtils playerUtils;
    private com.aurora.studio.plus.feature.AdminPlus adminPlus;
    private com.aurora.studio.plus.feature.EconomyPlus economyPlus;
    private com.aurora.studio.plus.feature.FunPlus funPlus;
    private com.aurora.studio.plus.shop.ShopGui shopGui;
    private com.aurora.studio.plus.feature.Auth auth;
    private com.aurora.studio.plus.feature.ChestLock chestLock;
    private com.aurora.studio.plus.feature.DoorLock doorLock;
    private com.aurora.studio.plus.feature.MailAdmin mailAdmin;
    private com.aurora.studio.plus.menu.PlayerPanel playerPanel;
    private com.aurora.studio.plus.feature.WorldAdmin worldAdmin;
    private com.aurora.studio.plus.feature.WhitelistGui whitelistGui;
    private com.aurora.studio.plus.feature.AutoRestart autoRestart;
    private com.aurora.studio.plus.gost.Gost gost;
    private com.aurora.studio.plus.web.WebServer webServer;
    private com.aurora.studio.plus.minigame.MinigameManager minigames;
    private com.aurora.studio.plus.minigame.MinigameGui minigameGui;
    private ExpiryTask expiryTask;
    private Object uiBridge;
    private java.lang.reflect.Method uiBridgeId;
    private java.lang.reflect.Method uiBridgeOpenMain;
    private java.lang.reflect.Method uiBridgeOpenFinance;
    private java.lang.reflect.Method uiBridgeRenderChest;
    private java.lang.reflect.Method uiBridgeClosePage;
    private com.aurora.studio.plus.data.SocialStore socialStore;
    private com.aurora.studio.plus.util.Msg msg;
    private com.aurora.studio.plus.util.PromptManager prompts;
    private com.aurora.studio.plus.social.FriendService friendService;
    private com.aurora.studio.plus.party.PartyService partyService;
    private com.aurora.studio.plus.claim.ClaimService claimService;
    private com.aurora.studio.plus.teleport.HomeService homeService;
    private com.aurora.studio.plus.teleport.TeleportService teleportService;
    private com.aurora.studio.plus.social.FriendGui friendGui;
    private com.aurora.studio.plus.party.PartyGui partyGui;
    private com.aurora.studio.plus.claim.ClaimGui claimGui;
    private com.aurora.studio.plus.task.SocialTask socialTask;
    private com.aurora.studio.plus.social.ChatService chatService;

    @Override
    public void onEnable() {
        long start = System.currentTimeMillis();

        migrateOldData();
        saveDefaultConfig();
        if (!new java.io.File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }

        this.configManager = new ConfigManager(this);
        this.messageManager = new MessageManager(this);
        this.features = new com.aurora.studio.plus.util.FeatureFlags(this);
        this.auroraUtils = new com.aurora.studio.plus.util.AuroraUtils(this);

        this.database = new SqlDatabase(this);
        try {
            this.database.connect();
        } catch (Exception ex) {
            getLogger().severe("数据库初始化失败，插件将被禁用：" + ex.getMessage());
            ex.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.economies = EconomyFactory.create(this);
        if (this.economies == null) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        StringBuilder currencyList = new StringBuilder();
        for (com.aurora.studio.plus.model.MoneyCurrency currency : economies.enabled()) {
            if (currencyList.length() > 0) {
                currencyList.append(", ");
            }
            currencyList.append(currency.id());
        }
        getLogger().info("可用货币：" + currencyList + "，默认：" + economies.defaultCurrency().id());

        this.treasury = new com.aurora.studio.plus.economy.Treasury(this);
        this.marketService = new MarketService(this);
        this.recordService = new RecordService(this);
        this.signShopService = new SignShopService(this);
        this.stockService = new StockService(this);
        this.stockService.seedDefaults();
        this.financeService = new FinanceService(this);
        this.gambleService = new GambleService(this);
        this.lotteryService = new LotteryService(this);
        this.lotteryService.ensureRound();
        if (this.features.signShop()) { getServer().getPluginManager().registerEvents(new SignShopListener(this, this.signShopService), this); }
        registerPlaceholders();
        this.guiManager = new GuiManager(this);
        this.financeGui = new FinanceGui(this);

        PluginCommand command = getCommand("market");
        if (command != null) {
            MarketCommand executor = new MarketCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("无法注册 /market 命令，请检查 plugin.yml 是否完整。");
        }

        this.socialStore = new com.aurora.studio.plus.data.SocialStore(this);
        this.msg = new com.aurora.studio.plus.util.Msg(this);
        this.prompts = new com.aurora.studio.plus.util.PromptManager(this);
        this.chatService = new com.aurora.studio.plus.social.ChatService(this);
        this.friendService = new com.aurora.studio.plus.social.FriendService(this);
        this.partyService = new com.aurora.studio.plus.party.PartyService(this);
        this.claimService = new com.aurora.studio.plus.claim.ClaimService(this);
        this.homeService = new com.aurora.studio.plus.teleport.HomeService(this);
        this.teleportService = new com.aurora.studio.plus.teleport.TeleportService(this);
        this.friendGui = new com.aurora.studio.plus.social.FriendGui(this);
        this.partyGui = new com.aurora.studio.plus.party.PartyGui(this);
        this.claimGui = new com.aurora.studio.plus.claim.ClaimGui(this);
        this.mailGui = new com.aurora.studio.plus.mail.MailGui(this);
        this.menuGui = new com.aurora.studio.plus.menu.MenuGui(this);
        this.adminTools = new com.aurora.studio.plus.feature.AdminTools(this);
        this.daily = new com.aurora.studio.plus.feature.Daily(this);
        this.quickSell = new com.aurora.studio.plus.feature.QuickSell(this);
        if (this.features.adminTools()) {
            getServer().getPluginManager().registerEvents(this.adminTools, this);
            for (String tool : new String[]{"mute", "unmute", "mutes", "kick", "warn", "warnings",
                    "clearwarnings", "clearchat", "broadcast", "history", "sudo", "tphere",
                    "helpop", "clearlag", "aptps", "rules"}) {
                bind(tool, this.adminTools);
            }
        }
        if (this.features.daily()) {
            bind("daily", this.daily);
        }
        this.banSystem = new com.aurora.studio.plus.feature.BanSystem(this);
        this.jail = new com.aurora.studio.plus.feature.Jail(this);
        this.itemTools = new com.aurora.studio.plus.feature.ItemTools(this);
        this.miscTools = new com.aurora.studio.plus.feature.MiscTools(this);
        this.shopGui = new com.aurora.studio.plus.shop.ShopGui(this);
        if (this.features.ban()) {
            getServer().getPluginManager().registerEvents(this.banSystem, this);
            for (String banCommand : new String[]{"ban", "tempban", "unban", "banlist"}) {
                bind(banCommand, this.banSystem);
            }
        }
        if (this.features.jail()) {
            getServer().getPluginManager().registerEvents(this.jail, this);
            this.jail.start();
            for (String jailCommand : new String[]{"setjail", "jail", "unjail", "jails"}) {
                bind(jailCommand, this.jail);
            }
        }
        if (this.features.shop()) {
            getServer().getPluginManager().registerEvents(this.shopGui, this);
            bind("shop", new com.aurora.studio.plus.shop.ShopCommand(this));
        }
        if (this.features.itemTools()) {
            getServer().getPluginManager().registerEvents(this.miscTools, this);
            for (String itemCommand : new String[]{"itemname", "itemlore", "glow", "unbreakable", "condense"}) {
                bind(itemCommand, this.itemTools);
            }
            bind("realname", this.miscTools);
            bind("seat", this.miscTools);
            bind("gm", this.miscTools);
        }
        this.extraGui = new com.aurora.studio.plus.feature.ExtraGui(this);
        getServer().getPluginManager().registerEvents(this.extraGui, this);
        this.moreTools = new com.aurora.studio.plus.feature.MoreTools(this);
        getServer().getPluginManager().registerEvents(this.moreTools, this);
        for (String moreToolCommand : new String[]{"top", "jumpto", "lay", "crawl", "ride", "ext",
                "butcher", "stack", "spawner", "lightning", "enchant", "head", "stats", "compass",
                "motd", "worldborder", "banip", "suicide", "toolbox"}) {
            bind(moreToolCommand, this.moreTools);
        }
        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.feature.QolListener(this), this);
        this.qolCommands = new com.aurora.studio.plus.feature.QolCommands(this);
        getServer().getPluginManager().registerEvents(this.qolCommands, this);
        for (String qolCommand : new String[]{"elevator", "info", "status", "ptop", "top10", "tags",
                "mytag", "profile", "whois", "entitycount", "chunks", "pregen", "snapshot", "pbackup",
                "fixlight", "dance", "wave", "clap", "bow", "firework", "collide", "trail", "backpack",
                "grindstone", "stonecutter", "loom", "smithing", "cartography", "enchanttable", "beacon",
                "milk", "walkspeed", "sort", "nearby"}) {
            bind(qolCommand, this.qolCommands);
        }
        this.resService = new com.aurora.studio.plus.residence.ResService(this);
        this.resGui = new com.aurora.studio.plus.residence.ResGui(this);
        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.residence.ResListener(this), this);
        getServer().getPluginManager().registerEvents(this.resGui, this);
        bind("res", new com.aurora.studio.plus.residence.ResCommand(this));
        this.extraListen = new com.aurora.studio.plus.feature.ExtraListen(this);
        getServer().getPluginManager().registerEvents(this.extraListen, this);
        this.extraCmds = new com.aurora.studio.plus.feature.ExtraCmds(this, this.extraListen);
        for (String extraCommand : new String[]{"autorespawn", "coords", "hud", "durability", "potionhud",
                "backtod", "equip", "fastfood", "hungerlock", "vein", "torch", "fill2", "walls", "sphere",
                "path", "copy", "undo", "mirror", "rotate", "freeze", "spectate", "logs", "iptop",
                "playercount", "trade"}) {
            bind(extraCommand, this.extraCmds);
        }
        this.worldTools = new com.aurora.studio.plus.feature.WorldTools(this);
        for (String worldCommand : new String[]{"sun", "rain", "storm", "day", "night", "locktime",
                "lockweather", "worldinfo", "worldcreate", "worlddel", "worldgoto", "worldspawnset",
                "worlddiff", "worldseed", "chunkinfo", "blockinfo", "biome", "lightlevel", "slimechunk",
                "structures"}) {
            bind(worldCommand, this.worldTools);
        }
        this.playerUtils = new com.aurora.studio.plus.feature.PlayerUtils(this);
        for (String utilCommand : new String[]{"sharecoords", "distance", "timer", "note", "todo", "calc",
                "roll", "choose", "uuid", "latency", "serverinfo", "tpslog", "mem", "uptime", "itemdb",
                "recipe", "potioninfo", "enchantinfo", "book", "sign", "hotbar"}) {
            bind(utilCommand, this.playerUtils);
        }
        this.adminPlus = new com.aurora.studio.plus.feature.AdminPlus(this);
        getServer().getPluginManager().registerEvents(this.adminPlus, this);
        for (String adminCommand : new String[]{"inspect", "staffchat", "adminmode", "lockdown",
                "playernote", "althistory", "altcheck", "chatlog", "cmdlog", "lagcheck", "chunkclear",
                "forceunload", "xraycheck", "vanishlist", "freezeall", "backupworld", "setspawnall",
                "healall", "feedall"}) {
            bind(adminCommand, this.adminPlus);
        }
        this.economyPlus = new com.aurora.studio.plus.feature.EconomyPlus(this);
        for (String ecoCommand : new String[]{"quest", "level", "slot", "blackjack", "coinflip", "duel",
                "team", "marriage", "voucher", "tax", "salary", "ticket", "pricecheck", "networth",
                "income", "expense", "budget", "loan", "interest", "invest"}) {
            bind(ecoCommand, this.economyPlus);
        }
        this.funPlus = new com.aurora.studio.plus.feature.FunPlus(this);
        getServer().getPluginManager().registerEvents(this.funPlus, this);
        for (String funCommand : new String[]{"mount", "pet", "bubble", "wings", "particle", "emoji",
                "namecolor", "chatcolor", "prefix", "suffix", "hologram", "npc", "statue", "paint",
                "blueprint", "schematic", "buildcopy", "music", "joke", "riddle"}) {
            bind(funCommand, this.funPlus);
        }
        if (this.features.quickSell()) {
            bind("worth", (org.bukkit.command.CommandExecutor) (worthSender, worthCommand, worthLabel, worthArgs) -> {
                if (!(worthSender instanceof org.bukkit.entity.Player worthPlayer)) {
                    worthSender.sendMessage("§c只有玩家可以打开界面。");
                    return true;
                }
                this.extraGui.openWorth(worthPlayer, 0);
                return true;
            });
            bind("sell", this.quickSell);
        }
        if (this.features.auth()) {
            this.auth = new com.aurora.studio.plus.feature.Auth(this);
            this.auth.start();
            getServer().getPluginManager().registerEvents(this.auth, this);
            for (String authCommand : new String[]{"register", "login", "changepassword", "logout",
                    "authinfo", "resetpassword"}) {
                bind(authCommand, this.auth);
            }
        } else {
            hint("auth", "register", "login", "changepassword", "logout", "authinfo", "resetpassword");
        }
        if (this.features.lock()) {
            this.chestLock = new com.aurora.studio.plus.feature.ChestLock(this);
            getServer().getPluginManager().registerEvents(this.chestLock, this);
            for (String lockCommand : new String[]{"lock", "unlock", "locklist"}) {
                bind(lockCommand, this.chestLock);
            }
        } else {
            hint("lock", "lock", "unlock", "locklist");
        }
        if (this.features.lock()) {
            this.doorLock = new com.aurora.studio.plus.feature.DoorLock(this);
            getServer().getPluginManager().registerEvents(this.doorLock, this);
            bind("doorlock", this.doorLock);
        } else {
            hint("doorlock", "doorlock");
        }
        if (this.features.mailbox()) {
            this.mailAdmin = new com.aurora.studio.plus.feature.MailAdmin(this);
            getServer().getPluginManager().registerEvents(this.mailAdmin, this);
            for (String mailCmd : new String[]{"mailgive", "mailnewbie"}) {
                bind(mailCmd, this.mailAdmin);
            }
        } else {
            hint("mailgive", "mailgive", "mailnewbie");
        }
        if (this.features.playerPanel()) {
            this.playerPanel = new com.aurora.studio.plus.menu.PlayerPanel(this);
            getServer().getPluginManager().registerEvents(this.playerPanel, this);
            bind("players", (org.bukkit.command.CommandExecutor) (panelSender, panelCommand, panelLabel, panelArgs) -> {
                if (!(panelSender instanceof org.bukkit.entity.Player panelPlayer)) {
                    panelSender.sendMessage("§c只有玩家可以打开界面。");
                    return true;
                }
                this.playerPanel.open(panelPlayer, 0);
                return true;
            });
        } else {
            hint("player-panel", "players");
        }
        if (this.features.worlds()) {
            this.worldAdmin = new com.aurora.studio.plus.feature.WorldAdmin(this);
            getServer().getPluginManager().registerEvents(this.worldAdmin, this);
            bind("world", this.worldAdmin);
        } else {
            hint("worlds", "world");
        }
        if (this.features.whitelist()) {
            this.whitelistGui = new com.aurora.studio.plus.feature.WhitelistGui(this);
            getServer().getPluginManager().registerEvents(this.whitelistGui, this);
            bind("wl", this.whitelistGui);
        } else {
            hint("whitelist", "wl");
        }
        if (this.features.minigames()) {
            this.minigames = new com.aurora.studio.plus.minigame.MinigameManager(this);
            this.minigameGui = new com.aurora.studio.plus.minigame.MinigameGui(this);
            getServer().getPluginManager().registerEvents(this.minigames, this);
            getServer().getPluginManager().registerEvents(this.minigameGui, this);
            this.minigames.start();
            bind("mg", new com.aurora.studio.plus.minigame.MinigameCommand(this));
        } else {
            hint("minigames", "mg");
        }
        if (this.features.gost()) {
            this.gost = new com.aurora.studio.plus.gost.Gost(this);
            this.gost.enable();
        } else {
            hint("gost", "gost", "gostadmin");
        }
        if (this.features.autoRestart()) {
            this.autoRestart = new com.aurora.studio.plus.feature.AutoRestart(this);
            getServer().getPluginManager().registerEvents(this.autoRestart, this);
            this.autoRestart.start();
            bind("autorestart", this.autoRestart);
        } else {
            hint("auto-restart", "autorestart");
        }

        getServer().getPluginManager().registerEvents(this.prompts, this);
        if (this.features.friend()) { getServer().getPluginManager().registerEvents(this.friendGui, this); }
        if (this.features.party()) { getServer().getPluginManager().registerEvents(this.partyGui, this); }
        if (this.features.claim()) { getServer().getPluginManager().registerEvents(this.claimGui, this); }
        if (this.features.claim()) { getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.claim.ClaimListener(this), this); }
        if (this.features.teleport()) { getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.teleport.TeleportListener(this), this); }

        getServer().getPluginManager().registerEvents(this.guiManager, this);
        getServer().getPluginManager().registerEvents(this.mailGui, this);
        getServer().getPluginManager().registerEvents(this.menuGui, this);
        this.bedwarsShop = new com.aurora.studio.plus.minigame.BedwarsShop(this);
        getServer().getPluginManager().registerEvents(this.bedwarsShop, this);
        com.aurora.studio.plus.util.ChatTools.init(this);
        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.util.ChatTools(), this);
        getServer().getPluginManager().registerEvents(this.financeGui, this);
        bind("friend", new com.aurora.studio.plus.social.FriendCommand(this));
        bind("party", new com.aurora.studio.plus.party.PartyCommand(this));
        bind("claim", new com.aurora.studio.plus.claim.ClaimCommand(this));
        bind("money", new com.aurora.studio.plus.command.MoneyCommand(this));
        bind("pay", new com.aurora.studio.plus.command.MoneyCommand(this));
        bind("msg", new com.aurora.studio.plus.social.ChatCommand(this, false));
        bind("reply", new com.aurora.studio.plus.social.ChatCommand(this, true));
        bind("sethome", new com.aurora.studio.plus.teleport.HomeCommand(this, "sethome"));
        bind("home", new com.aurora.studio.plus.teleport.HomeCommand(this, "home"));
        bind("delhome", new com.aurora.studio.plus.teleport.HomeCommand(this, "delhome"));
        bind("homes", new com.aurora.studio.plus.teleport.HomeCommand(this, "homes"));
        bind("tpa", new com.aurora.studio.plus.teleport.TeleportCommand(this, "tpa"));
        bind("tpahere", new com.aurora.studio.plus.teleport.TeleportCommand(this, "tpahere"));
        bind("tpaccept", new com.aurora.studio.plus.teleport.TeleportCommand(this, "tpaccept"));
        bind("tpdeny", new com.aurora.studio.plus.teleport.TeleportCommand(this, "tpdeny"));

        if (this.features.auxiliary()) {
            this.auxiliary = new com.aurora.studio.plus.feature.Auxiliary(this);
            this.auxiliary.start();
            bind("kit", this.auxiliary);
        } else {
            hint("auxiliary", "kit");
        }
        if (this.features.ops()) {
            this.opsTools = new com.aurora.studio.plus.feature.OpsTools(this);
            this.opsTools.start();
            bind("maintenance", this.opsTools);
            bind("backup", this.opsTools);
            bind("report", this.opsTools);
            bind("reports", this.opsTools);
        } else {
            hint("ops", "maintenance", "backup", "report", "reports");
        }
        com.aurora.studio.plus.command.ApCommand apCommand = new com.aurora.studio.plus.command.ApCommand(this);
        bind("ap", apCommand);
        bind("treasury", this.treasury);
        if (this.features.guild()) {
            bind("guild", new com.aurora.studio.plus.guild.Guild(this));
        } else {
            hint("guild", "guild");
        }
        if (this.features.achievements()) {
            this.achievements = new com.aurora.studio.plus.feature.Achievements(this);
            this.achievements.start();
            bind("achievements", this.achievements);
            bind("menu", (org.bukkit.command.CommandExecutor) (menuSender, menuCommand, menuLabel, menuArgs) -> {
                if (!(menuSender instanceof org.bukkit.entity.Player menuPlayer)) {
                    menuSender.sendMessage("§c只有玩家可以打开界面。");
                    return true;
                }
                menuGui().openHub(menuPlayer);
                return true;
            });
        } else {
            hint("achievements", "achievements", "menu");
        }
        if (this.features.playerExtras()) {
            com.aurora.studio.plus.feature.PlayerExtras.init(this);
            this.playerExtras = new com.aurora.studio.plus.feature.PlayerExtras(this);
            for (String extra : new String[]{"rtp", "nick", "ptime", "pweather", "tptoggle", "jump"}) {
                bind(extra, this.playerExtras);
            }
        } else {
            hint("player-extras", "rtp", "nick", "ptime", "pweather", "tptoggle", "jump");
        }
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.util.ChatTools(), this);
        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.util.DeathPoint(), this);
        for (String util : new String[]{"spawn","setspawn","back","sethome","home","delhome","homes","tpa","tpaccept","tpdeny","trash","hat","heal","feed","fly","vanish","near","ping","workbench","enderchest","anvil","invsee","more","repair","repairall","skull","who","list","seen","playtime","staff","tppos","tpall","tpahere","god","speed","afk","ignore","socialspy","baltop","eco","mail","warp","setwarp","delwarp","warps","eclog"}) {
            PluginCommand utilCommand = getCommand(util);
            if (utilCommand != null) {
                utilCommand.setExecutor(this.auroraUtils);
            }
        }
        bind("homes", (org.bukkit.command.CommandExecutor) (homesSender, homesCommand, homesLabel, homesArgs) -> {
            if (!(homesSender instanceof org.bukkit.entity.Player homesPlayer)) {
                homesSender.sendMessage("§c只有玩家可以打开界面。");
                return true;
            }
            this.extraGui.openHomes(homesPlayer, 0);
            return true;
        });

        // /stock /bank /auction 直达界面
        bind("stock", (org.bukkit.command.CommandExecutor) (stockSender, stockCommand, stockLabel, stockArgs) -> {
            if (!(stockSender instanceof org.bukkit.entity.Player stockPlayer)) {
                stockSender.sendMessage("§c只有玩家可以打开界面。");
                return true;
            }
            this.gui().openStocks(stockPlayer, 0);
            return true;
        });
        bind("bank", (org.bukkit.command.CommandExecutor) (bankSender, bankCommand, bankLabel, bankArgs) -> {
            if (!(bankSender instanceof org.bukkit.entity.Player bankPlayer)) {
                bankSender.sendMessage("§c只有玩家可以打开界面。");
                return true;
            }
            this.financeGui.openNamed(bankPlayer, "bank");
            return true;
        });
        bind("auction", (org.bukkit.command.CommandExecutor) (auctionSender, auctionCommand, auctionLabel, auctionArgs) -> {
            if (!(auctionSender instanceof org.bukkit.entity.Player auctionPlayer)) {
                auctionSender.sendMessage("§c只有玩家可以打开界面。");
                return true;
            }
            this.gui().openAuction(auctionPlayer, 0);
            return true;
        });

        getServer().getPluginManager().registerEvents(new com.aurora.studio.plus.listener.UiBridgeListener(this), this);
        getServer().getPluginManager().registerEvents(
                new com.aurora.studio.plus.listener.GuiNavListener(this), this);
        refreshUiBridge();

        this.expiryTask = new ExpiryTask(this);
        this.expiryTask.start();
        if (configs().stockEnabled()) {
            this.stockTask = new StockTask(this);
            this.stockTask.start();
        }
        if (configs().financeEnabled()) {
            this.financeTask = new FinanceTask(this);
            this.financeTask.start();
        }
        this.socialTask = new com.aurora.studio.plus.task.SocialTask(this);
        this.socialTask.start();
        if (this.features.stock()) {
            this.stockOrders = new com.aurora.studio.plus.stock.StockOrders(this);
            this.stockOrders.start();
            bind("limit", this.stockOrders);
        } else {
            hint("stock", "limit");
        }

        this.webServer = new com.aurora.studio.plus.web.WebServer(this);
        this.webServer.start();
        bind("web", new com.aurora.studio.plus.web.WebCommand(this));

        getLogger().info("AuroraPlus 已启用，耗时 " + (System.currentTimeMillis() - start) + " ms。");
    }

    @Override
    public void onDisable() {
        if (expiryTask != null) {
            expiryTask.stop();
        }
        if (stockTask != null) {
            stockTask.stop();
        }
        if (financeTask != null) {
            financeTask.stop();
        }
        if (socialTask != null) {
            socialTask.stop();
        }
        if (auxiliary != null) {
            auxiliary.stop();
        }
        if (opsTools != null) {
            opsTools.stop();
        }
        if (jail != null) {
            jail.stop();
        }
        if (auth != null) {
            auth.stop();
        }
        if (autoRestart != null) {
            autoRestart.stop();
        }
        if (gost != null) {
            gost.disable();
        }
        if (minigames != null) {
            minigames.stop();
        }
        if (achievements != null) {
            achievements.stop();
        }
        if (stockOrders != null) {
            stockOrders.stop();
        }
        if (guiManager != null) {
            guiManager.closeAll();
        }
        if (financeGui != null) {
            financeGui.closeAll();
        }
        if (webServer != null) {
            webServer.stop();
        }
        if (database != null) {
            database.close();
        }
        getLogger().info("AuroraPlus 已卸载。");
    }

    /** 重新载入配置文件与消息文件。 */
    public void reloadAll() {
        configManager.reload();
        messageManager.reload();
        if (stockTask != null) {
            stockTask.stop();
            stockTask = null;
        }
        if (configManager.stockEnabled()) {
            stockService.seedDefaults();
            stockTask = new StockTask(this);
            stockTask.start();
        }
        if (financeTask != null) {
            financeTask.stop();
            financeTask = null;
        }
        if (configManager.financeEnabled()) {
            lotteryService.ensureRound();
            financeTask = new FinanceTask(this);
            financeTask.start();
        }
        if (claimService != null) {
            claimService.reload();
        }
        refreshUiBridge();
    }

    /** 刷新外部界面插件（AuroraPlusUI 等）注册的 UI 桥。 */
    public void refreshUiBridge() {
        Object provider = null;
        Class<?> providerClass = null;
        for (Class<?> serviceClass : getServer().getServicesManager().getKnownServices()) {
            if (!"com.aurora.studio.plus.api.AuroraPlusUiBridge".equals(serviceClass.getName())) {
                continue;
            }
            Object candidate = getServer().getServicesManager().load((Class) serviceClass);
            if (candidate != null) {
                provider = candidate;
                providerClass = serviceClass;
                break;
            }
        }

        if (provider == null) {
            if (this.uiBridge != null) {
                this.uiBridge = null;
                this.uiBridgeId = null;
                this.uiBridgeOpenMain = null;
                this.uiBridgeOpenFinance = null;
                this.uiBridgeRenderChest = null;
                this.uiBridgeClosePage = null;
                getLogger().info("外部界面插件已卸载，恢复内置箱子界面。");
            }
            return;
        }

        try {
            java.lang.reflect.Method id = providerClass.getMethod("id");
            java.lang.reflect.Method openMain = providerClass.getMethod("openMain", org.bukkit.entity.Player.class);
            java.lang.reflect.Method openFinance = providerClass.getMethod("openFinance", org.bukkit.entity.Player.class);
            this.uiBridge = provider;
            this.uiBridgeId = id;
            this.uiBridgeOpenMain = openMain;
            this.uiBridgeOpenFinance = openFinance;
            try {
                this.uiBridgeRenderChest = providerClass.getMethod("renderChest",
                        org.bukkit.entity.Player.class, String.class, org.bukkit.inventory.Inventory.class);
                this.uiBridgeClosePage = providerClass.getMethod("closePage", org.bukkit.entity.Player.class);
            } catch (NoSuchMethodException ignored) {
                this.uiBridgeRenderChest = null;
                this.uiBridgeClosePage = null;
            }
            getLogger().info("已接入外部界面插件：" + id.invoke(provider) + "（主菜单/金融中心将使用自定义界面）");
        } catch (Throwable throwable) {
            this.uiBridge = null;
            this.uiBridgeId = null;
            this.uiBridgeOpenMain = null;
            this.uiBridgeOpenFinance = null;
            getLogger().warning("外部界面插件接口不匹配，继续使用箱子界面：" + throwable.getMessage());
        }
    }

    /** 让外部界面把一页箱子内容画成 3D；没有外部界面或失败时返回 false。 */
    public boolean renderExternalPage(org.bukkit.entity.Player player, String title,
                                      org.bukkit.inventory.Inventory inventory) {
        if (this.uiBridge == null || this.uiBridgeRenderChest == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(this.uiBridgeRenderChest.invoke(this.uiBridge, player, title, inventory));
        } catch (Throwable throwable) {
            Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();
            getLogger().warning("外部界面渲染页面失败，回退箱子界面：" + cause.getMessage());
            return false;
        }
    }

    /** 清理外部界面的 3D 页面实体。 */
    public void closeExternalPage(org.bukkit.entity.Player player) {
        if (this.uiBridge == null || this.uiBridgeClosePage == null) {
            return;
        }
        try {
            this.uiBridgeClosePage.invoke(this.uiBridge, player);
        } catch (Throwable ignored) {
            // 清不掉就等下次渲染覆盖
        }
    }

    /** 尝试用外部界面打开主菜单；没有外部界面或打开失败时返回 false。 */
    public boolean openExternalMain(org.bukkit.entity.Player player) {
        return invokeExternalUi(this.uiBridgeOpenMain, player, "openMain");
    }

    /** 尝试用外部界面打开金融中心；没有外部界面或打开失败时返回 false。 */
    public boolean openExternalFinance(org.bukkit.entity.Player player) {
        return invokeExternalUi(this.uiBridgeOpenFinance, player, "openFinance");
    }

    private boolean invokeExternalUi(java.lang.reflect.Method method, org.bukkit.entity.Player player, String name) {
        if (this.uiBridge == null || method == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(method.invoke(this.uiBridge, player));
        } catch (Throwable throwable) {
            Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();
            getLogger().warning("外部界面 " + name + " 调用失败，回退箱子界面：" + cause.getMessage());
            return false;
        }
    }

    /** 从旧的 AuroraMarket 数据目录搬数据库与配置，避免改名后余额、贷款丢失。 */
    private void migrateOldData() {
        java.io.File old = new java.io.File(getDataFolder().getParentFile(), "AuroraMarket");
        if (!old.isDirectory()) {
            return;
        }
        java.io.File folder = getDataFolder();
        if (!folder.exists() && !folder.mkdirs()) {
            return;
        }
        int copied = 0;
        for (String name : new String[]{"market.db", "market.db-wal", "market.db-shm", "config.yml"}) {
            java.io.File source = new java.io.File(old, name);
            java.io.File target = new java.io.File(folder, name);
            if (!source.exists() || target.exists()) {
                continue;
            }
            try {
                java.nio.file.Files.copy(source.toPath(), target.toPath());
                copied++;
            } catch (java.io.IOException ex) {
                getLogger().warning("迁移旧数据 " + name + " 失败：" + ex.getMessage());
            }
        }
        if (copied > 0) {
            getLogger().info("已从 plugins/AuroraMarket 迁移 " + copied + " 个文件到 plugins/AuroraPlus（数据库/配置）。");
        }
    }

    private void bind(String name, Object executor) {
        org.bukkit.command.PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().warning("plugin.yml 缺少命令 /" + name);
            return;
        }
        command.setExecutor((org.bukkit.command.CommandExecutor) executor);
        if (executor instanceof org.bukkit.command.TabCompleter completer) {
            command.setTabCompleter(completer);
        } else {
            command.setTabCompleter(new com.aurora.studio.plus.util.UniversalCompleter(name));
        }
    }

    /** 功能在 config.yml 里被关掉时，仍然给出明确提示，而不是只剩一句用法回显。 */
    private void hint(String featureKey, String... commands) {
        for (String name : commands) {
            org.bukkit.command.PluginCommand command = getCommand(name);
            if (command == null) {
                continue;
            }
            command.setExecutor((sender, cmd, label, args) -> {
                sender.sendMessage("§c该功能已在 config.yml 关闭：§e features." + featureKey + ": false");
                sender.sendMessage("§7改成 §ftrue §7后执行 §f/ap reload §7即可开启。");
                return true;
            });
        }
    }

    public com.aurora.studio.plus.economy.Treasury treasury() {
        return treasury;
    }

    public com.aurora.studio.plus.feature.OpsTools opsTools() {
        return opsTools;
    }

    public com.aurora.studio.plus.feature.Auxiliary auxiliary() {
        return auxiliary;
    }

    public ConfigManager configs() {
        return configManager;
    }

    public MessageManager messages() {
        return messageManager;
    }

    public SqlDatabase db() {
        return database;
    }

    public EconomyProvider economy() {
        return economies.get(economies.defaultCurrency());
    }

    public EconomyRegistry economies() {
        return economies;
    }

    public StockService stocks() {
        return stockService;
    }

    public FinanceService finance() {
        return financeService;
    }

    public GambleService gamble() {
        return gambleService;
    }

    public LotteryService lottery() {
        return lotteryService;
    }

    public FinanceGui financeGui() {
        return financeGui;
    }

    public SignShopService signShops() {
        return signShopService;
    }

    private void registerPlaceholders() {
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return;
        }
        try {
            new com.aurora.studio.plus.hook.MarketPlaceholders(this, "auroraplus").register();
            new com.aurora.studio.plus.hook.MarketPlaceholders(this, "auroramarket").register();
            getLogger().info("已注册 PlaceholderAPI 占位符 %auroraplus_*%（兼容 %auroramarket_*%）");
        } catch (Throwable throwable) {
            getLogger().warning("注册 PlaceholderAPI 失败：" + throwable.getMessage());
        }
    }

    public RecordService records() {
        return recordService;
    }

    public MarketService market() {
        return marketService;
    }

    public com.aurora.studio.plus.util.FeatureFlags features() {
        return this.features;
    }

    public GuiManager gui() {
        return guiManager;
    }

    public com.aurora.studio.plus.mail.MailGui mailGui() {
        return mailGui;
    }

    public com.aurora.studio.plus.menu.MenuGui menuGui() {
        return menuGui;
    }

    public com.aurora.studio.plus.feature.AdminTools adminTools() {
        return adminTools;
    }

    public com.aurora.studio.plus.feature.Daily daily() {
        return daily;
    }

    public com.aurora.studio.plus.feature.ExtraGui extraGui() {
        return extraGui;
    }

    public com.aurora.studio.plus.feature.MoreTools moreTools() {
        return moreTools;
    }

    public com.aurora.studio.plus.feature.QolCommands qolCommands() {
        return qolCommands;
    }

    public com.aurora.studio.plus.residence.ResService residence() {
        return resService;
    }

    public com.aurora.studio.plus.residence.ResGui resGui() {
        return resGui;
    }

    public com.aurora.studio.plus.feature.ExtraListen extraListen() {
        return extraListen;
    }

    public com.aurora.studio.plus.feature.ExtraCmds extraCmds() {
        return extraCmds;
    }

    public com.aurora.studio.plus.feature.WorldTools worldTools() {
        return worldTools;
    }

    public com.aurora.studio.plus.feature.EconomyPlus economyPlus() {
        return economyPlus;
    }

    public com.aurora.studio.plus.feature.QuickSell quickSell() {
        return quickSell;
    }

    public com.aurora.studio.plus.feature.BanSystem banSystem() {
        return banSystem;
    }

    public com.aurora.studio.plus.feature.Jail jail() {
        return jail;
    }

    public com.aurora.studio.plus.shop.ShopGui shopGui() {
        return shopGui;
    }

    public com.aurora.studio.plus.feature.Auth auth() {
        return auth;
    }

    public com.aurora.studio.plus.feature.ChestLock chestLock() {
        return chestLock;
    }

    public com.aurora.studio.plus.menu.PlayerPanel playerPanel() {
        return playerPanel;
    }

    public com.aurora.studio.plus.feature.WorldAdmin worldAdmin() {
        return worldAdmin;
    }

    public com.aurora.studio.plus.feature.WhitelistGui whitelistGui() {
        return whitelistGui;
    }

    public com.aurora.studio.plus.feature.AutoRestart autoRestart() {
        return autoRestart;
    }

    public com.aurora.studio.plus.minigame.MinigameManager minigames() {
        return minigames;
    }

    public com.aurora.studio.plus.minigame.BedwarsShop bedwarsShop() {
        return bedwarsShop;
    }

    public com.aurora.studio.plus.minigame.MinigameGui minigameGui() {
        return minigameGui;
    }

    public com.aurora.studio.plus.feature.Achievements achievements() {
        return achievements;
    }

    public com.aurora.studio.plus.web.WebServer webServer() {
        return webServer;
    }

    public boolean hasExternalUi() {
        return uiBridge != null;
    }

    public com.aurora.studio.plus.data.SocialStore social() {
        return socialStore;
    }

    public com.aurora.studio.plus.util.Msg msg() {
        return msg;
    }

    public com.aurora.studio.plus.util.PromptManager prompts() {
        return prompts;
    }

    public com.aurora.studio.plus.social.FriendService friends() {
        return friendService;
    }

    public com.aurora.studio.plus.party.PartyService parties() {
        return partyService;
    }

    public com.aurora.studio.plus.claim.ClaimService claims() {
        return claimService;
    }

    public com.aurora.studio.plus.teleport.HomeService homes() {
        return homeService;
    }

    public com.aurora.studio.plus.teleport.TeleportService teleports() {
        return teleportService;
    }

    public com.aurora.studio.plus.social.FriendGui friendGui() {
        return friendGui;
    }

    public com.aurora.studio.plus.party.PartyGui partyGui() {
        return partyGui;
    }

    public com.aurora.studio.plus.claim.ClaimGui claimGui() {
        return claimGui;
    }

    public com.aurora.studio.plus.social.ChatService chat() {
        return chatService;
    }
}
