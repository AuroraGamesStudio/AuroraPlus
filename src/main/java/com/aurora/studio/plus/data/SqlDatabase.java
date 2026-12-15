package com.aurora.studio.plus.data;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.MarketCategory;
import com.aurora.studio.plus.model.MarketRecord;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.model.SignShop;
import com.aurora.studio.plus.model.BankAccount;
import com.aurora.studio.plus.model.Loan;
import com.aurora.studio.plus.model.LoanRequest;
import com.aurora.studio.plus.model.LoanTeam;
import com.aurora.studio.plus.model.LotteryRound;
import com.aurora.studio.plus.model.LotteryTicket;
import com.aurora.studio.plus.model.Stock;
import com.aurora.studio.plus.model.StockHolding;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 市场数据访问层，同一套 SQL 同时适配 SQLite 与 MySQL。
 * 所有方法都在同步块中执行，保证单条连接上的读写顺序。
 */
public final class SqlDatabase {

    private final AuroraPlusPlugin plugin;
    private Connection connection;
    /** SQLITE / MYSQL / H2；H2 是纯 Java 兜底，给 Android 这类不能 dlopen 原生库的环境用。 */
    private String dialect = "SQLITE";

    public SqlDatabase(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void connect() throws Exception {
        FileConfiguration config = plugin.getConfig();
        String type = config.getString("database.type", "AUTO").toUpperCase();

        if ("MYSQL".equals(type)) {
            connectMysql(config);
            this.dialect = "MYSQL";
        } else if ("H2".equals(type)) {
            connectH2();
            this.dialect = "H2";
        } else {
            try {
                connectSqlite();
                this.dialect = "SQLITE";
            } catch (Throwable throwable) {
                if (!config.getBoolean("database.fallback-to-h2", true)) {
                    throw throwable;
                }
                plugin.getLogger().warning("SQLite 原生库加载失败（" + describe(throwable)
                        + "），自动切换到纯 Java 的 H2 存储（数据文件 market.mv.db）。");
                closeQuietly();
                connectH2();
                this.dialect = "H2";
            }
        }

        createTables();
        plugin.getLogger().info("数据库已连接：" + dialectName());
    }

    private void connectMysql(FileConfiguration config) throws Exception {
        String host = config.getString("database.mysql.host", "127.0.0.1");
        int port = config.getInt("database.mysql.port", 3306);
        String database = config.getString("database.mysql.database", "auroramarket");
        String username = config.getString("database.mysql.username", "root");
        String password = config.getString("database.mysql.password", "");
        String params = config.getString("database.mysql.parameters",
                "useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai");

        Class.forName("com.mysql.cj.jdbc.Driver");
        try (Connection root = DriverManager.getConnection(
                "jdbc:mysql://" + host + ":" + port + "/?" + params, username, password);
             Statement statement = root.createStatement()) {
            statement.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + database
                    + "` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
        } catch (SQLException ignored) {
            plugin.getLogger().info("自动创建 MySQL 数据库失败（可能已存在或无权限），继续尝试连接。");
        }

        this.connection = DriverManager.getConnection(
                "jdbc:mysql://" + host + ":" + port + "/" + database + "?" + params, username, password);
    }

    private void connectSqlite() throws Exception {
        Class.forName("org.sqlite.JDBC");
        File folder = plugin.getDataFolder();
        if (!folder.exists() && !folder.mkdirs()) {
            throw new SQLException("无法创建插件数据目录：" + folder.getAbsolutePath());
        }
        File file = new File(folder, "market.db");
        this.connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA busy_timeout=5000");
            statement.execute("PRAGMA synchronous=NORMAL");
        }
    }

    private void connectH2() throws Exception {
        Class.forName("org.h2.Driver");
        File folder = plugin.getDataFolder();
        if (!folder.exists() && !folder.mkdirs()) {
            throw new SQLException("无法创建插件数据目录：" + folder.getAbsolutePath());
        }
        File file = new File(folder, "market");
        this.connection = DriverManager.getConnection("jdbc:h2:file:" + file.getAbsolutePath()
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE"
                + ";DB_CLOSE_ON_EXIT=FALSE;TRACE_LEVEL_FILE=0", "aurora", "aurora");
    }

