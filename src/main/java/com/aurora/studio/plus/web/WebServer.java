package com.aurora.studio.plus.web;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.Stock;
import com.aurora.studio.plus.shop.ShopGui;
import com.aurora.studio.plus.util.Text;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * AuroraPlus 内嵌网页后台 + 网页商城 + 网页充值。
 *
 * <p>纯 JDK 自带的 {@link HttpServer}，不需要额外依赖。所有接口都要求登录后拿到的
 * Bearer token；涉及 Bukkit API 的操作通过 {@link #onMain(Callable)} 切回主线程执行。</p>
 */
public final class WebServer {

    private final AuroraPlusPlugin plugin;
    private final Gson gson = new Gson();
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> sessions = new ConcurrentHashMap<>();
    private final Map<String, long[]> failures = new ConcurrentHashMap<>();
    private final Object payLock = new Object();

    private HttpServer server;
    private ExecutorService pool;
    private volatile String password = "";
    private volatile int port = 8765;
    private volatile String bindHost = "0.0.0.0";
    private volatile PaymentBridge payments;
    private volatile byte[] indexCache;

    public WebServer(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    // ==================================================================
    //  生命周期
    // ==================================================================

    public synchronized boolean start() {
        stop();
        ensureWebConfig();
        FileConfiguration cfg = plugin.getConfig();
        if (!cfg.getBoolean("web.enabled", true)) {
            plugin.getLogger().info("网页后台/网页商城已在 config.yml 关闭（web.enabled: false）");
            return false;
        }
        this.port = cfg.getInt("web.port", 8765);
        this.bindHost = cfg.getString("web.host", "0.0.0.0");
        String configured = cfg.getString("web.password", "");
        if (configured == null || configured.trim().isEmpty()) {
            configured = randomPassword();
            if (!writePasswordToFile(configured)) {
                cfg.set("web.password", configured);
                plugin.saveConfig();
            }
            configured = plugin.getConfig().getString("web.password", configured);
            plugin.getLogger().info("已为网页后台生成随机登录密码，写入 config.yml → web.password");
        }
        this.password = configured == null ? "" : configured.trim();
        try {
            ensureTables();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("网页商城数据表初始化失败：" + throwable.getMessage());
        }
        try {
            this.server = HttpServer.create(new InetSocketAddress(bindHost, port), 0);
            this.server.createContext("/", this::handle);
            this.pool = Executors.newFixedThreadPool(4, runnable -> {
                Thread thread = new Thread(runnable, "AuroraPlus-Web");
                thread.setDaemon(true);
                return thread;
            });
            this.server.setExecutor(pool);
            this.server.start();
            initPayments();
            plugin.getLogger().info("网页后台已启动: http://" + displayHost() + ":" + port + "/  （登录密码在 config.yml → web.password，也可用 /web password 重置）");
            return true;
        } catch (BindException ex) {
            plugin.getLogger().severe("网页后台启动失败：端口 " + port + " 已被占用。修改 config.yml → web.port 后重试。");
            this.server = null;
            return false;
        } catch (Throwable throwable) {
            plugin.getLogger().severe("网页后台启动失败：" + throwable.getClass().getSimpleName() + ": " + throwable.getMessage());
            this.server = null;
            stop();
            return false;
        }
    }

    public synchronized void stop() {
        if (payments != null) {
            try {
                payments.close();
            } catch (Throwable ignored) {
            }
            payments = null;
        }
        if (server != null) {
            try {
                server.stop(0);
            } catch (Throwable ignored) {
            }
            server = null;
        }
        if (pool != null) {
            pool.shutdownNow();
            pool = null;
        }
        sessions.clear();
    }

    public synchronized boolean reload() {
        return start();
    }

    public boolean running() {
        return server != null;
    }

    public int port() {
        return port;
    }

    public String password() {
        return password;
    }

    public synchronized String resetPassword() {
        String fresh = randomPassword();
        plugin.getConfig().set("web.password", fresh);
        plugin.saveConfig();
        this.password = fresh;
        sessions.clear();
        return fresh;
    }

    public String url() {
        return "http://" + displayHost() + ":" + port + "/";
    }

    private String displayHost() {
        if (bindHost == null || bindHost.isEmpty() || "0.0.0.0".equals(bindHost) || "::".equals(bindHost)) {
            return "127.0.0.1";
        }
        return bindHost;
    }

    /**
     * 老服务器的 config.yml 里还没有 web: 段时，把默认 web 段追加到配置文件末尾并重载。
     * 不用 saveConfig()，避免老版本 Bukkit 保存配置时把整份 config.yml 的中文注释清掉。
     */
    private void ensureWebConfig() {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return;
        }
        String text;
        try {
            text = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
            return;
        }
        if (text.contains("\nweb:") || text.startsWith("web:")) {
            return;
        }
        StringBuilder block = new StringBuilder();
        if (!text.endsWith("\n")) {
            block.append("\n");
        }
        block.append("\n# ==========================================================\n")
                .append("#  网页后台 / 网页商城 / 网页充值（浏览器访问 http://服务器IP:端口/）\n")
                .append("#  游戏内输入 /web status 查看地址与密码；/web password 重置密码\n")
                .append("# ==========================================================\n")
                .append("web:\n")
                .append("  enabled: true\n")
                .append("  host: 0.0.0.0\n")
                .append("  port: 8765\n")
                .append("  password: ''\n")
                .append("  session-hours: 12\n")
                .append("  shop: true\n")
                .append("  recharge:\n")
                .append("    enabled: true\n")
                .append("    coins-per-yuan: 100\n")
                .append("    currency: CNY\n")
                .append("    min-yuan: 1\n")
                .append("    max-yuan: 5000\n");
        try (java.io.Writer writer = new java.io.OutputStreamWriter(
                new java.io.FileOutputStream(file, true), StandardCharsets.UTF_8)) {
            writer.write(block.toString());
        } catch (Throwable ignored) {
            return;
        }
        plugin.reloadConfig();
    }

    /** 直接把生成的密码写进 config.yml 的 web.password 行（保留整份文件的注释）。 */
    private boolean writePasswordToFile(String value) {
        File file = new File(plugin.getDataFolder(), "config.yml");
        try {
            String text = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            int webIndex = text.contains("\nweb:") ? text.lastIndexOf("\nweb:") + 1 : (text.startsWith("web:") ? 0 : -1);
            if (webIndex < 0) {
                return false;
            }
            int passwordIndex = text.indexOf("password:", webIndex);
            if (passwordIndex < 0) {
                return false;
            }
            int lineStart = text.lastIndexOf('\n', passwordIndex) + 1;
            int lineEnd = text.indexOf('\n', passwordIndex);
            if (lineEnd < 0) {
                lineEnd = text.length();
            }
            String line = text.substring(lineStart, lineEnd);
            String indent = line.substring(0, Math.max(0, line.indexOf("password:")));
            String newLine = indent + "password: '" + value + "'";
            text = text.substring(0, lineStart) + newLine + text.substring(lineEnd);
            java.nio.file.Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
            plugin.reloadConfig();
            return true;
        } catch (Throwable throwable) {
            return false;
        }
    }

    private void initPayments() {
        if (!plugin.getConfig().getBoolean("web.recharge.enabled", true)) {
            plugin.getLogger().info("网页充值已在 config.yml 关闭（web.recharge.enabled: false）");
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("WebShopX-Payments")) {
            plugin.getLogger().info("未检测到 WebShopX-Payments 插件，网页充值不可用（网页商城照常工作）。装上后 /web reload 即可启用。");
            return;
        }
        try {
            Class.forName("com.webshopx.payment.api.WebShopXPaymentApi");
            WsxPaymentsBridge bridge = new WsxPaymentsBridge(plugin);
            this.payments = bridge;
            plugin.getLogger().info("已接入 WebShopX-Payments（" + bridge.providerName() + "），可用支付方式 "
                    + bridge.methods().size() + " 种。");
        } catch (Throwable throwable) {
            plugin.getLogger().warning("接入 WebShopX-Payments 失败：" + throwable.getClass().getSimpleName()
                    + ": " + throwable.getMessage());
        }
    }

    public boolean paymentsAvailable() {
        return payments != null;
    }

    // ==================================================================
    //  数据表
    // ==================================================================

    private void ensureTables() throws Exception {
        String idColumn = plugin.db().mysqlMode() ? "BIGINT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        String textColumn = plugin.db().mysqlMode() ? "MEDIUMTEXT" : "TEXT";
        String suffix = plugin.db().mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";
        execute("CREATE TABLE IF NOT EXISTS ap_web_orders ("
                + "id " + idColumn + ","
                + "player_uuid VARCHAR(36) NOT NULL,"
                + "player_name VARCHAR(32) NOT NULL,"
                + "material VARCHAR(64) NOT NULL,"
                + "amount INT NOT NULL,"
                + "unit_price DOUBLE NOT NULL,"
                + "total DOUBLE NOT NULL,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);
        execute("CREATE TABLE IF NOT EXISTS ap_web_pay_orders ("
                + "id " + idColumn + ","
                + "order_id VARCHAR(64) NOT NULL UNIQUE,"
                + "player_uuid VARCHAR(36),"
                + "player_name VARCHAR(32),"
                + "coins DOUBLE NOT NULL,"
                + "amount_minor BIGINT NOT NULL,"
                + "currency VARCHAR(16),"
                + "method VARCHAR(32),"
                + "status VARCHAR(24),"
                + "provider_order_id VARCHAR(128),"
                + "pay_url " + textColumn + ","
                + "qr_url " + textColumn + ","
                + "created_at BIGINT NOT NULL,"
                + "paid_at BIGINT DEFAULT 0,"
                + "expires_at BIGINT DEFAULT 0"
                + ")" + suffix);
    }

    private void execute(String sql) throws Exception {
        try (Connection connection = plugin.db().connection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.execute();
        }
    }

    private long queryLong(String sql, Object... params) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        } catch (Throwable throwable) {
            return 0L;
        }
    }

    private double queryDouble(String sql, Object... params) {
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0D;
            }
        } catch (Throwable throwable) {
            return 0.0D;
        }
    }

    private static void bind(PreparedStatement ps, Object... params) throws Exception {
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    // ==================================================================
    //  HTTP 入口
    // ==================================================================

    private void handle(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if (path == null) {
                path = "/";
            }
            if ("/".equals(path) || "/index.html".equals(path)) {
                byte[] body = indexHtml();
                exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                exchange.getResponseHeaders().set("Cache-Control", "no-store");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                return;
            }
            if ("/favicon.ico".equals(path)) {
                exchange.sendResponseHeaders(204, -1);
                return;
            }
            if (path.startsWith("/api/")) {
                handleApi(exchange, path);
                return;
            }
            sendJson(exchange, 404, obj("error", "not_found"));
        } catch (Throwable throwable) {
            try {
                sendJson(exchange, 500, obj("error", "server_error", "message", String.valueOf(throwable.getMessage())));
            } catch (Throwable ignored) {
            }
        } finally {
            try {
                exchange.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private void handleApi(HttpExchange exchange, String path) throws IOException {
        String method = exchange.getRequestMethod();
        try {
            if ("/api/auth/login".equals(path) && "POST".equalsIgnoreCase(method)) {
                handleLogin(exchange);
                return;
            }
            if (!authorized(exchange)) {
                sendJson(exchange, 401, obj("error", "unauthorized"));
                return;
            }
            if ("/api/auth/logout".equals(path)) {
                String token = bearer(exchange);
                if (token != null) {
                    sessions.remove(token);
                }
                sendJson(exchange, 200, obj("ok", true));
                return;
            }
            if ("/api/overview".equals(path)) {
                sendJson(exchange, 200, onMain(this::overview));
                return;
            }
            if ("/api/players".equals(path)) {
                sendJson(exchange, 200, onMain(this::players));
                return;
            }
            if ("/api/players/action".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> playerAction(body)));
                return;
            }
            if ("/api/balances".equals(path)) {
                sendJson(exchange, 200, balances(queryParam(exchange, "q")));
                return;
            }
            if ("/api/eco".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> ecoAdjust(body)));
                return;
            }
            if ("/api/shop".equals(path)) {
                sendJson(exchange, 200, onMain(this::shopData));
                return;
            }
            if ("/api/shop/buy".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> shopBuy(body)));
                return;
            }
            if ("/api/orders".equals(path)) {
                sendJson(exchange, 200, webOrders());
                return;
            }
            if ("/api/market".equals(path)) {
                String mode = queryParam(exchange, "mode");
                sendJson(exchange, 200, onMain(() -> marketListings(mode)));
                return;
            }
            if ("/api/stocks".equals(path)) {
                sendJson(exchange, 200, onMain(this::stocks));
                return;
            }
            if ("/api/console".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> runConsole(str(body, "command"))));
                return;
            }
            if ("/api/config/features".equals(path)) {
                sendJson(exchange, 200, features());
                return;
            }
            if ("/api/config/feature".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> setFeature(body)));
                return;
            }
            if ("/api/broadcast".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, onMain(() -> broadcast(str(body, "message"))));
                return;
            }
            if ("/api/pay/methods".equals(path)) {
                sendJson(exchange, 200, payMethods());
                return;
            }
            if ("/api/pay/create".equals(path)) {
                Map<String, Object> body = readJson(exchange);
                sendJson(exchange, 200, payCreate(body));
                return;
            }
            if ("/api/pay/status".equals(path)) {
                sendJson(exchange, 200, payStatus(queryParam(exchange, "order")));
                return;
            }
            if ("/api/pay/orders".equals(path)) {
                sendJson(exchange, 200, payOrders());
                return;
            }
            sendJson(exchange, 404, obj("error", "not_found"));
        } catch (Throwable throwable) {
            Throwable cause = throwable;
            while (cause.getCause() != null && cause.getCause() != cause) {
                cause = cause.getCause();
            }
            plugin.getLogger().warning("网页后台接口 " + path + " 出错：" + cause.getClass().getSimpleName() + ": " + cause.getMessage());
            sendJson(exchange, 500, obj("error", "server_error", "message", String.valueOf(cause.getMessage())));
        }
    }

    // ==================================================================
    //  认证
    // ==================================================================

    private void handleLogin(HttpExchange exchange) throws IOException {
        String ip = exchange.getRemoteAddress().getAddress().getHostAddress();
        long now = System.currentTimeMillis();
        long[] fail = failures.get(ip);
        if (fail != null && now - fail[0] < 300_000L && fail[1] >= 5) {
            sendJson(exchange, 429, obj("error", "too_many_attempts"));
            return;
        }
        Map<String, Object> body = readJson(exchange);
        String supplied = str(body, "password");
        if (!constantTimeEquals(supplied, password)) {
            if (fail == null || now - fail[0] >= 300_000L) {
                failures.put(ip, new long[]{now, 1});
            } else {
                fail[1]++;
            }
            sendJson(exchange, 401, obj("error", "bad_password"));
            return;
        }
        failures.remove(ip);
        String token = randomHex(24);
        long hours = Math.max(1, plugin.getConfig().getInt("web.session-hours", 12));
        long expires = now + hours * 3_600_000L;
        sessions.put(token, expires);
        sendJson(exchange, 200, obj(
                "ok", true,
                "token", token,
                "expiresAt", expires,
                "server", Bukkit.getServer().getName(),
                "plugin", plugin.getDescription().getVersion()
        ));
    }

    private boolean authorized(HttpExchange exchange) {
        String token = bearer(exchange);
        if (token == null) {
            return false;
        }
        Long expire = sessions.get(token);
        if (expire == null) {
            return false;
        }
        if (expire < System.currentTimeMillis()) {
            sessions.remove(token);
            return false;
        }
        return true;
    }

    private String bearer(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            return null;
        }
        return header.substring(7).trim();
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    // ==================================================================
    //  业务接口
    // ==================================================================

    private Map<String, Object> overview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("server", Bukkit.getServer().getName());
        out.put("version", plugin.getDescription().getVersion());
        out.put("online", Bukkit.getOnlinePlayers().size());
        out.put("max", Bukkit.getMaxPlayers());
        double[] tps = new double[]{20.0D, 20.0D, 20.0D};
        try {
            tps = Bukkit.getTPS();
        } catch (Throwable ignored) {
        }
        out.put("tps", round2(tps[0]));
        out.put("tps5", round2(tps.length > 1 ? tps[1] : tps[0]));
        out.put("tps15", round2(tps.length > 2 ? tps[2] : tps[0]));
        out.put("currency", plugin.configs().currencyName());
        out.put("symbol", plugin.configs().currencySymbol());
        long now = System.currentTimeMillis();
        out.put("totalCoins", round2(queryDouble("SELECT COALESCE(SUM(balance),0) FROM am_balances")));
        out.put("accounts", queryLong("SELECT COUNT(*) FROM am_balances"));
        out.put("marketCount", queryLong("SELECT COUNT(*) FROM am_listings WHERE status='ACTIVE' AND expires_at>? AND mode='MARKET'", now));
        out.put("auctionCount", queryLong("SELECT COUNT(*) FROM am_listings WHERE status='ACTIVE' AND expires_at>? AND mode='AUCTION'", now));
        out.put("stockCount", plugin.stocks() == null ? 0 : plugin.stocks().all().size());
        out.put("shopEnabled", plugin.features().shop() && plugin.shopGui() != null);
        out.put("payAvailable", payments != null);
        out.put("payProvider", payments == null ? "" : payments.providerName());
        out.put("ordersToday", queryLong("SELECT COUNT(*) FROM ap_web_orders WHERE created_at>=?", startOfDay(now)));
        out.put("rechargesToday", queryLong("SELECT COUNT(*) FROM ap_web_pay_orders WHERE status='SUCCESS' AND paid_at>=?", startOfDay(now)));
        return out;
    }

    private Map<String, Object> players() {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", player.getName());
            row.put("uuid", player.getUniqueId().toString());
            row.put("health", round1(player.getHealth()));
            row.put("maxHealth", round1(player.getMaxHealth()));
            row.put("food", player.getFoodLevel());
            row.put("mode", player.getGameMode().name());
            row.put("world", player.getWorld().getName());
            int ping = 0;
            try {
                ping = player.getPing();
            } catch (Throwable ignored) {
            }
            row.put("ping", ping);
            row.put("op", player.isOp());
            row.put("balance", round2(plugin.economy().balance(player.getUniqueId())));
            list.add(row);
        }
        return obj("players", list, "online", list.size());
    }

    private Map<String, Object> playerAction(Map<String, Object> body) {
        String name = str(body, "player");
        String action = str(body, "action").toLowerCase(Locale.ROOT);
        Player target = null;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                target = online;
                break;
            }
        }
        if (target == null) {
            return obj("ok", false, "error", "player_offline");
        }
        switch (action) {
            case "kick": {
                target.kickPlayer("§c你被管理员踢出服务器。");
                return ok("已踢出 " + target.getName());
            }
            case "mute": {
                if (plugin.adminTools() == null) {
                    return obj("ok", false, "error", "feature_disabled");
                }
                plugin.adminTools().mute(target, 10L, "网页后台禁言", "WebAdmin");
                return ok("已禁言 " + target.getName() + " 10 分钟");
            }
            case "warn": {
                if (plugin.adminTools() == null) {
                    return obj("ok", false, "error", "feature_disabled");
                }
                int total = plugin.adminTools().warn(target, "网页后台警告", "WebAdmin");
                return ok("已警告 " + target.getName() + "，累计 " + total + " 次");
            }
            case "ban": {
                if (plugin.banSystem() == null) {
                    return obj("ok", false, "error", "feature_disabled");
                }
                plugin.banSystem().ban(target, 24L * 60L * 60L * 1000L, "网页后台封禁", "WebAdmin");
                return ok("已封禁 " + target.getName() + " 1 天");
            }
            case "jail": {
                if (plugin.jail() == null) {
                    return obj("ok", false, "error", "feature_disabled");
                }
                boolean jailed = plugin.jail().jail(target, 30L, "网页后台处罚", "WebAdmin");
                return jailed ? ok("已关押 " + target.getName() + " 30 分钟")
                        : obj("ok", false, "error", "jail_not_set");
            }
            case "heal": {
                target.setHealth(target.getMaxHealth());
                target.setFoodLevel(20);
                target.setSaturation(20.0F);
                return ok("已治疗 " + target.getName());
            }
            case "feed": {
                target.setFoodLevel(20);
                target.setSaturation(20.0F);
                return ok("已喂饱 " + target.getName());
            }
            case "clear": {
                target.getInventory().clear();
                target.sendMessage("§c你的背包被管理员清空了。");
                return ok("已清空 " + target.getName() + " 的背包");
            }
            case "gm": {
                GameMode next = switch (target.getGameMode()) {
                    case SURVIVAL -> GameMode.CREATIVE;
                    case CREATIVE -> GameMode.ADVENTURE;
                    case ADVENTURE -> GameMode.SPECTATOR;
                    default -> GameMode.SURVIVAL;
                };
                target.setGameMode(next);
                return ok("已把 " + target.getName() + " 的模式改成 " + next.name());
            }
            default:
                return obj("ok", false, "error", "unknown_action");
        }
    }

    private Map<String, Object> balances(String q) {
        List<Map<String, Object>> rows = new ArrayList<>();
        String keyword = q == null ? "" : q.trim();
        String sql = "SELECT uuid, name, balance FROM am_balances"
                + (keyword.isEmpty() ? "" : " WHERE LOWER(name) LIKE ?")
                + " ORDER BY balance DESC LIMIT 100";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            if (!keyword.isEmpty()) {
                ps.setString(1, "%" + keyword.toLowerCase(Locale.ROOT) + "%");
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(obj("uuid", rs.getString(1), "name", rs.getString(2), "balance", round2(rs.getDouble(3))));
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("网页读取余额失败：" + throwable.getMessage());
        }
        return obj("rows", rows, "query", keyword, "total", queryLong("SELECT COUNT(*) FROM am_balances"));
    }

    private Map<String, Object> ecoAdjust(Map<String, Object> body) {
        String name = str(body, "player");
        String action = str(body, "action").toLowerCase(Locale.ROOT);
        double amount = num(body, "amount");
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0.0D) {
            return obj("ok", false, "error", "bad_amount");
        }
        UUID uuid = lookupUuid(name);
        if (uuid == null) {
            return obj("ok", false, "error", "player_not_found");
        }
        double before = plugin.economy().balance(uuid);
        boolean success;
        double delta;
        switch (action) {
            case "give": {
                if (amount <= 0.0D) {
                    return obj("ok", false, "error", "bad_amount");
                }
                success = plugin.economy().deposit(uuid, amount);
                delta = amount;
                break;
            }
            case "take": {
                if (amount <= 0.0D) {
                    return obj("ok", false, "error", "bad_amount");
                }
                if (!plugin.economy().has(uuid, amount)) {
                    return obj("ok", false, "error", "not_enough");
                }
                success = plugin.economy().withdraw(uuid, amount);
                delta = -amount;
                break;
            }
            case "set": {
                delta = amount - before;
                if (Math.abs(delta) < 1.0E-9D) {
                    success = true;
                } else if (delta > 0.0D) {
                    success = plugin.economy().deposit(uuid, delta);
                } else {
                    success = plugin.economy().withdraw(uuid, -delta);
                }
                break;
            }
            default:
                return obj("ok", false, "error", "unknown_action");
        }
        double after = plugin.economy().balance(uuid);
        if (success) {
            plugin.db().logEconomy(uuid, name, delta, after, "网页后台余额调整(" + action + ")");
        }
        return obj("ok", success, "balance", round2(after), "name", name);
    }

    private Map<String, Object> shopData() {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean enabled = plugin.features().shop() && plugin.shopGui() != null && plugin.getConfig().getBoolean("web.shop", true);
        out.put("enabled", enabled);
        List<Map<String, Object>> categories = new ArrayList<>();
        if (enabled) {
            ShopGui shop = plugin.shopGui();
            for (String id : shop.categoryList()) {
                Map<String, Object> category = new LinkedHashMap<>();
                category.put("id", id);
                category.put("name", shop.categoryName(id));
                category.put("icon", shop.categoryIcon(id));
                List<Map<String, Object>> items = new ArrayList<>();
                for (ShopGui.Offer offer : shop.offers(id)) {
                    items.add(obj(
                            "material", offer.material().name(),
                            "buy", round2(offer.buy()),
                            "sell", round2(offer.sell())
                    ));
                }
                category.put("items", items);
                categories.add(category);
            }
        }
        out.put("categories", categories);
        return out;
    }

    private Map<String, Object> shopBuy(Map<String, Object> body) {
        if (!plugin.features().shop() || plugin.shopGui() == null) {
            return obj("ok", false, "error", "shop_disabled");
        }
        if (!plugin.getConfig().getBoolean("web.shop", true)) {
            return obj("ok", false, "error", "shop_disabled");
        }
        String playerName = str(body, "player");
        String category = str(body, "category");
        String materialName = str(body, "material");
        int amount = (int) Math.round(num(body, "amount"));
        if (amount < 1 || amount > 640) {
            return obj("ok", false, "error", "bad_amount");
        }
        Material material = Material.matchMaterial(materialName.toUpperCase(Locale.ROOT));
        if (material == null || material.isAir()) {
            return obj("ok", false, "error", "offer_not_found");
        }
        ShopGui.Offer offer = null;
        for (ShopGui.Offer candidate : plugin.shopGui().offers(category)) {
            if (candidate.material() == material) {
                offer = candidate;
                break;
            }
        }
        if (offer == null) {
            return obj("ok", false, "error", "offer_not_found");
        }
        if (offer.buy() <= 0.0D) {
            return obj("ok", false, "error", "not_for_sale");
        }
        UUID uuid = lookupUuid(playerName);
        if (uuid == null) {
            return obj("ok", false, "error", "player_not_found");
        }
        double cost = offer.buy() * amount;
        if (!plugin.economy().has(uuid, cost)) {
            return obj("ok", false, "error", "not_enough");
        }
        if (!plugin.economy().withdraw(uuid, cost)) {
            return obj("ok", false, "error", "withdraw_failed");
        }
        int remaining = amount;
        int delivered = 0;
        int maxStack = Math.max(1, material.getMaxStackSize());
        while (remaining > 0) {
            int part = Math.min(maxStack, remaining);
            ItemStack stack = new ItemStack(material, part);
            MailboxEntry entry = new MailboxEntry();
            entry.owner(uuid);
            entry.type(MailboxEntry.Type.ITEM);
            entry.payload(com.aurora.studio.plus.util.ItemSerializer.encode(stack));
            entry.amount(part);
            entry.currency("INTERNAL");
            entry.createdAt(System.currentTimeMillis());
            entry.note("网页商城购买: " + material.name() + " x" + part);
            long entryId = plugin.db().insertMailbox(entry);
            if (entryId <= 0L) {
                break;
            }
            remaining -= part;
            delivered += part;
        }
        if (delivered < amount) {
            double refund = offer.buy() * (amount - delivered);
            if (refund > 0.0D) {
                plugin.economy().deposit(uuid, refund);
            }
            if (delivered <= 0) {
                return obj("ok", false, "error", "mailbox_failed");
            }
        }
        double charged = offer.buy() * delivered;
        double after = plugin.economy().balance(uuid);
        plugin.db().logEconomy(uuid, playerName, -charged, after, "网页商城购买 " + material.name() + " x" + delivered);
        long orderId = insertWebOrder(uuid, playerName, material.name(), delivered, offer.buy(), charged);
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            online.sendMessage(Text.color("&a[网页商城] &f你购买了 &e" + material.name() + " x" + delivered
                    + "&f，已发到邮箱，游戏内输入 &e/market mailbox &f领取。"));
        }
        return obj("ok", true, "orderId", orderId, "delivered", delivered,
                "cost", round2(charged), "balance", round2(after));
    }

    private long insertWebOrder(UUID uuid, String playerName, String material, int amount, double unitPrice, double total) {
        String sql = "INSERT INTO ap_web_orders(player_uuid, player_name, material, amount, unit_price, total, created_at) VALUES(?,?,?,?,?,?,?)";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, playerName);
            ps.setString(3, material);
            ps.setInt(4, amount);
            ps.setDouble(5, unitPrice);
            ps.setDouble(6, total);
            ps.setLong(7, System.currentTimeMillis());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("写入网页商城订单失败：" + throwable.getMessage());
        }
        return -1L;
    }

    private Map<String, Object> webOrders() {
        List<Map<String, Object>> rows = new ArrayList<>();
        String sql = "SELECT id, player_name, material, amount, unit_price, total, created_at FROM ap_web_orders ORDER BY id DESC LIMIT 50";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(obj("id", rs.getLong(1), "player", rs.getString(2), "material", rs.getString(3),
                        "amount", rs.getInt(4), "unitPrice", round2(rs.getDouble(5)),
                        "total", round2(rs.getDouble(6)), "createdAt", rs.getLong(7)));
            }
        } catch (Throwable ignored) {
        }
        return obj("orders", rows);
    }

    private Map<String, Object> marketListings(String mode) {
        String kind = "AUCTION".equalsIgnoreCase(mode) ? "AUCTION" : "MARKET";
        List<Map<String, Object>> rows = new ArrayList<>();
        try {
            List<Listing> listings = plugin.db().query(null, null, kind, "listed_at DESC", 0, 100);
            for (Listing listing : listings) {
                rows.add(obj(
                        "id", listing.id(),
                        "item", strip(listing.itemName()),
                        "amount", listing.amount(),
                        "price", round2(listing.price()),
                        "bid", round2(listing.bid()),
                        "buyout", round2(listing.buyout()),
                        "seller", listing.sellerName(),
                        "category", listing.category() == null ? "" : listing.category().name(),
                        "expiresAt", listing.expiresAt(),
                        "mode", listing.mode().name()
                ));
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("网页读取市场失败：" + throwable.getMessage());
        }
        return obj("mode", kind, "rows", rows);
    }

    private Map<String, Object> stocks() {
        List<Map<String, Object>> rows = new ArrayList<>();
        try {
            if (plugin.stocks() != null) {
                for (Stock stock : plugin.stocks().all()) {
                    rows.add(obj(
                            "symbol", stock.symbol(),
                            "name", stock.name(),
                            "price", round2(stock.price()),
                            "change", round2(plugin.stocks().changePercent(stock)),
                            "updatedAt", stock.updatedAt()
                    ));
                }
            }
        } catch (Throwable ignored) {
        }
        return obj("rows", rows);
    }

    private Map<String, Object> runConsole(String command) {
        String cleaned = command == null ? "" : command.trim();
        if (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1);
        }
        if (cleaned.isEmpty()) {
            return obj("ok", false, "error", "empty_command");
        }
        String[] parts = cleaned.split("\\s+");
        String label = parts[0];
        String[] args = java.util.Arrays.copyOfRange(parts, 1, parts.length);
        // 1) 插件注册的命令（Bukkit / 插件自己的命令）：用捕获型发送者直接执行，能拿到完整回显
        org.bukkit.command.PluginCommand pluginCommand = null;
        try {
            pluginCommand = Bukkit.getPluginCommand(label);
        } catch (Throwable ignored) {
        }
        if (pluginCommand != null) {
            List<String> output = new ArrayList<>();
            boolean handled;
            try {
                handled = pluginCommand.execute(captureSender(output), label, args);
            } catch (Throwable throwable) {
                return obj("ok", false, "error", "exception", "message", String.valueOf(throwable.getMessage()));
            }
            if (output.isEmpty()) {
                output.add(handled ? "(已执行，无输出)" : "(未知命令)");
            }
            return obj("ok", true, "output", output);
        }
        // 2) 原版 / 服务端命令：交给真正的控制台发送者执行（回显写入服务器控制台日志）
        List<String> output = new ArrayList<>();
        boolean handled;
        try {
            handled = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cleaned);
        } catch (Throwable throwable) {
            return obj("ok", false, "error", "exception", "message", String.valueOf(throwable.getMessage()));
        }
        if (!handled) {
            output.add("(未知命令)");
        } else {
            output.add("(服务端命令已执行，输出见服务器控制台)");
        }
        return obj("ok", true, "output", output);
    }

    /** 捕获命令回显的代理发送者：权限等全部委托给控制台，只拦截 sendMessage。 */
    private CommandSender captureSender(List<String> output) {
        CommandSender console = Bukkit.getConsoleSender();
        return (CommandSender) Proxy.newProxyInstance(
                WebServer.class.getClassLoader(),
                new Class<?>[]{CommandSender.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("sendMessage".equals(name) && args != null && args.length > 0) {
                        Object first = args[0];
                        if (first instanceof String text) {
                            for (String line : text.split("\\n")) {
                                if (!line.trim().isEmpty()) {
                                    output.add(strip(line));
                                }
                            }
                        } else if (first instanceof String[] array) {
                            for (String line : array) {
                                if (line != null && !line.trim().isEmpty()) {
                                    output.add(strip(line));
                                }
                            }
                        } else if (first instanceof Component component) {
                            try {
                                output.add(PlainTextComponentSerializer.plainText().serialize(component));
                            } catch (Throwable ignored) {
                            }
                        }
                        return null;
                    }
                    if ("getName".equals(name)) {
                        return "WebConsole";
                    }
                    if ("toString".equals(name)) {
                        return "WebConsole";
                    }
                    if ("hashCode".equals(name)) {
                        return System.identityHashCode(proxy);
                    }
                    if ("equals".equals(name)) {
                        return proxy == args[0];
                    }
                    try {
                        return method.invoke(console, args);
                    } catch (Throwable ignored) {
                        if (method.getReturnType() == boolean.class) {
                            return true;
                        }
                        return null;
                    }
                });
    }

    private Map<String, Object> features() {
        List<Map<String, Object>> list = new ArrayList<>();
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("features");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                list.add(obj("key", key, "value", section.getBoolean(key)));
            }
        }
        return obj("features", list);
    }

    private Map<String, Object> setFeature(Map<String, Object> body) {
        String key = str(body, "key");
        boolean value = bool(body, "value");
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("features");
        if (section == null || !section.contains(key)) {
            return obj("ok", false, "error", "unknown_feature");
        }
        section.set(key, value);
        plugin.saveConfig();
        try {
            plugin.reloadAll();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("切换功能开关后重载失败：" + throwable.getMessage());
        }
        return obj("ok", true, "key", key, "value", value);
    }

    private Map<String, Object> broadcast(String message) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) {
            return obj("ok", false, "error", "empty_message");
        }
        String line = Text.color("&b[公告] &f" + text);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendMessage(line);
        }
        Bukkit.getConsoleSender().sendMessage(strip(line));
        return ok("公告已发送");
    }

    // ==================================================================
    //  充值（WebShopX-Payments）
    // ==================================================================

    private Map<String, Object> payMethods() {
        Map<String, Object> out = new LinkedHashMap<>();
        if (payments == null) {
            out.put("available", false);
            out.put("methods", new ArrayList<>());
            return out;
        }
        out.put("available", true);
        out.put("provider", payments.providerName());
        List<Map<String, Object>> methods = new ArrayList<>();
        for (Map<String, String> method : payments.methods()) {
            methods.add(obj("id", method.get("id"), "code", method.get("code")));
        }
        out.put("methods", methods);
        out.put("coinsPerYuan", plugin.getConfig().getDouble("web.recharge.coins-per-yuan", 100.0D));
        out.put("currency", plugin.getConfig().getString("web.recharge.currency", "CNY"));
        out.put("minYuan", plugin.getConfig().getDouble("web.recharge.min-yuan", 1.0D));
        out.put("maxYuan", plugin.getConfig().getDouble("web.recharge.max-yuan", 5000.0D));
        return out;
    }

    private Map<String, Object> payCreate(Map<String, Object> body) {
        if (payments == null) {
            return obj("ok", false, "error", "payments_unavailable");
        }
        String playerName = str(body, "player").trim();
        String method = str(body, "method");
        double yuan = num(body, "yuan");
        double minYuan = plugin.getConfig().getDouble("web.recharge.min-yuan", 1.0D);
        double maxYuan = plugin.getConfig().getDouble("web.recharge.max-yuan", 5000.0D);
        if (yuan < minYuan || yuan > maxYuan || Double.isNaN(yuan)) {
            return obj("ok", false, "error", "bad_amount", "min", minYuan, "max", maxYuan);
        }
        double rate = plugin.getConfig().getDouble("web.recharge.coins-per-yuan", 100.0D);
        double coins = Math.floor(yuan * rate + 1.0E-6D);
        if (coins <= 0.0D) {
            return obj("ok", false, "error", "bad_amount");
        }
        UUID uuid = resolveUuid(playerName);
        if (uuid == null) {
            return obj("ok", false, "error", "player_not_found");
        }
        String orderId = "APW" + System.currentTimeMillis() + randomHex(3);
        String currency = plugin.getConfig().getString("web.recharge.currency", "CNY");
        long minor = Math.round(yuan * 100.0D);
        PaymentBridge.CreateResult result = payments.create(orderId, uuid, playerName, minor, currency, method);
        if (result == null || !result.success) {
            return obj("ok", false,
                    "error", result == null || result.errorCode == null ? "create_failed" : result.errorCode,
                    "message", result == null || result.message == null ? "" : result.message);
        }
        PaymentBridge bridge = payments;
        long expires = 0L;
        // 让过期时间 15 分钟后再过期（支付服务端也有自己的过期时间）
        expires = System.currentTimeMillis() + 900_000L;
        savePayOrder(orderId, uuid, playerName, coins, minor, currency, method, "PAYING",
                result.providerOrderId, result.payUrl, result.qrCodeUrl, expires);
        return obj("ok", true,
                "order", orderId,
                "coins", coins,
                "yuan", yuan,
                "payUrl", result.payUrl == null ? "" : result.payUrl,
                "qr", result.qrCodeUrl == null ? "" : result.qrCodeUrl,
                "expiresAt", expires,
                "status", "PAYING",
                "method", method);
    }

    private void savePayOrder(String orderId, UUID uuid, String playerName, double coins, long minor,
                              String currency, String method, String status, String providerOrderId,
                              String payUrl, String qrUrl, long expiresAt) {
        String sql = "INSERT INTO ap_web_pay_orders(order_id, player_uuid, player_name, coins, amount_minor, currency,"
                + " method, status, provider_order_id, pay_url, qr_url, created_at, paid_at, expires_at)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, orderId);
            ps.setString(2, uuid == null ? null : uuid.toString());
            ps.setString(3, playerName);
            ps.setDouble(4, coins);
            ps.setLong(5, minor);
            ps.setString(6, currency);
            ps.setString(7, method);
            ps.setString(8, status);
            ps.setString(9, providerOrderId);
            ps.setString(10, payUrl);
            ps.setString(11, qrUrl);
            ps.setLong(12, System.currentTimeMillis());
            ps.setLong(13, 0L);
            ps.setLong(14, expiresAt);
            ps.executeUpdate();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("保存充值订单失败：" + throwable.getMessage());
        }
    }

    private Map<String, Object> payStatus(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return obj("ok", false, "error", "missing_order");
        }
        PayRow row = loadPayOrder(orderId);
        if (row == null) {
            return obj("ok", false, "error", "order_not_found");
        }
        String status = row.status;
        PaymentBridge bridge = payments;
        if (bridge != null && ("PAYING".equals(status) || "UNKNOWN".equals(status))) {
            String fresh = bridge.queryStatus(orderId);
            if (fresh != null && !fresh.equals(status)) {
                applyPaymentStatus(orderId, fresh, null);
                PayRow reloaded = loadPayOrder(orderId);
                if (reloaded != null) {
                    row = reloaded;
                    status = reloaded.status;
                }
            }
        }
        return obj("ok", true, "order", orderId, "status", status, "coins", row.coins,
                "player", row.playerName, "paidAt", row.paidAt, "amountMinor", row.amountMinor);
    }

    private Map<String, Object> payOrders() {
        List<Map<String, Object>> rows = new ArrayList<>();
        String sql = "SELECT order_id, player_name, coins, amount_minor, currency, method, status, created_at, paid_at"
                + " FROM ap_web_pay_orders ORDER BY id DESC LIMIT 30";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(obj("order", rs.getString(1), "player", rs.getString(2), "coins", round2(rs.getDouble(3)),
                        "amountMinor", rs.getLong(4), "currency", rs.getString(5), "method", rs.getString(6),
                        "status", rs.getString(7), "createdAt", rs.getLong(8), "paidAt", rs.getLong(9)));
            }
        } catch (Throwable ignored) {
        }
        return obj("orders", rows);
    }

    /** 供 {@link WsxPaymentsBridge} 的支付通知回调（可能在工作线程）。 */
    public void onPaymentNotify(String orderId, String status, String methodCode) {
        applyPaymentStatus(orderId, status, methodCode);
    }

    private void applyPaymentStatus(String orderId, String status, String methodCode) {
        if (orderId == null || status == null || status.isBlank()) {
            return;
        }
        synchronized (payLock) {
            PayRow row = loadPayOrder(orderId);
            if (row == null) {
                plugin.getLogger().warning("收到未知充值订单的支付通知：" + orderId + "（" + status + "）");
                return;
            }
            if ("SUCCESS".equals(row.status)) {
                return;
            }
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if ("SUCCESS".equals(normalized)) {
                int updated;
                String sql = "UPDATE ap_web_pay_orders SET status='SUCCESS', paid_at=?, method=COALESCE(?, method)"
                        + " WHERE order_id=? AND status<>'SUCCESS'";
                try (Connection connection = plugin.db().connection();
                     PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setLong(1, System.currentTimeMillis());
                    ps.setString(2, methodCode);
                    ps.setString(3, orderId);
                    updated = ps.executeUpdate();
                } catch (Throwable throwable) {
                    plugin.getLogger().warning("更新充值订单状态失败：" + throwable.getMessage());
                    return;
                }
                if (updated == 1) {
                    PayRow paid = loadPayOrder(orderId);
                    if (paid != null) {
                        Bukkit.getScheduler().runTask(plugin, () -> creditRecharge(paid));
                    }
                }
            } else {
                String sql = "UPDATE ap_web_pay_orders SET status=? WHERE order_id=? AND status<>'SUCCESS'";
                try (Connection connection = plugin.db().connection();
                     PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setString(1, normalized);
                    ps.setString(2, orderId);
                    ps.executeUpdate();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** 在主线程执行：给玩家加金币并记流水。 */
    private void creditRecharge(PayRow row) {
        if (row.uuid == null) {
            plugin.getLogger().warning("充值订单 " + row.orderId + " 找不到玩家 UUID，无法入账");
            return;
        }
        boolean ok = plugin.economy().deposit(row.uuid, row.coins);
        double after = plugin.economy().balance(row.uuid);
        if (ok) {
            plugin.db().logEconomy(row.uuid, row.playerName, row.coins, after, "网页充值 " + row.orderId
                    + (row.method == null ? "" : " " + row.method));
        }
        Player online = Bukkit.getPlayer(row.uuid);
        if (online != null) {
            online.sendMessage(Text.color("&a[网页充值] &f已到账 &e" + plugin.economy().format(row.coins)
                    + " &7(" + row.orderId + ")"));
        }
        plugin.getLogger().info("网页充值到账：" + row.playerName + " +" + row.coins + " (" + row.orderId + ")");
    }

    private static final class PayRow {
        String orderId;
        UUID uuid;
        String playerName;
        double coins;
        long amountMinor;
        String method;
        String status;
        long paidAt;
    }

    private PayRow loadPayOrder(String orderId) {
        String sql = "SELECT order_id, player_uuid, player_name, coins, amount_minor, method, status, paid_at"
                + " FROM ap_web_pay_orders WHERE order_id=?";
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    PayRow row = new PayRow();
                    row.orderId = rs.getString(1);
                    String uuidText = rs.getString(2);
                    if (uuidText != null) {
                        try {
                            row.uuid = UUID.fromString(uuidText);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    row.playerName = rs.getString(3);
                    row.coins = rs.getDouble(4);
                    row.amountMinor = rs.getLong(5);
                    row.method = rs.getString(6);
                    row.status = rs.getString(7);
                    row.paidAt = rs.getLong(8);
                    return row;
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("读取充值订单失败：" + throwable.getMessage());
        }
        return null;
    }

    // ==================================================================
    //  工具方法
    // ==================================================================

    private UUID lookupUuid(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online.getUniqueId();
            }
        }
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT uuid FROM am_balances WHERE LOWER(name)=LOWER(?) ORDER BY balance DESC LIMIT 1")) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return UUID.fromString(rs.getString(1));
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 先查在线玩家（主线程），再查余额表（可在任意线程）。 */
    private UUID resolveUuid(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        UUID online = onMain(() -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().equalsIgnoreCase(name)) {
                    return player.getUniqueId();
                }
            }
            return null;
        });
        if (online != null) {
            return online;
        }
        try (Connection connection = plugin.db().connection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT uuid FROM am_balances WHERE LOWER(name)=LOWER(?) ORDER BY balance DESC LIMIT 1")) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return UUID.fromString(rs.getString(1));
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private <T> T onMain(Callable<T> callable) {
        if (Bukkit.isPrimaryThread()) {
            try {
                return callable.call();
            } catch (Exception ex) {
                throw new RuntimeException(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage(), ex);
            }
        }
        try {
            return Bukkit.getScheduler().callSyncMethod(plugin, callable).get(10L, TimeUnit.SECONDS);
        } catch (Exception ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            throw new RuntimeException(cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage(), cause);
        }
    }

    private byte[] indexHtml() {
        byte[] cached = indexCache;
        if (cached != null) {
            return cached;
        }
        try (InputStream in = plugin.getResource("web/index.html")) {
            if (in == null) {
                return "<h1>AuroraPlus Web</h1><p>web/index.html 未打包进 jar。</p>".getBytes(StandardCharsets.UTF_8);
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;
            while ((read = in.read(chunk)) > 0) {
                buffer.write(chunk, 0, read);
            }
            byte[] data = buffer.toByteArray();
            indexCache = data;
            return data;
        } catch (Throwable throwable) {
            return ("<h1>AuroraPlus Web</h1><p>读取页面失败：" + throwable.getMessage() + "</p>").getBytes(StandardCharsets.UTF_8);
        }
    }

    private void sendJson(HttpExchange exchange, int code, Object payload) throws IOException {
        byte[] bytes = gson.toJson(payload).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(code, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> readJson(HttpExchange exchange) {
        try (InputStream in = exchange.getRequestBody()) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            int total = 0;
            while ((read = in.read(chunk)) > 0) {
                total += read;
                if (total > 131072) {
                    break;
                }
                buffer.write(chunk, 0, read);
            }
            String text = buffer.toString(StandardCharsets.UTF_8);
            if (text.isBlank()) {
                return new LinkedHashMap<>();
            }
            JsonElement element = JsonParser.parseString(text);
            if (element != null && element.isJsonObject()) {
                return gson.fromJson(element, Map.class);
            }
        } catch (Throwable ignored) {
        }
        return new LinkedHashMap<>();
    }

    private static String queryParam(HttpExchange exchange, String key) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null || query.isEmpty()) {
            return "";
        }
        for (String pair : query.split("&")) {
            int split = pair.indexOf('=');
            String k = split < 0 ? pair : pair.substring(0, split);
            if (!k.equals(key)) {
                continue;
            }
            String v = split < 0 ? "" : pair.substring(split + 1);
            try {
                return URLDecoder.decode(v, StandardCharsets.UTF_8);
            } catch (Throwable ignored) {
                return v;
            }
        }
        return "";
    }

    private static Map<String, Object> obj(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    private static Map<String, Object> ok(String message) {
        return obj("ok", true, "message", message);
    }

    private static String str(Map<String, Object> body, String key) {
        Object value = body.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private static double num(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Throwable throwable) {
            return 0.0D;
        }
    }

    private static boolean bool(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        return "true".equalsIgnoreCase(String.valueOf(value)) || "1".equals(String.valueOf(value));
    }

    private static String strip(String input) {
        if (input == null) {
            return "";
        }
        return ChatColor.stripColor(Text.color(input));
    }

    private static double round2(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }

    private static double round1(double value) {
        return Math.round(value * 10.0D) / 10.0D;
    }

    private static long startOfDay(long now) {
        java.util.Calendar calendar = java.util.Calendar.getInstance();
        calendar.setTimeInMillis(now);
        calendar.set(java.util.Calendar.HOUR_OF_DAY, 0);
        calendar.set(java.util.Calendar.MINUTE, 0);
        calendar.set(java.util.Calendar.SECOND, 0);
        calendar.set(java.util.Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    private String randomPassword() {
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
        }
        return builder.toString();
    }

    private String randomHex(int bytes) {
        byte[] data = new byte[bytes];
        random.nextBytes(data);
        StringBuilder builder = new StringBuilder();
        for (byte b : data) {
            builder.append(String.format("%02x", b));
        }
        return builder.toString();
    }
}