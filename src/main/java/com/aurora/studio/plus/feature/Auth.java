package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.util.TimeUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 内置登录系统：/register /login /changepassword /logout。
 * 没登录的人不能动、不能聊天、不能用指令、不能交互，超时踢下线。
 */
public final class Auth implements Listener, org.bukkit.command.CommandExecutor {

    private static final Set<String> ALLOWED = Set.of("/login", "/l", "/register", "/reg", "/changepassword", "/cp");

    private final AuroraPlusPlugin plugin;
    private final Map<UUID, Integer> attempts = new HashMap<>();
    private final Set<UUID> authed = new HashSet<>();
    private final Map<UUID, Long> joined = new HashMap<>();
    private final SecureRandom random = new SecureRandom();
    private BukkitTask ticker;

    public Auth(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        ensureTable();
    }

    public boolean enabled() {
        return plugin.getConfig().getBoolean("auth.enabled", true);
    }

    public boolean authed(Player player) {
        return !enabled() || authed.contains(player.getUniqueId());
    }

    public void start() {
        stop();
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 40L, 20L);
    }

    public void stop() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        authed.clear();
        joined.clear();
    }

    // ------------------------------------------------------------------
    //  数据库
    // ------------------------------------------------------------------
    private void ensureTable() {
        String sql = "CREATE TABLE IF NOT EXISTS ap_auth (uuid VARCHAR(64) PRIMARY KEY, name VARCHAR(32), "
                + "hash VARCHAR(255), salt VARCHAR(64), ip VARCHAR(64), registered BIGINT, "
                + "last_login BIGINT, attempts INT, locked_until BIGINT)";
        Connection connection = conn();
        try ( PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.executeUpdate();
        } catch (Throwable throwable) {
            plugin.getLogger().warning("创建登录表失败：" + throwable.getMessage());
        }
    }

    private record Account(String name, String hash, String salt, String ip, long registered,
                           long lastLogin, int attempts, long lockedUntil) {
    }

    private Account find(UUID uuid) {
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement("SELECT * FROM ap_auth WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet set = statement.executeQuery()) {
                if (!set.next()) {
                    return null;
                }
                return new Account(set.getString("name"), set.getString("hash"), set.getString("salt"),
                        set.getString("ip"), set.getLong("registered"), set.getLong("last_login"),
                        set.getInt("attempts"), set.getLong("locked_until"));
            }
        } catch (Throwable throwable) {
            return null;
        }
    }

    private void save(Player player, String hash, String salt, String ip) {
        long now = System.currentTimeMillis();
        Connection connection = conn();
        try {
            Account old = find(player.getUniqueId());
            if (old == null) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO ap_auth (uuid, name, hash, salt, ip, registered, last_login, attempts, locked_until) "
                                + "VALUES (?,?,?,?,?,?,?,0,0)")) {
                    statement.setString(1, player.getUniqueId().toString());
                    statement.setString(2, player.getName());
                    statement.setString(3, hash);
                    statement.setString(4, salt);
                    statement.setString(5, ip);
                    statement.setLong(6, now);
                    statement.setLong(7, now);
                    statement.executeUpdate();
                }
            } else {
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE ap_auth SET name=?, hash=?, salt=?, ip=?, last_login=?, attempts=0, locked_until=0 "
                                + "WHERE uuid=?")) {
                    statement.setString(1, player.getName());
                    statement.setString(2, hash);
                    statement.setString(3, salt);
                    statement.setString(4, ip);
                    statement.setLong(5, now);
                    statement.setString(6, player.getUniqueId().toString());
                    statement.executeUpdate();
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("保存登录信息失败：" + throwable.getMessage());
        }
    }

    private void touchLogin(Player player, String ip) {
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ap_auth SET ip=?, last_login=?, attempts=0, locked_until=0 WHERE uuid=?")) {
            statement.setString(1, ip);
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, player.getUniqueId().toString());
            statement.executeUpdate();
        } catch (Throwable ignored) {
        }
    }

    private void failAttempt(Player player, Account account) {
        int fails = account == null ? 1 : account.attempts() + 1;
        long lockUntil = 0L;
        if (fails >= plugin.getConfig().getInt("auth.max-attempts", 5)) {
            lockUntil = System.currentTimeMillis()
                    + plugin.getConfig().getInt("auth.lock-minutes", 10) * 60_000L;
            fails = 0;
        }
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ap_auth SET attempts=?, locked_until=? WHERE uuid=?")) {
            statement.setInt(1, fails);
            statement.setLong(2, lockUntil);
            statement.setString(3, player.getUniqueId().toString());
            statement.executeUpdate();
        } catch (Throwable ignored) {
        }
        if (lockUntil > 0L) {
            plugin.msg().send(player, "&c密码错误次数过多，已锁定 "
                    + plugin.getConfig().getInt("auth.lock-minutes", 10) + " 分钟。");
        } else {
            int left = plugin.getConfig().getInt("auth.max-attempts", 5) - fails;
            plugin.msg().send(player, "&c密码错误，还可以试 &e" + Math.max(left, 0) + " &c次。");
        }
    }

    // ------------------------------------------------------------------
    //  密码
    // ------------------------------------------------------------------
    private String hash(String password, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), Base64.getDecoder().decode(salt), 120_000, 256);
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return Base64.getEncoder().encodeToString(factory.generateSecret(spec).getEncoded());
        } catch (Throwable throwable) {
            return "";
        }
    }

    private String newSalt() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private String ip(Player player) {
        return player.getAddress() == null ? "?" : player.getAddress().getAddress().getHostAddress();
    }

    // ------------------------------------------------------------------
    //  指令
    // ------------------------------------------------------------------
    @Override
    public boolean onCommand(org.bukkit.command.CommandSender sender, org.bukkit.command.Command command,
                             String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c只有玩家可以使用。");
            return true;
        }
        switch (command.getName().toLowerCase()) {
            case "register" -> register(player, args);
            case "login" -> login(player, args);
            case "changepassword" -> changePassword(player, args);
            case "logout" -> logout(player);
            case "authinfo" -> info(sender, args);
            case "resetpassword" -> reset(sender, args);
            default -> {
            }
        }
        return true;
    }

    private void register(Player player, String[] args) {
        if (!enabled()) {
            plugin.msg().send(player, "&7登录系统未开启。");
            return;
        }
        if (find(player.getUniqueId()) != null) {
            plugin.msg().send(player, "&c你已经注册过了，请用 &e/login <密码>");
            return;
        }
        if (args.length < 2) {
            plugin.msg().send(player, "&c用法：&e/register <密码> <重复密码>");
            return;
        }
        int min = plugin.getConfig().getInt("auth.min-password", 6);
        if (args[0].length() < min) {
            plugin.msg().send(player, "&c密码至少 " + min + " 位。");
            return;
        }
        if (!args[0].equals(args[1])) {
            plugin.msg().send(player, "&c两次输入的密码不一致。");
            return;
        }
        String salt = newSalt();
        save(player, hash(args[0], salt), salt, ip(player));
        authed.add(player.getUniqueId());
        plugin.msg().send(player, "&a注册成功，已自动登录。");
        title(player, "&a注册成功", "&7欢迎来到服务器");
    }

    private void login(Player player, String[] args) {
        if (!enabled()) {
            return;
        }
        if (authed.contains(player.getUniqueId())) {
            plugin.msg().send(player, "&7你已经登录了。");
            return;
        }
        Account account = find(player.getUniqueId());
        if (account == null) {
            plugin.msg().send(player, "&c你还没注册，请用 &e/register <密码> <重复密码>");
            return;
        }
        if (account.lockedUntil() > System.currentTimeMillis()) {
            long left = (account.lockedUntil() - System.currentTimeMillis()) / 1000L;
            plugin.msg().send(player, "&c登录已锁定，请 &e" + left + " &c秒后再试。");
            return;
        }
        if (args.length < 1) {
            plugin.msg().send(player, "&c用法：&e/login <密码>");
            return;
        }
        if (!hash(args[0], account.salt()).equals(account.hash())) {
            failAttempt(player, account);
            return;
        }
        authed.add(player.getUniqueId());
        touchLogin(player, ip(player));
        attempts.remove(player.getUniqueId());
        plugin.msg().send(player, "&a登录成功，祝你玩得开心！");
        title(player, "&a登录成功", "&7欢迎回来，" + player.getName());
    }

    private void changePassword(Player player, String[] args) {
        Account account = find(player.getUniqueId());
        if (account == null || !authed.contains(player.getUniqueId())) {
            plugin.msg().send(player, "&c请先登录。");
            return;
        }
        if (args.length < 2) {
            plugin.msg().send(player, "&c用法：&e/changepassword <旧密码> <新密码>");
            return;
        }
        if (!hash(args[0], account.salt()).equals(account.hash())) {
            plugin.msg().send(player, "&c旧密码不正确。");
            return;
        }
        if (args[1].length() < plugin.getConfig().getInt("auth.min-password", 6)) {
            plugin.msg().send(player, "&c新密码太短。");
            return;
        }
        String salt = newSalt();
        save(player, hash(args[1], salt), salt, ip(player));
        plugin.msg().send(player, "&a密码已修改。");
    }

    private void logout(Player player) {
        authed.remove(player.getUniqueId());
        plugin.msg().send(player, "&7已退出登录，请重新 &e/login");
    }

    private void info(org.bukkit.command.CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.auth.admin")) {
            sender.sendMessage("§c没有权限。");
            return;
        }
        if (args.length < 1) {
            sender.sendMessage("§c用法：/authinfo <玩家>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        UUID uuid = target != null ? target.getUniqueId() : Bukkit.getOfflinePlayer(args[0]).getUniqueId();
        Account account = find(uuid);
        if (account == null) {
            sender.sendMessage("§7该玩家还没有注册。");
            return;
        }
        sender.sendMessage("§6===== 账号信息 =====");
        sender.sendMessage("§7玩家：§f" + account.name());
        sender.sendMessage("§7注册：§f" + TimeUtil.dateTime(account.registered()));
        sender.sendMessage("§7上次登录：§f" + TimeUtil.dateTime(account.lastLogin()));
        sender.sendMessage("§7最后 IP：§f" + account.ip());
        sender.sendMessage("§7失败次数：§f" + account.attempts());
    }

    private void reset(org.bukkit.command.CommandSender sender, String[] args) {
        if (!sender.hasPermission("auroraplus.auth.admin")) {
            sender.sendMessage("§c没有权限。");
            return;
        }
        if (args.length < 2) {
            sender.sendMessage("§c用法：/resetpassword <玩家> <新密码>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        UUID uuid = target != null ? target.getUniqueId() : Bukkit.getOfflinePlayer(args[0]).getUniqueId();
        Account account = find(uuid);
        if (account == null) {
            sender.sendMessage("§7该玩家还没有注册。");
            return;
        }
        String salt = newSalt();
        Connection connection = conn();
        try (
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE ap_auth SET hash=?, salt=?, attempts=0, locked_until=0 WHERE uuid=?")) {
            statement.setString(1, hash(args[1], salt));
            statement.setString(2, salt);
            statement.setString(3, uuid.toString());
            statement.executeUpdate();
        } catch (Throwable throwable) {
            sender.sendMessage("§c重置失败：" + throwable.getMessage());
            return;
        }
        if (target != null) {
            authed.remove(target.getUniqueId());
            plugin.msg().send(target, "&e管理员重置了你的密码，请用 /login 重新登录。");
        }
        sender.sendMessage("§a已重置 " + account.name() + " 的密码。");
    }

    // ------------------------------------------------------------------
    //  限制
    // ------------------------------------------------------------------
    private void title(Player player, String main, String sub) {
        if (!plugin.getConfig().getBoolean("auth.title", true)) {
            return;
        }
        player.showTitle(Title.title(
                LegacyComponentSerializer.legacyAmpersand().deserialize(main),
                LegacyComponentSerializer.legacyAmpersand().deserialize(sub),
                Title.Times.times(java.time.Duration.ofMillis(300), java.time.Duration.ofSeconds(3),
                        java.time.Duration.ofMillis(500))));
    }

    private void prompt(Player player) {
        Account account = find(player.getUniqueId());
        if (account == null) {
            plugin.msg().send(player, "&e你还没有注册，请用 &a/register <密码> <重复密码> &e注册。");
            title(player, "&e请先注册", "&7/register 密码 密码");
        } else {
            plugin.msg().send(player, "&e请先登录：&a/login <密码>");
            title(player, "&e请先登录", "&7/login 密码");
        }
    }

    private void tick() {
        if (!enabled()) {
            return;
        }
        int timeout = plugin.getConfig().getInt("auth.timeout-seconds", 90);
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (authed.contains(player.getUniqueId())) {
                continue;
            }
            Long since = joined.get(player.getUniqueId());
            if (since == null) {
                joined.put(player.getUniqueId(), now);
                continue;
            }
            if (timeout > 0 && now - since > timeout * 1000L) {
                if (plugin.getConfig().getBoolean("auth.kick-on-timeout", true)) {
                    player.kick(LegacyComponentSerializer.legacyAmpersand()
                            .deserialize("&c登录超时，请重新进入服务器。"));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (!enabled()) {
            return;
        }
        Player player = event.getPlayer();
        joined.put(player.getUniqueId(), System.currentTimeMillis());
        Account account = find(player.getUniqueId());
        boolean auto = account != null
                && plugin.getConfig().getBoolean("auth.auto-login-ip", true)
                && account.ip() != null
                && account.ip().equals(ip(player))
                && System.currentTimeMillis() - account.lastLogin()
                < plugin.getConfig().getInt("auth.session-minutes", 30) * 60_000L;
        if (auto) {
            authed.add(player.getUniqueId());
            plugin.msg().send(player, "&a自动登录成功（同 IP 会话有效）。");
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !authed.contains(player.getUniqueId())) {
                prompt(player);
            }
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        authed.remove(uuid);
        joined.remove(uuid);
        attempts.remove(uuid);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        if (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ()) {
            event.setTo(event.getFrom().setDirection(event.getTo().getDirection()));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        plugin.msg().send(event.getPlayer(), "&c请先登录再聊天。");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        String first = event.getMessage().split(" ")[0].toLowerCase();
        if (ALLOWED.contains(first)) {
            return;
        }
        event.setCancelled(true);
        plugin.msg().send(event.getPlayer(), "&c请先登录再使用指令。");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        if (event.getClickedBlock() != null && event.getClickedBlock().getType() == Material.AIR) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (!enabled() || authed.contains(event.getPlayer().getUniqueId())) {
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (!enabled() || !(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!authed.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!enabled() || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!authed.contains(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private Connection conn() {
        try {
            return plugin.db().connection();
        } catch (Throwable throwable) {
            throw new IllegalStateException(throwable);
        }
    }

}