    private void closeQuietly() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ignored) {
            // 关不掉就算了，接下来用新连接
        }
        this.connection = null;
    }

    private static String describe(Throwable throwable) {
        Throwable t = throwable;
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        while (t != null && depth < 4) {
            if (sb.length() > 0) {
                sb.append(" <- ");
            }
            sb.append(t.getClass().getSimpleName());
            if (t.getMessage() != null) {
                String m = t.getMessage().replace('\n', ' ');
                sb.append(": ").append(m.length() > 120 ? m.substring(0, 120) : m);
            }
            t = t.getCause();
            depth++;
        }
        return sb.toString();
    }

    private String dialectName() {
        if ("MYSQL".equals(dialect)) {
            return "MySQL";
        }
        if ("H2".equals(dialect)) {
            return "H2（纯 Java，无需原生库）";
        }
        return "SQLite";
    }

    private void createTables() throws SQLException {
        String idColumn = mysqlMode() ? "BIGINT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        // MySQL 的 TEXT 只有 64KB，装满 NBT 的潜影盒 Base64 会超限，改用 MEDIUMTEXT
        String textColumn = mysqlMode() ? "MEDIUMTEXT" : "TEXT";
        String suffix = mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";

        execute("CREATE TABLE IF NOT EXISTS am_listings ("
                + "id " + idColumn + ","
                + "seller_uuid VARCHAR(36) NOT NULL,"
                + "seller_name VARCHAR(32) NOT NULL,"
                + "item_data " + textColumn + " NOT NULL,"
                + "item_name VARCHAR(128) NOT NULL,"
                + "amount INT NOT NULL,"
                + "price DOUBLE NOT NULL,"
                + "category VARCHAR(24) NOT NULL,"
                + "listed_at BIGINT NOT NULL,"
                + "expires_at BIGINT NOT NULL,"
                + "status VARCHAR(16) NOT NULL,"
                + "mode VARCHAR(8) DEFAULT 'MARKET',"
                + "bid DOUBLE DEFAULT 0,"
                + "bidder_uuid VARCHAR(36),"
                + "bidder_name VARCHAR(32),"
                + "buyout DOUBLE DEFAULT 0,"
                + "currency VARCHAR(16) DEFAULT 'INTERNAL',"
                + "buyer_uuid VARCHAR(36),"
                + "buyer_name VARCHAR(32),"
                + "sold_at BIGINT DEFAULT 0"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_mailbox ("
                + "id " + idColumn + ","
                + "owner_uuid VARCHAR(36) NOT NULL,"
                + "type VARCHAR(8) NOT NULL,"
                + "payload " + textColumn + ","
                + "amount DOUBLE DEFAULT 0,"
                + "currency VARCHAR(16) DEFAULT 'INTERNAL',"
                + "created_at BIGINT NOT NULL,"
                + "note VARCHAR(255)"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS ap_econ_log ("
                + "id " + idColumn + ","
                + "uuid VARCHAR(36) NOT NULL,"
                + "name VARCHAR(32),"
                + "delta DOUBLE NOT NULL,"
                + "balance_after DOUBLE NOT NULL,"
                + "reason VARCHAR(128),"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_balances ("
                + "uuid VARCHAR(36) PRIMARY KEY,"
                + "name VARCHAR(32),"
                + "balance DOUBLE NOT NULL"
                + ")" + (mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : ""));

        execute("CREATE TABLE IF NOT EXISTS am_records ("
                + "id " + idColumn + ","
                + "type VARCHAR(16) NOT NULL,"
                + "actor_uuid VARCHAR(36),"
                + "actor_name VARCHAR(32),"
                + "target_uuid VARCHAR(36),"
                + "target_name VARCHAR(32),"
                + "item_name VARCHAR(128),"
                + "amount INT DEFAULT 0,"
                + "money DOUBLE DEFAULT 0,"
                + "currency VARCHAR(16) DEFAULT 'INTERNAL',"
                + "created_at BIGINT NOT NULL,"
                + "note VARCHAR(255)"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_signshops ("
                + "id " + idColumn + ","
                + "world VARCHAR(64) NOT NULL,"
                + "x INT NOT NULL,"
                + "y INT NOT NULL,"
                + "z INT NOT NULL,"
                + "owner_uuid VARCHAR(36) NOT NULL,"
                + "owner_name VARCHAR(32),"
                + "item_data " + textColumn + ","
                + "item_name VARCHAR(128),"
                + "amount INT DEFAULT 0,"
                + "price DOUBLE DEFAULT 0,"
                + "currency VARCHAR(16) DEFAULT 'INTERNAL',"
                + "active INT DEFAULT 1,"
                + "created_at BIGINT"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_stocks ("
                + "symbol VARCHAR(16) PRIMARY KEY,"
                + "name VARCHAR(64) NOT NULL,"
                + "price DOUBLE NOT NULL,"
                + "base_price DOUBLE NOT NULL,"
                + "volatility DOUBLE DEFAULT 0.03,"
                + "drift DOUBLE DEFAULT 0,"
                + "enabled INT DEFAULT 1,"
                + "updated_at BIGINT"
                + ")" + (mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : ""));

        execute("CREATE TABLE IF NOT EXISTS am_stock_history ("
                + "id " + idColumn + ","
                + "symbol VARCHAR(16) NOT NULL,"
                + "price DOUBLE NOT NULL,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_stock_holdings ("
                + "uuid VARCHAR(36) NOT NULL,"
                + "symbol VARCHAR(16) NOT NULL,"
                + "shares BIGINT DEFAULT 0,"
                + "avg_cost DOUBLE DEFAULT 0,"
                + "PRIMARY KEY(uuid, symbol)"
                + ")" + (mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : ""));

        createIndex("idx_listings_status", "CREATE INDEX idx_listings_status ON am_listings(status)");
        createIndex("idx_listings_category", "CREATE INDEX idx_listings_category ON am_listings(category)");
        createIndex("idx_listings_seller", "CREATE INDEX idx_listings_seller ON am_listings(seller_uuid)");
        createIndex("idx_mailbox_owner", "CREATE INDEX idx_mailbox_owner ON am_mailbox(owner_uuid)");

        execute("CREATE TABLE IF NOT EXISTS am_bank_accounts ("
                + "uuid VARCHAR(36) PRIMARY KEY,"
                + "name VARCHAR(32),"
                + "balance DOUBLE DEFAULT 0,"
                + "credit_limit DOUBLE DEFAULT 1000,"
                + "credit_debt DOUBLE DEFAULT 0,"
                + "credit_score INT DEFAULT 600,"
                + "card_number VARCHAR(24),"
                + "last_interest BIGINT DEFAULT 0,"
                + "last_credit_interest BIGINT DEFAULT 0,"
                + "blacklisted INT DEFAULT 0,"
                + "created_at BIGINT NOT NULL"
                + ")" + (mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : ""));

        execute("CREATE TABLE IF NOT EXISTS am_loans ("
                + "id " + idColumn + ","
                + "borrower_uuid VARCHAR(36) NOT NULL,"
                + "borrower_name VARCHAR(32) NOT NULL,"
                + "lender_uuid VARCHAR(36),"
                + "lender_name VARCHAR(32),"
                + "principal DOUBLE NOT NULL,"
                + "remaining DOUBLE NOT NULL,"
                + "rate DOUBLE DEFAULT 0,"
                + "due_at BIGINT NOT NULL,"
                + "status VARCHAR(12) NOT NULL,"
                + "team_id BIGINT DEFAULT 0,"
                + "overdue_at BIGINT DEFAULT 0,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_loan_teams ("
                + "id " + idColumn + ","
                + "name VARCHAR(32) NOT NULL UNIQUE,"
                + "type VARCHAR(8) NOT NULL,"
                + "owner_uuid VARCHAR(36) NOT NULL,"
                + "owner_name VARCHAR(32) NOT NULL,"
                + "pool DOUBLE DEFAULT 0,"
                + "rate DOUBLE DEFAULT 0.08,"
                + "days INT DEFAULT 7,"
                + "penalty_rate DOUBLE DEFAULT 0.1,"
                + "min_credit INT DEFAULT 550,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_loan_team_members ("
                + "team_id BIGINT NOT NULL,"
                + "uuid VARCHAR(36) NOT NULL,"
                + "name VARCHAR(32) NOT NULL,"
                + "role VARCHAR(8) NOT NULL,"
                + "joined_at BIGINT NOT NULL,"
                + "PRIMARY KEY(team_id, uuid)"
                + ")" + (mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : ""));

        execute("CREATE TABLE IF NOT EXISTS am_loan_requests ("
                + "id " + idColumn + ","
                + "borrower_uuid VARCHAR(36) NOT NULL,"
                + "borrower_name VARCHAR(32) NOT NULL,"
                + "amount DOUBLE NOT NULL,"
                + "rate DOUBLE DEFAULT 0,"
                + "days INT DEFAULT 7,"
                + "status VARCHAR(12) NOT NULL,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_lottery_rounds ("
                + "id " + idColumn + ","
                + "pot DOUBLE DEFAULT 0,"
                + "winning_number INT DEFAULT -1,"
                + "status VARCHAR(8) NOT NULL,"
                + "created_at BIGINT NOT NULL,"
                + "drawn_at BIGINT DEFAULT 0"
                + ")" + suffix);

        execute("CREATE TABLE IF NOT EXISTS am_lottery_tickets ("
                + "id " + idColumn + ","
                + "owner_uuid VARCHAR(36) NOT NULL,"
                + "owner_name VARCHAR(32) NOT NULL,"
                + "ticket_number INT NOT NULL,"
                + "round_id BIGINT NOT NULL,"
                + "created_at BIGINT NOT NULL"
                + ")" + suffix);

        createIndex("idx_loans_borrower", "CREATE INDEX idx_loans_borrower ON am_loans(borrower_uuid)");
        createIndex("idx_loans_lender", "CREATE INDEX idx_loans_lender ON am_loans(lender_uuid)");
        createIndex("idx_loans_status", "CREATE INDEX idx_loans_status ON am_loans(status)");
        createIndex("idx_requests_status", "CREATE INDEX idx_requests_status ON am_loan_requests(status)");
        createIndex("idx_team_members", "CREATE INDEX idx_team_members ON am_loan_team_members(uuid)");
        createIndex("idx_loans_team", "CREATE INDEX idx_loans_team ON am_loans(team_id)");
        createIndex("idx_tickets_round", "CREATE INDEX idx_tickets_round ON am_lottery_tickets(round_id)");
        createIndex("idx_tickets_owner", "CREATE INDEX idx_tickets_owner ON am_lottery_tickets(owner_uuid)");
        createIndex("idx_stock_history_symbol", "CREATE INDEX idx_stock_history_symbol ON am_stock_history(symbol)");
        createIndex("idx_records_actor", "CREATE INDEX idx_records_actor ON am_records(actor_uuid)");
        createIndex("idx_signshops_owner", "CREATE INDEX idx_signshops_owner ON am_signshops(owner_uuid)");
        migrateAuctionColumns();
        migrateFinanceColumns();
        migrateTextColumns();
    }

    /** 兼容早期版本的数据库文件：缺少拍卖列时自动补上。 */
    private void migrateAuctionColumns() {
        addColumn("am_listings", "mode", "VARCHAR(8) DEFAULT 'MARKET'");
        addColumn("am_listings", "bid", "DOUBLE DEFAULT 0");
        addColumn("am_listings", "bidder_uuid", "VARCHAR(36)");
        addColumn("am_listings", "bidder_name", "VARCHAR(32)");
        addColumn("am_listings", "buyout", "DOUBLE DEFAULT 0");
        addColumn("am_listings", "currency", "VARCHAR(16) DEFAULT 'INTERNAL'");
        addColumn("am_mailbox", "currency", "VARCHAR(16) DEFAULT 'INTERNAL'");
    }

    /** 兼容 1.3.0 早期测试库：补齐金融列。 */
    private void migrateFinanceColumns() {
        addColumn("am_bank_accounts", "blacklisted", "INT DEFAULT 0");
        addColumn("am_loans", "team_id", "BIGINT DEFAULT 0");
        addColumn("am_loans", "overdue_at", "BIGINT DEFAULT 0");
    }

    /** MySQL 旧库：把 64KB 的 TEXT 扩成 MEDIUMTEXT，避免大 NBT 物品写入失败。 */
    private void migrateTextColumns() {
        if (!"MYSQL".equals(dialect)) {
            return;
        }
        alterColumn("am_listings", "item_data", "MEDIUMTEXT NOT NULL");
        alterColumn("am_mailbox", "payload", "MEDIUMTEXT");
        alterColumn("am_signshops", "item_data", "MEDIUMTEXT");
    }

    private void alterColumn(String table, String column, String type) {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " MODIFY COLUMN " + column + " " + type);
        } catch (SQLException ignored) {
            // 表不存在或列已符合要求
        }
    }

    private void addColumn(String table, String column, String type) {
        try (Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        } catch (SQLException ignored) {
            // 列已存在
        }
    }

    private void createIndex(String name, String sql) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        } catch (SQLException ignored) {
            // 索引已存在（MySQL 不支持 IF NOT EXISTS）时忽略
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /** 供社交/领地等扩展模块复用同一条连接（调用方需对本实例加锁）。 */
    public Connection connection() throws SQLException {
        final Connection real = conn();
        return (Connection) java.lang.reflect.Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, method, args) -> {
                    if ("close".equals(method.getName())) {
                        return null;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException exception) {
                        throw exception.getTargetException();
                    }
                });
    }

    public boolean mysqlMode() {
        return "MYSQL".equals(dialect) || "H2".equals(dialect);
    }

    public String dialect() {
        return dialect;
    }

    private Connection conn() throws SQLException {
        try {
            if (connection == null || connection.isClosed() || (!"SQLITE".equals(dialect) && !connection.isValid(3))) {
                connect();
            }
        } catch (SQLException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new SQLException("数据库重连失败", ex);
        }
        return connection;
    }

    // ------------------------------------------------------------------
    // 挂单
    // ------------------------------------------------------------------

    public synchronized long insertListing(Listing listing) {
        String sql = "INSERT INTO am_listings(seller_uuid, seller_name, item_data, item_name, amount, price,"
                + " category, listed_at, expires_at, status, mode, bid, bidder_uuid, bidder_name, buyout,"
                + " currency, buyer_uuid, buyer_name, sold_at)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, listing.sellerUuid().toString());
            ps.setString(2, listing.sellerName());
            ps.setString(3, listing.itemData());
            ps.setString(4, listing.itemName());
            ps.setInt(5, listing.amount());
            ps.setDouble(6, listing.price());
            ps.setString(7, listing.category().name());
            ps.setLong(8, listing.listedAt());
            ps.setLong(9, listing.expiresAt());
            ps.setString(10, listing.status().name());
            ps.setString(11, listing.mode().name());
            ps.setDouble(12, listing.bid());
            ps.setString(13, listing.bidderUuid() == null ? null : listing.bidderUuid().toString());
            ps.setString(14, listing.bidderName());
            ps.setDouble(15, listing.buyout());
            ps.setString(16, listing.currency());
            ps.setString(17, listing.buyerUuid() == null ? null : listing.buyerUuid().toString());
            ps.setString(18, listing.buyerName());
            ps.setLong(19, listing.soldAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    listing.id(keys.getLong(1));
                }
            }
            return listing.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入挂单失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized Listing findListing(long id) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_listings WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapListing(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取挂单失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<Listing> query(String category, String keyword, String mode,
                                            String sort, int offset, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM am_listings WHERE status = 'ACTIVE' AND expires_at > ? AND mode = ?");
        List<Object> params = new ArrayList<>();
        params.add(System.currentTimeMillis());
        params.add(mode == null ? "MARKET" : mode);

        if (category != null && !category.isEmpty() && !"ALL".equalsIgnoreCase(category)) {
            sql.append(" AND category = ?");
            params.add(category.toUpperCase(Locale.ROOT));
        }
        if (keyword != null && !keyword.isEmpty()) {
            sql.append(" AND LOWER(item_name) LIKE ?");
            params.add("%" + keyword.toLowerCase(Locale.ROOT) + "%");
        }
        sql.append(" ORDER BY ").append(sort).append(" LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);

        List<Listing> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(sql.toString())) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapListing(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("查询挂单失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int count(String category, String keyword, String mode) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM am_listings WHERE status = 'ACTIVE' AND expires_at > ? AND mode = ?");
        List<Object> params = new ArrayList<>();
        params.add(System.currentTimeMillis());
        params.add(mode == null ? "MARKET" : mode);
        if (category != null && !category.isEmpty() && !"ALL".equalsIgnoreCase(category)) {
            sql.append(" AND category = ?");
            params.add(category.toUpperCase(Locale.ROOT));
        }
        if (keyword != null && !keyword.isEmpty()) {
            sql.append(" AND LOWER(item_name) LIKE ?");
            params.add("%" + keyword.toLowerCase(Locale.ROOT) + "%");
        }
        try (PreparedStatement ps = conn().prepareStatement(sql.toString())) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计挂单失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized List<Listing> bySeller(UUID seller, int offset, int limit) {
        List<Listing> result = new ArrayList<>();
        String sql = "SELECT * FROM am_listings WHERE seller_uuid = ? AND status = 'ACTIVE'"
                + " ORDER BY listed_at DESC LIMIT ? OFFSET ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, seller.toString());
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapListing(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取玩家挂单失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int countBySeller(UUID seller) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_listings WHERE seller_uuid = ? AND status = 'ACTIVE'")) {
            ps.setString(1, seller.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计玩家挂单失败：" + ex.getMessage());
        }
        return 0;
    }

    /** 标记售出，返回 false 表示这条挂单已经被别人抢先买走。 */
    public synchronized boolean markSold(long id, UUID buyer, String buyerName, long time) {
        String sql = "UPDATE am_listings SET status = 'SOLD', buyer_uuid = ?, buyer_name = ?, sold_at = ?"
                + " WHERE id = ? AND status = 'ACTIVE'";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, buyer.toString());
            ps.setString(2, buyerName);
            ps.setLong(3, time);
            ps.setLong(4, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新挂单状态失败：" + ex.getMessage());
            return false;
        }
    }

    public synchronized boolean setStatus(long id, Listing.Status status) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_listings SET status = ? WHERE id = ? AND status = 'ACTIVE'")) {
            ps.setString(1, status.name());
            ps.setLong(2, id);
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新挂单状态失败：" + ex.getMessage());
            return false;
        }
    }

    public synchronized List<Listing> expired(long now) {
        List<Listing> result = new ArrayList<>();
        String sql = "SELECT * FROM am_listings WHERE status = 'ACTIVE' AND expires_at <= ? LIMIT 200";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setLong(1, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapListing(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取过期挂单失败：" + ex.getMessage());
        }
        return result;
    }

    /** 更新最高出价（带乐观校验，只有当前价仍低于新价时才写入）。 */
    public synchronized boolean updateBid(long id, double bid, UUID bidder, String bidderName,
                                          long newExpires, double expectedHigherThan) {
        String sql = "UPDATE am_listings SET bid = ?, bidder_uuid = ?, bidder_name = ?, expires_at = ?"
                + " WHERE id = ? AND status = 'ACTIVE' AND bid < ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setDouble(1, bid);
            ps.setString(2, bidder.toString());
            ps.setString(3, bidderName);
            ps.setLong(4, newExpires);
            ps.setLong(5, id);
            ps.setDouble(6, expectedHigherThan);
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新出价失败：" + ex.getMessage());
            return false;
        }
    }

    /** 延长拍卖结束时间（防狙击）。 */
    public synchronized void extendExpiry(long id, long newExpires) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_listings SET expires_at = ? WHERE id = ? AND status = 'ACTIVE'")) {
            ps.setLong(1, newExpires);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("延长拍卖时间失败：" + ex.getMessage());
        }
    }

    /** 清理过时的历史记录（已售出、已过期、已下架），返回删除条数。 */
    public synchronized int purgeHistory(long before) {
        String sql = "DELETE FROM am_listings WHERE status <> 'ACTIVE' AND listed_at < ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setLong(1, before);
            return ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("清理历史记录失败：" + ex.getMessage());
            return 0;
        }
    }

    public synchronized int totalActive() {        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_listings WHERE status = 'ACTIVE'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计在售数量失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized int totalSold() {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_listings WHERE status = 'SOLD'");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计成交数量失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized double revenue(UUID seller) {
        return sum("SELECT SUM(price) FROM am_listings WHERE status = 'SOLD' AND seller_uuid = ?", seller);
    }

    public synchronized double spent(UUID buyer) {
        return sum("SELECT SUM(price) FROM am_listings WHERE status = 'SOLD' AND buyer_uuid = ?", buyer);
    }

    private double sum(String sql, UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计金额失败：" + ex.getMessage());
        }
        return 0.0D;
    }

    // ------------------------------------------------------------------
    // 邮箱
    // ------------------------------------------------------------------

    public synchronized long insertMailbox(MailboxEntry entry) {
        String sql = "INSERT INTO am_mailbox(owner_uuid, type, payload, amount, currency, created_at, note)"
                + " VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, entry.owner().toString());
            ps.setString(2, entry.type().name());
            ps.setString(3, entry.payload());
            ps.setDouble(4, entry.amount());
            ps.setString(5, entry.currency());
            ps.setLong(6, entry.createdAt());
            ps.setString(7, entry.note());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    entry.id(keys.getLong(1));
                }
            }
            return entry.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入邮箱失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized List<MailboxEntry> mailbox(UUID owner, int offset, int limit) {
        List<MailboxEntry> result = new ArrayList<>();
        String sql = "SELECT * FROM am_mailbox WHERE owner_uuid = ? ORDER BY created_at ASC LIMIT ? OFFSET ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, owner.toString());
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapMailbox(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取邮箱失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized List<MailboxEntry> allMailbox(UUID owner) {
        List<MailboxEntry> result = new ArrayList<>();
        String sql = "SELECT * FROM am_mailbox WHERE owner_uuid = ? ORDER BY created_at ASC";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapMailbox(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取邮箱失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int countMailbox(UUID owner) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_mailbox WHERE owner_uuid = ?")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计邮箱失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized MailboxEntry findMailbox(long id, UUID owner) {
        String sql = "SELECT * FROM am_mailbox WHERE id = ? AND owner_uuid = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setString(2, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapMailbox(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取邮件失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized boolean deleteMailbox(long id, UUID owner) {
        String sql = "DELETE FROM am_mailbox WHERE id = ? AND owner_uuid = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setString(2, owner.toString());
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            plugin.getLogger().warning("删除邮件失败：" + ex.getMessage());
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 内置经济
    // ------------------------------------------------------------------

    /** 记录一笔经济流水（正数为收入，负数为支出）。 */
    public synchronized void logEconomy(UUID uuid, String name, double delta, double balanceAfter, String reason) {
        if (uuid == null) {
            return;
        }
        String holder = name;
        if (holder == null || holder.isEmpty() || holder.equals("?")) {
            try (PreparedStatement lookup = conn().prepareStatement(
                    "SELECT name FROM am_balances WHERE uuid = ?")) {
                lookup.setString(1, uuid.toString());
                try (ResultSet rs = lookup.executeQuery()) {
                    if (rs.next() && rs.getString(1) != null) {
                        holder = rs.getString(1);
                    }
                }
            } catch (SQLException ignored) {
            }
        }
        if (holder == null || holder.isEmpty()) {
            holder = "?";
        }
        try (PreparedStatement ps = conn().prepareStatement(
                "INSERT INTO ap_econ_log (uuid, name, delta, balance_after, reason, created_at) VALUES (?,?,?,?,?,?)")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, holder);
            ps.setDouble(3, delta);
            ps.setDouble(4, balanceAfter);
            ps.setString(5, reason == null ? "" : (reason.length() > 120 ? reason.substring(0, 120) : reason));
            ps.setLong(6, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入经济流水失败：" + ex.getMessage());
        }
    }

    /** 读取经济流水：[name, delta, balance_after, reason, created_at]，uuid 为 null 时读全服。 */
    public synchronized List<Object[]> economyLog(UUID uuid, int limit) {
        List<Object[]> rows = new ArrayList<>();
        String sql = uuid == null
                ? "SELECT name, delta, balance_after, reason, created_at FROM ap_econ_log ORDER BY id DESC LIMIT ?"
                : "SELECT name, delta, balance_after, reason, created_at FROM ap_econ_log WHERE uuid = ? ORDER BY id DESC LIMIT ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            if (uuid == null) {
                ps.setInt(1, Math.max(1, limit));
            } else {
                ps.setString(1, uuid.toString());
                ps.setInt(2, Math.max(1, limit));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new Object[]{rs.getString(1), rs.getDouble(2), rs.getDouble(3),
                            rs.getString(4), rs.getLong(5)});
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取经济流水失败：" + ex.getMessage());
        }
        return rows;
    }

    /** 财富排行：返回 [uuid, name, balance]，按余额降序。 */
    public synchronized List<Object[]> topBalances(int limit) {
        List<Object[]> result = new ArrayList<>();
        String sql = "SELECT uuid, name, balance FROM am_balances ORDER BY balance DESC LIMIT ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, limit));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = null;
                    try {
                        uuid = UUID.fromString(rs.getString(1));
                    } catch (IllegalArgumentException ignored) {
                    }
                    result.add(new Object[]{uuid, rs.getString(2), rs.getDouble(3)});
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取财富排行失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized double balance(UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT balance FROM am_balances WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取余额失败：" + ex.getMessage());
        }
        return 0.0D;
    }

    public synchronized boolean hasAccount(UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT 1 FROM am_balances WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            return false;
        }
    }

    public synchronized void createAccount(UUID uuid, String name, double balance) {
        String sql = mysqlMode()
                ? "INSERT IGNORE INTO am_balances(uuid, name, balance) VALUES(?,?,?)"
                : "INSERT OR IGNORE INTO am_balances(uuid, name, balance) VALUES(?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.setDouble(3, balance);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("创建账户失败：" + ex.getMessage());
        }
    }

    public synchronized void setBalance(UUID uuid, double balance) {
        String sql = mysqlMode()
                ? "INSERT INTO am_balances(uuid, name, balance) VALUES(?,?,?)"
                  + " ON DUPLICATE KEY UPDATE balance = VALUES(balance)"
                : "INSERT INTO am_balances(uuid, name, balance) VALUES(?,?,?)"
                  + " ON CONFLICT(uuid) DO UPDATE SET balance = excluded.balance";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, null);
            ps.setDouble(3, balance);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入余额失败：" + ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // 映射
    // ------------------------------------------------------------------

    private void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            Object value = params.get(i);
            int index = i + 1;
            if (value instanceof Integer integer) {
                ps.setInt(index, integer);
            } else if (value instanceof Long longer) {
                ps.setLong(index, longer);
            } else if (value instanceof Double doubler) {
                ps.setDouble(index, doubler);
            } else {
                ps.setString(index, String.valueOf(value));
            }
        }
    }

    private String getStringSafe(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException ex) {
            return null;
        }
    }

    private double getDoubleSafe(ResultSet rs, String column) {
        try {
            return rs.getDouble(column);
        } catch (SQLException ex) {
            return 0.0D;
        }
    }

    private Listing mapListing(ResultSet rs) throws SQLException {
        Listing listing = new Listing();
        listing.id(rs.getLong("id"));
        String sellerUuid = rs.getString("seller_uuid");
        listing.sellerUuid(sellerUuid == null ? new UUID(0L, 0L) : UUID.fromString(sellerUuid));
        listing.sellerName(rs.getString("seller_name"));
        listing.itemData(rs.getString("item_data"));
        listing.itemName(rs.getString("item_name"));
        listing.amount(rs.getInt("amount"));
        listing.price(rs.getDouble("price"));
        listing.category(MarketCategory.byName(rs.getString("category")));
        listing.listedAt(rs.getLong("listed_at"));
        listing.expiresAt(rs.getLong("expires_at"));
        listing.status(Listing.Status.byName(rs.getString("status")));
        listing.mode(Listing.Mode.byName(getStringSafe(rs, "mode")));
        listing.bid(getDoubleSafe(rs, "bid"));
        String bidderUuid = getStringSafe(rs, "bidder_uuid");
        listing.bidderUuid(bidderUuid == null || bidderUuid.isEmpty() ? null : UUID.fromString(bidderUuid));
        listing.bidderName(getStringSafe(rs, "bidder_name"));
        listing.buyout(getDoubleSafe(rs, "buyout"));
        listing.currency(getStringSafe(rs, "currency"));
        String buyerUuid = rs.getString("buyer_uuid");
        listing.buyerUuid(buyerUuid == null || buyerUuid.isEmpty() ? null : UUID.fromString(buyerUuid));
        listing.buyerName(rs.getString("buyer_name"));
        listing.soldAt(rs.getLong("sold_at"));
        return listing;
    }

    private MailboxEntry mapMailbox(ResultSet rs) throws SQLException {        MailboxEntry entry = new MailboxEntry();
        entry.id(rs.getLong("id"));
        entry.owner(UUID.fromString(rs.getString("owner_uuid")));
        entry.type(MailboxEntry.Type.byName(rs.getString("type")));
        entry.payload(rs.getString("payload"));
        entry.amount(rs.getDouble("amount"));
        String currency = getStringSafe(rs, "currency");
        entry.currency(currency == null ? "INTERNAL" : currency);
        entry.createdAt(rs.getLong("created_at"));
        entry.note(rs.getString("note"));
        return entry;
    }

    // ------------------------------------------------------------------
    // 操作记录
    // ------------------------------------------------------------------

    public synchronized long insertRecord(MarketRecord record) {
        String sql = "INSERT INTO am_records(type, actor_uuid, actor_name, target_uuid, target_name,"
                + " item_name, amount, money, currency, created_at, note)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, record.type().name());
            ps.setString(2, record.actorUuid() == null ? null : record.actorUuid().toString());
            ps.setString(3, record.actorName());
            ps.setString(4, record.targetUuid() == null ? null : record.targetUuid().toString());
            ps.setString(5, record.targetName());
            ps.setString(6, record.itemName());
            ps.setInt(7, record.amount());
            ps.setDouble(8, record.money());
            ps.setString(9, record.currency());
            ps.setLong(10, record.createdAt());
            ps.setString(11, record.note());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    record.id(keys.getLong(1));
                }
            }
            return record.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入操作记录失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized List<MarketRecord> records(UUID uuid, int offset, int limit) {
        List<MarketRecord> result = new ArrayList<>();
        String sql = "SELECT * FROM am_records WHERE actor_uuid = ? ORDER BY created_at DESC LIMIT ? OFFSET ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, limit);
            ps.setInt(3, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRecord(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取操作记录失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized List<MarketRecord> allRecords(int offset, int limit) {
        List<MarketRecord> result = new ArrayList<>();
        String sql = "SELECT * FROM am_records ORDER BY created_at DESC LIMIT ? OFFSET ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setInt(1, limit);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRecord(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取操作记录失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int countRecords(UUID uuid) {
        return countBy("SELECT COUNT(*) FROM am_records WHERE actor_uuid = ?", uuid);
    }

    public synchronized int countAllRecords() {
        try (PreparedStatement ps = conn().prepareStatement("SELECT COUNT(*) FROM am_records");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计操作记录失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized int purgeRecords(long before) {
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM am_records WHERE created_at < ?")) {
            ps.setLong(1, before);
            return ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("清理操作记录失败：" + ex.getMessage());
            return 0;
        }
    }

    private int countBy(String sql, UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计失败：" + ex.getMessage());
        }
        return 0;
    }

    private MarketRecord mapRecord(ResultSet rs) throws SQLException {
        MarketRecord record = new MarketRecord();
        record.id(rs.getLong("id"));
        record.type(RecordType.byName(rs.getString("type")));
        String actorUuid = getStringSafe(rs, "actor_uuid");
        record.actorUuid(actorUuid == null || actorUuid.isEmpty() ? null : UUID.fromString(actorUuid));
        record.actorName(getStringSafe(rs, "actor_name"));
        String targetUuid = getStringSafe(rs, "target_uuid");
        record.targetUuid(targetUuid == null || targetUuid.isEmpty() ? null : UUID.fromString(targetUuid));
        record.targetName(getStringSafe(rs, "target_name"));
        record.itemName(getStringSafe(rs, "item_name"));
        record.amount(rs.getInt("amount"));
        record.money(rs.getDouble("money"));
        String currency = getStringSafe(rs, "currency");
        record.currency(currency == null ? "INTERNAL" : currency);
        record.createdAt(rs.getLong("created_at"));
        record.note(getStringSafe(rs, "note"));
        return record;
    }

    // ------------------------------------------------------------------
    // 商家档案
    // ------------------------------------------------------------------

    public synchronized Map<String, Double> revenueByCurrency(UUID seller) {
        return sumByCurrency("SELECT currency, SUM(price) FROM am_listings"
                + " WHERE seller_uuid = ? AND status = 'SOLD' GROUP BY currency", seller);
    }

    public synchronized Map<String, Double> spentByCurrency(UUID buyer) {
        return sumByCurrency("SELECT currency, SUM(price) FROM am_listings"
                + " WHERE buyer_uuid = ? AND status = 'SOLD' GROUP BY currency", buyer);
    }

    private Map<String, Double> sumByCurrency(String sql, UUID uuid) {
        Map<String, Double> result = new LinkedHashMap<>();
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String currency = rs.getString(1);
                    result.put(currency == null ? "INTERNAL" : currency, rs.getDouble(2));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("按货币统计失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int soldCount(UUID seller) {
        return countWhere("SELECT COUNT(*) FROM am_listings WHERE seller_uuid = ? AND status = 'SOLD'", seller);
    }

    public synchronized int boughtCount(UUID buyer) {
        return countWhere("SELECT COUNT(*) FROM am_listings WHERE buyer_uuid = ? AND status = 'SOLD'", buyer);
    }

    public synchronized int activeBySeller(UUID seller) {
        return countWhere("SELECT COUNT(*) FROM am_listings WHERE seller_uuid = ? AND status = 'ACTIVE'", seller);
    }

    public synchronized long firstListing(UUID seller) {
        String sql = "SELECT MIN(listed_at) FROM am_listings WHERE seller_uuid = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, seller.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取商家档案失败：" + ex.getMessage());
        }
        return 0L;
    }

    public synchronized List<Listing> listingsBySeller(UUID seller, int limit) {
        List<Listing> result = new ArrayList<>();
        String sql = "SELECT * FROM am_listings WHERE seller_uuid = ? AND status = 'ACTIVE'"
                + " ORDER BY listed_at DESC LIMIT ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, seller.toString());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapListing(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取商家在售商品失败：" + ex.getMessage());
        }
        return result;
    }

    private int countWhere(String sql, UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计失败：" + ex.getMessage());
        }
        return 0;
    }

    // ------------------------------------------------------------------
    // 牌子商店
    // ------------------------------------------------------------------

    public synchronized long insertSignShop(SignShop shop) {
        String sql = "INSERT INTO am_signshops(world, x, y, z, owner_uuid, owner_name, item_data, item_name,"
                + " amount, price, currency, active, created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, shop.world());
            ps.setInt(2, shop.x());
            ps.setInt(3, shop.y());
            ps.setInt(4, shop.z());
            ps.setString(5, shop.ownerUuid().toString());
            ps.setString(6, shop.ownerName());
            ps.setString(7, shop.itemData());
            ps.setString(8, shop.itemName());
            ps.setInt(9, shop.amount());
            ps.setDouble(10, shop.price());
            ps.setString(11, shop.currency());
            ps.setInt(12, shop.active() ? 1 : 0);
            ps.setLong(13, shop.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    shop.id(keys.getLong(1));
                }
            }
            return shop.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("创建牌子商店失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized SignShop findSignShop(String world, int x, int y, int z) {
        String sql = "SELECT * FROM am_signshops WHERE world = ? AND x = ? AND y = ? AND z = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, world);
            ps.setInt(2, x);
            ps.setInt(3, y);
            ps.setInt(4, z);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapSignShop(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("查询牌子商店失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized void updateSignShop(SignShop shop) {
        String sql = "UPDATE am_signshops SET item_data = ?, item_name = ?, amount = ?, price = ?,"
                + " currency = ?, active = ? WHERE id = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, shop.itemData());
            ps.setString(2, shop.itemName());
            ps.setInt(3, shop.amount());
            ps.setDouble(4, shop.price());
            ps.setString(5, shop.currency());
            ps.setInt(6, shop.active() ? 1 : 0);
            ps.setLong(7, shop.id());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新牌子商店失败：" + ex.getMessage());
        }
    }

    public synchronized void deleteSignShop(long id) {
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM am_signshops WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("删除牌子商店失败：" + ex.getMessage());
        }
    }

    public synchronized List<SignShop> signShops(UUID owner) {
        List<SignShop> result = new ArrayList<>();
        String sql = "SELECT * FROM am_signshops WHERE owner_uuid = ? ORDER BY created_at DESC";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapSignShop(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取牌子商店失败：" + ex.getMessage());
        }
        return result;
    }

    private SignShop mapSignShop(ResultSet rs) throws SQLException {
        SignShop shop = new SignShop();
        shop.id(rs.getLong("id"));
        shop.world(getStringSafe(rs, "world"));
        shop.x(rs.getInt("x"));
        shop.y(rs.getInt("y"));
        shop.z(rs.getInt("z"));
        String owner = getStringSafe(rs, "owner_uuid");
        shop.ownerUuid(owner == null ? null : UUID.fromString(owner));
        shop.ownerName(getStringSafe(rs, "owner_name"));
        shop.itemData(getStringSafe(rs, "item_data"));
        shop.itemName(getStringSafe(rs, "item_name"));
        shop.amount(rs.getInt("amount"));
        shop.price(rs.getDouble("price"));
        String currency = getStringSafe(rs, "currency");
        shop.currency(currency == null ? "INTERNAL" : currency);
        shop.active(rs.getInt("active") != 0);
        shop.createdAt(rs.getLong("created_at"));
        return shop;
    }

    // ------------------------------------------------------------------
    // 股市
    // ------------------------------------------------------------------

    public synchronized void insertStock(Stock stock) {
        String sql = "INSERT INTO am_stocks(symbol, name, price, base_price, volatility, drift, enabled, updated_at)"
                + " VALUES(?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, stock.symbol());
            ps.setString(2, stock.name());
            ps.setDouble(3, stock.price());
            ps.setDouble(4, stock.basePrice());
            ps.setDouble(5, stock.volatility());
            ps.setDouble(6, stock.drift());
            ps.setInt(7, stock.enabled() ? 1 : 0);
            ps.setLong(8, stock.updatedAt());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("创建股票失败：" + ex.getMessage());
        }
    }

    public synchronized void updateStockPrice(String symbol, double price, long time) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_stocks SET price = ?, updated_at = ? WHERE symbol = ?")) {
            ps.setDouble(1, price);
            ps.setLong(2, time);
            ps.setString(3, symbol);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新股价失败：" + ex.getMessage());
        }
    }

    public synchronized void updateStockConfig(Stock stock) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_stocks SET name = ?, base_price = ?, volatility = ?, drift = ?, enabled = ? WHERE symbol = ?")) {
            ps.setString(1, stock.name());
            ps.setDouble(2, stock.basePrice());
            ps.setDouble(3, stock.volatility());
            ps.setDouble(4, stock.drift());
            ps.setInt(5, stock.enabled() ? 1 : 0);
            ps.setString(6, stock.symbol());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新股票配置失败：" + ex.getMessage());
        }
    }

    public synchronized Stock findStock(String symbol) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_stocks WHERE symbol = ?")) {
            ps.setString(1, symbol.toUpperCase(java.util.Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapStock(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("查询股票失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<Stock> stocks() {
        List<Stock> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_stocks ORDER BY symbol");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapStock(rs));
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取股票列表失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int countStocks() {
        try (PreparedStatement ps = conn().prepareStatement("SELECT COUNT(*) FROM am_stocks");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("统计股票失败：" + ex.getMessage());
        }
        return 0;
    }

    public synchronized void deleteStock(String symbol) {
        String code = symbol.toUpperCase(java.util.Locale.ROOT);
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM am_stocks WHERE symbol = ?")) {
            ps.setString(1, code);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("删除股票失败：" + ex.getMessage());
        }
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM am_stock_holdings WHERE symbol = ?")) {
            ps.setString(1, code);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("清空股票持仓失败：" + ex.getMessage());
        }
        try (PreparedStatement ps = conn().prepareStatement("DELETE FROM am_stock_history WHERE symbol = ?")) {
            ps.setString(1, code);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("清空股票历史失败：" + ex.getMessage());
        }
    }

    public synchronized void addStockHistory(String symbol, double price, long time) {
        try (PreparedStatement ps = conn().prepareStatement(
                "INSERT INTO am_stock_history(symbol, price, created_at) VALUES(?,?,?)")) {
            ps.setString(1, symbol);
            ps.setDouble(2, price);
            ps.setLong(3, time);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入股价历史失败：" + ex.getMessage());
        }
    }

    public synchronized List<Double> stockHistory(String symbol, int limit) {
        List<Double> result = new ArrayList<>();
        String sql = "SELECT price FROM am_stock_history WHERE symbol = ? ORDER BY created_at DESC LIMIT ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(0, rs.getDouble(1));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取股价历史失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized void pruneStockHistory(String symbol, int keep) {
        if (keep <= 0) {
            return;
        }
        String sql = mysqlMode()
                ? "DELETE FROM am_stock_history WHERE symbol = ? AND id NOT IN"
                + " (SELECT id FROM (SELECT id FROM am_stock_history WHERE symbol = ?"
                + " ORDER BY created_at DESC LIMIT ?) t)"
                : "DELETE FROM am_stock_history WHERE symbol = ? AND id NOT IN"
                + " (SELECT id FROM am_stock_history WHERE symbol = ? ORDER BY created_at DESC LIMIT ?)";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, symbol);
            ps.setString(2, symbol);
            ps.setInt(3, keep);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("清理股价历史失败：" + ex.getMessage());
        }
    }

    public synchronized StockHolding findHolding(UUID owner, String symbol) {
        String sql = "SELECT * FROM am_stock_holdings WHERE uuid = ? AND symbol = ?";
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, owner.toString());
            ps.setString(2, symbol.toUpperCase(java.util.Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapHolding(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("查询持仓失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<StockHolding> holdings(UUID owner) {
        List<StockHolding> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_stock_holdings WHERE uuid = ? AND shares > 0 ORDER BY symbol")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapHolding(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取持仓失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized void saveHolding(StockHolding holding) {
        StockHolding existing = findHolding(holding.owner(), holding.symbol());
        try {
            if (existing == null) {
                try (PreparedStatement ps = conn().prepareStatement(
                        "INSERT INTO am_stock_holdings(uuid, symbol, shares, avg_cost) VALUES(?,?,?,?)")) {
                    ps.setString(1, holding.owner().toString());
                    ps.setString(2, holding.symbol().toUpperCase(java.util.Locale.ROOT));
                    ps.setLong(3, holding.shares());
                    ps.setDouble(4, holding.avgCost());
                    ps.executeUpdate();
                }
            } else if (holding.shares() <= 0) {
                try (PreparedStatement ps = conn().prepareStatement(
                        "DELETE FROM am_stock_holdings WHERE uuid = ? AND symbol = ?")) {
                    ps.setString(1, holding.owner().toString());
                    ps.setString(2, holding.symbol().toUpperCase(java.util.Locale.ROOT));
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = conn().prepareStatement(
                        "UPDATE am_stock_holdings SET shares = ?, avg_cost = ? WHERE uuid = ? AND symbol = ?")) {
                    ps.setLong(1, holding.shares());
                    ps.setDouble(2, holding.avgCost());
                    ps.setString(3, holding.owner().toString());
                    ps.setString(4, holding.symbol().toUpperCase(java.util.Locale.ROOT));
                    ps.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("保存持仓失败：" + ex.getMessage());
        }
    }


    // ------------------------------------------------------------------
    // 银行 / 贷款 / 彩票
    // ------------------------------------------------------------------

    public synchronized BankAccount findBankAccount(UUID owner) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_bank_accounts WHERE uuid = ?")) {
            ps.setString(1, owner.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapBankAccount(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取银行账户失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<BankAccount> bankAccounts() {
        List<BankAccount> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_bank_accounts");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapBankAccount(rs));
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取银行账户列表失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized void saveBankAccount(BankAccount account) {
        boolean exists;
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT 1 FROM am_bank_accounts WHERE uuid = ?")) {
            ps.setString(1, account.owner().toString());
            try (ResultSet rs = ps.executeQuery()) {
                exists = rs.next();
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("检查银行账户失败：" + ex.getMessage());
            return;
        }
        try {
            if (exists) {
                try (PreparedStatement ps = conn().prepareStatement(
                        "UPDATE am_bank_accounts SET name = ?, balance = ?, credit_limit = ?, credit_debt = ?,"
                                + " credit_score = ?, card_number = ?, last_interest = ?, last_credit_interest = ?,"
                                + " blacklisted = ? WHERE uuid = ?")) {
                    ps.setString(1, account.name());
                    ps.setDouble(2, account.balance());
                    ps.setDouble(3, account.creditLimit());
                    ps.setDouble(4, account.creditDebt());
                    ps.setInt(5, account.creditScore());
                    ps.setString(6, account.cardNumber());
                    ps.setLong(7, account.lastInterest());
                    ps.setLong(8, account.lastCreditInterest());
                    ps.setInt(9, account.blacklisted() ? 1 : 0);
                    ps.setString(10, account.owner().toString());
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = conn().prepareStatement(
                        "INSERT INTO am_bank_accounts(uuid, name, balance, credit_limit, credit_debt,"
                                + " credit_score, card_number, last_interest, last_credit_interest,"
                                + " blacklisted, created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
                    ps.setString(1, account.owner().toString());
                    ps.setString(2, account.name());
                    ps.setDouble(3, account.balance());
                    ps.setDouble(4, account.creditLimit());
                    ps.setDouble(5, account.creditDebt());
                    ps.setInt(6, account.creditScore());
                    ps.setString(7, account.cardNumber());
                    ps.setLong(8, account.lastInterest());
                    ps.setLong(9, account.lastCreditInterest());
                    ps.setInt(10, account.blacklisted() ? 1 : 0);
                    ps.setLong(11, account.createdAt());
                    ps.executeUpdate();
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("保存银行账户失败：" + ex.getMessage());
        }
    }

    public synchronized long insertLoan(Loan loan) {
        String sql = "INSERT INTO am_loans(borrower_uuid, borrower_name, lender_uuid, lender_name,"
                + " principal, remaining, rate, due_at, status, team_id, overdue_at, created_at)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, loan.borrower().toString());
            ps.setString(2, loan.borrowerName());
            ps.setString(3, loan.lender() == null ? null : loan.lender().toString());
            ps.setString(4, loan.lenderName());
            ps.setDouble(5, loan.principal());
            ps.setDouble(6, loan.remaining());
            ps.setDouble(7, loan.rate());
            ps.setLong(8, loan.dueAt());
            ps.setString(9, loan.status());
            ps.setLong(10, loan.teamId());
            ps.setLong(11, loan.overdueAt());
            ps.setLong(12, loan.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    loan.id(keys.getLong(1));
                }
            }
            return loan.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入贷款失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized Loan findLoan(long id) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_loans WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapLoan(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取贷款失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<Loan> loansByBorrower(UUID borrower) {
        return queryLoans("SELECT * FROM am_loans WHERE borrower_uuid = ? ORDER BY id DESC", borrower);
    }

    public synchronized List<Loan> loansByLender(UUID lender) {
        return queryLoans("SELECT * FROM am_loans WHERE lender_uuid = ? ORDER BY id DESC", lender);
    }

    private List<Loan> queryLoans(String sql, UUID uuid) {
        List<Loan> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapLoan(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取贷款列表失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized List<Loan> activeLoans() {
        List<Loan> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_loans WHERE status IN ('ACTIVE','OVERDUE')");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapLoan(rs));
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取未结清贷款失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized void updateLoan(Loan loan) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_loans SET remaining = ?, status = ?, due_at = ?, overdue_at = ? WHERE id = ?")) {
            ps.setDouble(1, loan.remaining());
            ps.setString(2, loan.status());
            ps.setLong(3, loan.dueAt());
            ps.setLong(4, loan.overdueAt());
            ps.setLong(5, loan.id());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新贷款失败：" + ex.getMessage());
        }
    }

    public synchronized long insertLoanRequest(LoanRequest request) {
        String sql = "INSERT INTO am_loan_requests(borrower_uuid, borrower_name, amount, rate, days,"
                + " status, created_at) VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, request.borrower().toString());
            ps.setString(2, request.borrowerName());
            ps.setDouble(3, request.amount());
            ps.setDouble(4, request.rate());
            ps.setInt(5, request.days());
            ps.setString(6, request.status());
            ps.setLong(7, request.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    request.id(keys.getLong(1));
                }
            }
            return request.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入借款需求失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized LoanRequest findLoanRequest(long id) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_loan_requests WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapLoanRequest(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取借款需求失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized List<LoanRequest> openLoanRequests() {
        List<LoanRequest> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_loan_requests WHERE status = 'OPEN' ORDER BY id DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapLoanRequest(rs));
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取借款需求列表失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized void updateLoanRequestStatus(long id, String status) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_loan_requests SET status = ? WHERE id = ?")) {
            ps.setString(1, status);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新借款需求失败：" + ex.getMessage());
        }
    }

    public synchronized LotteryRound openLotteryRound() {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_lottery_rounds WHERE status = 'OPEN' ORDER BY id DESC LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return mapLotteryRound(rs);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取彩票期次失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized LotteryRound latestLotteryRound() {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_lottery_rounds ORDER BY id DESC LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return mapLotteryRound(rs);
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取彩票期次失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized long createLotteryRound(double pot) {
        try (PreparedStatement ps = conn().prepareStatement(
                "INSERT INTO am_lottery_rounds(pot, winning_number, status, created_at, drawn_at)"
                        + " VALUES(?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setDouble(1, pot);
            ps.setInt(2, -1);
            ps.setString(3, LotteryRound.OPEN);
            ps.setLong(4, System.currentTimeMillis());
            ps.setLong(5, 0L);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("创建彩票期次失败：" + ex.getMessage());
        }
        return -1L;
    }

    public synchronized void updateLotteryRound(long id, int winningNumber, long drawnAt, String status) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_lottery_rounds SET winning_number = ?, drawn_at = ?, status = ? WHERE id = ?")) {
            ps.setInt(1, winningNumber);
            ps.setLong(2, drawnAt);
            ps.setString(3, status);
            ps.setLong(4, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新彩票期次失败：" + ex.getMessage());
        }
    }

    public synchronized void addLotteryPot(long roundId, double delta) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_lottery_rounds SET pot = pot + ? WHERE id = ?")) {
            ps.setDouble(1, delta);
            ps.setLong(2, roundId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新彩票奖池失败：" + ex.getMessage());
        }
    }

    public synchronized void insertLotteryTicket(LotteryTicket ticket) {
        try (PreparedStatement ps = conn().prepareStatement(
                "INSERT INTO am_lottery_tickets(owner_uuid, owner_name, ticket_number, round_id, created_at)"
                        + " VALUES(?,?,?,?,?)")) {
            ps.setString(1, ticket.owner().toString());
            ps.setString(2, ticket.ownerName());
            ps.setInt(3, ticket.number());
            ps.setLong(4, ticket.roundId());
            ps.setLong(5, ticket.createdAt());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("写入彩票失败：" + ex.getMessage());
        }
    }

    public synchronized List<LotteryTicket> ticketsByRound(long roundId) {
        List<LotteryTicket> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_lottery_tickets WHERE round_id = ?")) {
            ps.setLong(1, roundId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapLotteryTicket(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取彩票失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized List<LotteryTicket> ticketsByOwner(UUID owner, int limit) {
        List<LotteryTicket> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_lottery_tickets WHERE owner_uuid = ? ORDER BY id DESC LIMIT ?")) {
            ps.setString(1, owner.toString());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapLotteryTicket(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取我的彩票失败：" + ex.getMessage());
        }
        return result;
    }


    public synchronized List<LoanTeam> loanTeams() {
        List<LoanTeam> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_loan_teams ORDER BY id ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapLoanTeam(rs));
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取贷款团队失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized LoanTeam findLoanTeam(long id) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_loan_teams WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapLoanTeam(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取贷款团队失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized LoanTeam findLoanTeamByName(String name) {
        try (PreparedStatement ps = conn().prepareStatement("SELECT * FROM am_loan_teams WHERE name = ?")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapLoanTeam(rs);
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取贷款团队失败：" + ex.getMessage());
        }
        return null;
    }

    public synchronized long createLoanTeam(LoanTeam team) {
        String sql = "INSERT INTO am_loan_teams(name, type, owner_uuid, owner_name, pool, rate, days,"
                + " penalty_rate, min_credit, created_at) VALUES(?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, team.name());
            ps.setString(2, team.type());
            ps.setString(3, team.owner().toString());
            ps.setString(4, team.ownerName());
            ps.setDouble(5, team.pool());
            ps.setDouble(6, team.rate());
            ps.setInt(7, team.days());
            ps.setDouble(8, team.penaltyRate());
            ps.setInt(9, team.minCredit());
            ps.setLong(10, team.createdAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    team.id(keys.getLong(1));
                }
            }
            return team.id();
        } catch (SQLException ex) {
            plugin.getLogger().warning("创建贷款团队失败：" + ex.getMessage());
            return -1L;
        }
    }

    public synchronized void updateTeamPool(long teamId, double pool) {
        try (PreparedStatement ps = conn().prepareStatement(
                "UPDATE am_loan_teams SET pool = ? WHERE id = ?")) {
            ps.setDouble(1, pool);
            ps.setLong(2, teamId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("更新团队资金池失败：" + ex.getMessage());
        }
    }

    public synchronized void addTeamMember(long teamId, UUID uuid, String name, String role) {
        try (PreparedStatement ps = conn().prepareStatement(
                "INSERT INTO am_loan_team_members(team_id, uuid, name, role, joined_at) VALUES(?,?,?,?,?)")) {
            ps.setLong(1, teamId);
            ps.setString(2, uuid.toString());
            ps.setString(3, name);
            ps.setString(4, role);
            ps.setLong(5, System.currentTimeMillis());
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().warning("加入贷款团队失败：" + ex.getMessage());
        }
    }

    public synchronized boolean isTeamMember(long teamId, UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT 1 FROM am_loan_team_members WHERE team_id = ? AND uuid = ?")) {
            ps.setLong(1, teamId);
            ps.setString(2, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            return false;
        }
    }

    public synchronized int countTeamMembers(long teamId) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_loan_team_members WHERE team_id = ?")) {
            ps.setLong(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            return 0;
        }
    }

    public synchronized List<String> teamMemberNames(long teamId) {
        List<String> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT name FROM am_loan_team_members WHERE team_id = ? ORDER BY joined_at ASC")) {
            ps.setLong(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(rs.getString(1));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取团队成员失败：" + ex.getMessage());
        }
        return result;
    }

    public synchronized int countTeamsOf(UUID uuid) {
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT COUNT(*) FROM am_loan_team_members WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            return 0;
        }
    }

    public synchronized List<Loan> loansByTeam(long teamId) {
        List<Loan> result = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement(
                "SELECT * FROM am_loans WHERE team_id = ? AND status IN ('ACTIVE','OVERDUE','DEFAULTED')"
                        + " ORDER BY id DESC")) {
            ps.setLong(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapLoan(rs));
                }
            }
        } catch (SQLException ex) {
            plugin.getLogger().warning("读取团队贷款失败：" + ex.getMessage());
        }
        return result;
    }

    private LoanTeam mapLoanTeam(ResultSet rs) throws SQLException {
        LoanTeam team = new LoanTeam();
        team.id(rs.getLong("id"));
        team.name(rs.getString("name"));
        team.type(rs.getString("type"));
        team.owner(UUID.fromString(rs.getString("owner_uuid")));
        team.ownerName(rs.getString("owner_name"));
        team.pool(rs.getDouble("pool"));
        team.rate(rs.getDouble("rate"));
        team.days(rs.getInt("days"));
        team.penaltyRate(rs.getDouble("penalty_rate"));
        team.minCredit(rs.getInt("min_credit"));
        team.createdAt(rs.getLong("created_at"));
        return team;
    }

    private BankAccount mapBankAccount(ResultSet rs) throws SQLException {
        BankAccount account = new BankAccount();
        account.owner(UUID.fromString(rs.getString("uuid")));
        account.name(rs.getString("name"));
        account.balance(rs.getDouble("balance"));
        account.creditLimit(rs.getDouble("credit_limit"));
        account.creditDebt(rs.getDouble("credit_debt"));
        account.creditScore(rs.getInt("credit_score"));
        account.cardNumber(rs.getString("card_number"));
        account.lastInterest(rs.getLong("last_interest"));
        account.lastCreditInterest(rs.getLong("last_credit_interest"));
        account.blacklisted(rs.getInt("blacklisted") != 0);
        account.createdAt(rs.getLong("created_at"));
        return account;
    }

    private Loan mapLoan(ResultSet rs) throws SQLException {
        Loan loan = new Loan();
        loan.id(rs.getLong("id"));
        loan.borrower(UUID.fromString(rs.getString("borrower_uuid")));
        loan.borrowerName(rs.getString("borrower_name"));
        String lender = getStringSafe(rs, "lender_uuid");
        loan.lender(lender == null || lender.isEmpty() ? null : UUID.fromString(lender));
        loan.lenderName(rs.getString("lender_name"));
        loan.principal(rs.getDouble("principal"));
        loan.remaining(rs.getDouble("remaining"));
        loan.rate(rs.getDouble("rate"));
        loan.dueAt(rs.getLong("due_at"));
        loan.status(rs.getString("status"));
        loan.teamId(rs.getLong("team_id"));
        loan.overdueAt(rs.getLong("overdue_at"));
        loan.createdAt(rs.getLong("created_at"));
        return loan;
    }

    private LoanRequest mapLoanRequest(ResultSet rs) throws SQLException {
        LoanRequest request = new LoanRequest();
        request.id(rs.getLong("id"));
        request.borrower(UUID.fromString(rs.getString("borrower_uuid")));
        request.borrowerName(rs.getString("borrower_name"));
        request.amount(rs.getDouble("amount"));
        request.rate(rs.getDouble("rate"));
        request.days(rs.getInt("days"));
        request.status(rs.getString("status"));
        request.createdAt(rs.getLong("created_at"));
        return request;
    }

    private LotteryRound mapLotteryRound(ResultSet rs) throws SQLException {
        LotteryRound round = new LotteryRound();
        round.id(rs.getLong("id"));
        round.pot(rs.getDouble("pot"));
        round.winningNumber(rs.getInt("winning_number"));
        round.status(rs.getString("status"));
        round.createdAt(rs.getLong("created_at"));
        round.drawnAt(rs.getLong("drawn_at"));
        return round;
    }

    private LotteryTicket mapLotteryTicket(ResultSet rs) throws SQLException {
        LotteryTicket ticket = new LotteryTicket();
        ticket.id(rs.getLong("id"));
        ticket.owner(UUID.fromString(rs.getString("owner_uuid")));
        ticket.ownerName(rs.getString("owner_name"));
        ticket.number(rs.getInt("ticket_number"));
        ticket.roundId(rs.getLong("round_id"));
        ticket.createdAt(rs.getLong("created_at"));
        return ticket;
    }

    private Stock mapStock(ResultSet rs) throws SQLException {
        Stock stock = new Stock();
        stock.symbol(rs.getString("symbol"));
        stock.name(rs.getString("name"));
        stock.price(rs.getDouble("price"));
        stock.basePrice(rs.getDouble("base_price"));
        stock.volatility(rs.getDouble("volatility"));
        stock.drift(rs.getDouble("drift"));
        stock.enabled(rs.getInt("enabled") != 0);
        stock.updatedAt(rs.getLong("updated_at"));
        return stock;
    }

    private StockHolding mapHolding(ResultSet rs) throws SQLException {
        StockHolding holding = new StockHolding();
        String uuid = getStringSafe(rs, "uuid");
        holding.owner(uuid == null ? null : UUID.fromString(uuid));
        holding.symbol(rs.getString("symbol"));
        holding.shares(rs.getLong("shares"));
        holding.avgCost(rs.getDouble("avg_cost"));
        return holding;
    }

    public synchronized void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException ignored) {
        }
        connection = null;
    }
}
