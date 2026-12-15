package com.aurora.studio.plus.data;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Claim;
import com.aurora.studio.plus.model.ClaimMember;
import com.aurora.studio.plus.model.FriendBorrowRequest;
import com.aurora.studio.plus.model.FriendLoan;
import com.aurora.studio.plus.model.Home;
import com.aurora.studio.plus.model.Party;
import com.aurora.studio.plus.model.PartyMember;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 社交 / 队伍 / 领地 / 家园的数据访问层。
 *
 * 复用 SqlDatabase 的同一条 JDBC 连接，所有方法都在 db 实例上加锁，
 * 因此和原有市场、金融表共用一套事务顺序。
 */
public final class SocialStore {

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase db;

    public SocialStore(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.db = plugin.db();
        createTables();
    }

    private void createTables() {
        String idColumn = db.mysqlMode() ? "BIGINT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        String suffix = db.mysqlMode() ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";
        try {
            execute("CREATE TABLE IF NOT EXISTS ap_friends ("
                    + "uuid_a VARCHAR(36) NOT NULL,"
                    + "name_a VARCHAR(32),"
                    + "uuid_b VARCHAR(36) NOT NULL,"
                    + "name_b VARCHAR(32),"
                    + "created_at BIGINT NOT NULL,"
                    + "PRIMARY KEY(uuid_a, uuid_b)"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_friend_requests ("
                    + "id " + idColumn + ","
                    + "from_uuid VARCHAR(36) NOT NULL,"
                    + "from_name VARCHAR(32),"
                    + "to_uuid VARCHAR(36) NOT NULL,"
                    + "created_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_friend_borrow_requests ("
                    + "id " + idColumn + ","
                    + "lender_uuid VARCHAR(36) NOT NULL,"
                    + "lender_name VARCHAR(32),"
                    + "borrower_uuid VARCHAR(36) NOT NULL,"
                    + "borrower_name VARCHAR(32),"
                    + "amount DOUBLE NOT NULL,"
                    + "rate DOUBLE DEFAULT 0,"
                    + "days INT DEFAULT 7,"
                    + "created_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_friend_loans ("
                    + "id " + idColumn + ","
                    + "lender_uuid VARCHAR(36) NOT NULL,"
                    + "lender_name VARCHAR(32),"
                    + "borrower_uuid VARCHAR(36) NOT NULL,"
                    + "borrower_name VARCHAR(32),"
                    + "principal DOUBLE NOT NULL,"
                    + "remaining DOUBLE NOT NULL,"
                    + "rate DOUBLE DEFAULT 0,"
                    + "due_at BIGINT NOT NULL,"
                    + "status VARCHAR(12) NOT NULL,"
                    + "overdue_at BIGINT DEFAULT 0,"
                    + "created_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_parties ("
                    + "id " + idColumn + ","
                    + "name VARCHAR(32) NOT NULL,"
                    + "name_key VARCHAR(32) NOT NULL,"
                    + "owner_uuid VARCHAR(36) NOT NULL,"
                    + "owner_name VARCHAR(32),"
                    + "created_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_party_members ("
                    + "uuid VARCHAR(36) PRIMARY KEY,"
                    + "party_id BIGINT NOT NULL,"
                    + "name VARCHAR(32),"
                    + "role VARCHAR(8) DEFAULT 'MEMBER',"
                    + "joined_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_party_invites ("
                    + "party_id BIGINT NOT NULL,"
                    + "uuid VARCHAR(36) NOT NULL,"
                    + "name VARCHAR(32),"
                    + "created_at BIGINT NOT NULL,"
                    + "PRIMARY KEY(party_id, uuid)"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_claims ("
                    + "id " + idColumn + ","
                    + "name VARCHAR(32) NOT NULL,"
                    + "name_key VARCHAR(32) NOT NULL,"
                    + "owner_uuid VARCHAR(36) NOT NULL,"
                    + "owner_name VARCHAR(32),"
                    + "world VARCHAR(64) NOT NULL,"
                    + "min_x INT NOT NULL,"
                    + "min_y INT NOT NULL,"
                    + "min_z INT NOT NULL,"
                    + "max_x INT NOT NULL,"
                    + "max_y INT NOT NULL,"
                    + "max_z INT NOT NULL,"
                    + "flags VARCHAR(255) DEFAULT '',"
                    + "created_at BIGINT NOT NULL"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_claim_members ("
                    + "claim_id BIGINT NOT NULL,"
                    + "uuid VARCHAR(36) NOT NULL,"
                    + "name VARCHAR(32),"
                    + "level VARCHAR(12) DEFAULT 'TRUSTED',"
                    + "added_at BIGINT NOT NULL,"
                    + "PRIMARY KEY(claim_id, uuid)"
                    + ")" + suffix);

            execute("CREATE TABLE IF NOT EXISTS ap_homes ("
                    + "owner_uuid VARCHAR(36) NOT NULL,"
                    + "name VARCHAR(32) NOT NULL,"
                    + "name_key VARCHAR(32) NOT NULL,"
                    + "world VARCHAR(64) NOT NULL,"
                    + "x DOUBLE NOT NULL,"
                    + "y DOUBLE NOT NULL,"
                    + "z DOUBLE NOT NULL,"
                    + "yaw REAL DEFAULT 0,"
                    + "pitch REAL DEFAULT 0,"
                    + "created_at BIGINT NOT NULL,"
                    + "PRIMARY KEY(owner_uuid, name_key)"
                    + ")" + suffix);

            createIndex("idx_ap_friend_requests_to", "CREATE INDEX idx_ap_friend_requests_to ON ap_friend_requests(to_uuid)");
            createIndex("idx_ap_borrow_lender", "CREATE INDEX idx_ap_borrow_lender ON ap_friend_borrow_requests(lender_uuid)");
            createIndex("idx_ap_loans_borrower", "CREATE INDEX idx_ap_loans_borrower ON ap_friend_loans(borrower_uuid)");
            createIndex("idx_ap_loans_lender", "CREATE INDEX idx_ap_loans_lender ON ap_friend_loans(lender_uuid)");
            createIndex("idx_ap_loans_status", "CREATE INDEX idx_ap_loans_status ON ap_friend_loans(status)");
            createIndex("idx_ap_members_party", "CREATE INDEX idx_ap_members_party ON ap_party_members(party_id)");
            createIndex("idx_ap_invites_uuid", "CREATE INDEX idx_ap_invites_uuid ON ap_party_invites(uuid)");
            createIndex("idx_ap_claims_owner", "CREATE INDEX idx_ap_claims_owner ON ap_claims(owner_uuid)");
            createIndex("idx_ap_claims_key", "CREATE INDEX idx_ap_claims_key ON ap_claims(name_key)");
            createIndex("idx_ap_homes_owner", "CREATE INDEX idx_ap_homes_owner ON ap_homes(owner_uuid)");
        } catch (SQLException ex) {
            plugin.getLogger().severe("初始化社交数据表失败：" + ex.getMessage());
        }
    }

    private void execute(String sql) throws SQLException {
        try (Statement statement = connection().createStatement()) {
            statement.execute(sql);
        }
    }

    private void createIndex(String name, String sql) {
        try (Statement statement = connection().createStatement()) {
            statement.execute(sql);
        } catch (SQLException ignored) {
            // 索引已存在
        }
    }

    private Connection connection() throws SQLException {
        return db.connection();
    }

    private static UUID uuid(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 好友
    // ------------------------------------------------------------------

    public List<String[]> friends(UUID owner) {
        List<String[]> result = new ArrayList<>();
        String sql = "SELECT uuid_b, name_b FROM ap_friends WHERE uuid_a = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new String[]{rs.getString(1), rs.getString(2)});
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友列表", ex);
            }
        }
        return result;
    }

    public boolean areFriends(UUID first, UUID second) {
        String sql = "SELECT 1 FROM ap_friends WHERE uuid_a = ? AND uuid_b = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, first.toString());
                ps.setString(2, second.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException ex) {
                warn("检查好友关系", ex);
            }
        }
        return false;
    }

    public void addFriend(UUID first, String firstName, UUID second, String secondName) {
        long now = System.currentTimeMillis();
        String sql = "INSERT INTO ap_friends(uuid_a, name_a, uuid_b, name_b, created_at) VALUES(?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, first.toString());
                ps.setString(2, firstName);
                ps.setString(3, second.toString());
                ps.setString(4, secondName);
                ps.setLong(5, now);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("建立好友关系", ex);
            }
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, second.toString());
                ps.setString(2, secondName);
                ps.setString(3, first.toString());
                ps.setString(4, firstName);
                ps.setLong(5, now);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("建立好友关系", ex);
            }
        }
    }

    public void removeFriend(UUID first, UUID second) {
        String sql = "DELETE FROM ap_friends WHERE (uuid_a = ? AND uuid_b = ?) OR (uuid_a = ? AND uuid_b = ?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, first.toString());
                ps.setString(2, second.toString());
                ps.setString(3, second.toString());
                ps.setString(4, first.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除好友关系", ex);
            }
        }
    }

    public int friendCount(UUID owner) {
        String sql = "SELECT COUNT(*) FROM ap_friends WHERE uuid_a = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt(1);
                    }
                }
            } catch (SQLException ex) {
                warn("统计好友数量", ex);
            }
        }
        return 0;
    }

    public void addFriendRequest(UUID from, String fromName, UUID to) {
        deleteFriendRequest(from, to);
        String sql = "INSERT INTO ap_friend_requests(from_uuid, from_name, to_uuid, created_at) VALUES(?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, from.toString());
                ps.setString(2, fromName);
                ps.setString(3, to.toString());
                ps.setLong(4, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("写入好友申请", ex);
            }
        }
    }

    public List<String[]> friendRequests(UUID to) {
        List<String[]> result = new ArrayList<>();
        String sql = "SELECT from_uuid, from_name FROM ap_friend_requests WHERE to_uuid = ? ORDER BY id DESC";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, to.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new String[]{rs.getString(1), rs.getString(2)});
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友申请", ex);
            }
        }
        return result;
    }

    public boolean hasFriendRequest(UUID from, UUID to) {
        String sql = "SELECT 1 FROM ap_friend_requests WHERE from_uuid = ? AND to_uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, from.toString());
                ps.setString(2, to.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException ex) {
                warn("检查好友申请", ex);
            }
        }
        return false;
    }

    public void deleteFriendRequest(UUID from, UUID to) {
        String sql = "DELETE FROM ap_friend_requests WHERE from_uuid = ? AND to_uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, from.toString());
                ps.setString(2, to.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除好友申请", ex);
            }
        }
    }

    // ------------------------------------------------------------------
    // 好友借款
    // ------------------------------------------------------------------

    public long addBorrowRequest(FriendBorrowRequest request) {
        String sql = "INSERT INTO ap_friend_borrow_requests(lender_uuid, lender_name, borrower_uuid,"
                + " borrower_name, amount, rate, days, created_at) VALUES(?,?,?,?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, request.lender.toString());
                ps.setString(2, request.lenderName);
                ps.setString(3, request.borrower.toString());
                ps.setString(4, request.borrowerName);
                ps.setDouble(5, request.amount);
                ps.setDouble(6, request.rate);
                ps.setInt(7, request.days);
                ps.setLong(8, System.currentTimeMillis());
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                }
            } catch (SQLException ex) {
                warn("写入好友借款申请", ex);
            }
        }
        return 0;
    }

    public List<FriendBorrowRequest> borrowRequests(UUID lender) {
        List<FriendBorrowRequest> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_friend_borrow_requests WHERE lender_uuid = ? ORDER BY id DESC";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, lender.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        FriendBorrowRequest request = new FriendBorrowRequest();
                        request.id = rs.getLong("id");
                        request.lender = uuid(rs.getString("lender_uuid"));
                        request.lenderName = rs.getString("lender_name");
                        request.borrower = uuid(rs.getString("borrower_uuid"));
                        request.borrowerName = rs.getString("borrower_name");
                        request.amount = rs.getDouble("amount");
                        request.rate = rs.getDouble("rate");
                        request.days = rs.getInt("days");
                        request.createdAt = rs.getLong("created_at");
                        result.add(request);
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友借款申请", ex);
            }
        }
        return result;
    }

    public FriendBorrowRequest borrowRequest(long id) {
        String sql = "SELECT * FROM ap_friend_borrow_requests WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        FriendBorrowRequest request = new FriendBorrowRequest();
                        request.id = rs.getLong("id");
                        request.lender = uuid(rs.getString("lender_uuid"));
                        request.lenderName = rs.getString("lender_name");
                        request.borrower = uuid(rs.getString("borrower_uuid"));
                        request.borrowerName = rs.getString("borrower_name");
                        request.amount = rs.getDouble("amount");
                        request.rate = rs.getDouble("rate");
                        request.days = rs.getInt("days");
                        request.createdAt = rs.getLong("created_at");
                        return request;
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友借款申请", ex);
            }
        }
        return null;
    }

    public void deleteBorrowRequest(long id) {
        String sql = "DELETE FROM ap_friend_borrow_requests WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, id);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除好友借款申请", ex);
            }
        }
    }

    public long addFriendLoan(FriendLoan loan) {
        String sql = "INSERT INTO ap_friend_loans(lender_uuid, lender_name, borrower_uuid, borrower_name,"
                + " principal, remaining, rate, due_at, status, overdue_at, created_at)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, loan.lender.toString());
                ps.setString(2, loan.lenderName);
                ps.setString(3, loan.borrower.toString());
                ps.setString(4, loan.borrowerName);
                ps.setDouble(5, loan.principal);
                ps.setDouble(6, loan.remaining);
                ps.setDouble(7, loan.rate);
                ps.setLong(8, loan.dueAt);
                ps.setString(9, loan.status);
                ps.setLong(10, loan.overdueAt);
                ps.setLong(11, loan.createdAt);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                }
            } catch (SQLException ex) {
                warn("写入好友借款", ex);
            }
        }
        return 0;
    }

    public List<FriendLoan> friendLoans(UUID player) {
        List<FriendLoan> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_friend_loans WHERE lender_uuid = ? OR borrower_uuid = ? ORDER BY id DESC";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, player.toString());
                ps.setString(2, player.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(readLoan(rs));
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友借款", ex);
            }
        }
        return result;
    }

    public FriendLoan friendLoan(long id) {
        String sql = "SELECT * FROM ap_friend_loans WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return readLoan(rs);
                    }
                }
            } catch (SQLException ex) {
                warn("读取好友借款", ex);
            }
        }
        return null;
    }

    private FriendLoan readLoan(ResultSet rs) throws SQLException {
        FriendLoan loan = new FriendLoan();
        loan.id = rs.getLong("id");
        loan.lender = uuid(rs.getString("lender_uuid"));
        loan.lenderName = rs.getString("lender_name");
        loan.borrower = uuid(rs.getString("borrower_uuid"));
        loan.borrowerName = rs.getString("borrower_name");
        loan.principal = rs.getDouble("principal");
        loan.remaining = rs.getDouble("remaining");
        loan.rate = rs.getDouble("rate");
        loan.dueAt = rs.getLong("due_at");
        loan.status = rs.getString("status");
        loan.overdueAt = rs.getLong("overdue_at");
        loan.createdAt = rs.getLong("created_at");
        return loan;
    }

    public void updateFriendLoan(FriendLoan loan) {
        String sql = "UPDATE ap_friend_loans SET remaining = ?, status = ?, overdue_at = ? WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setDouble(1, loan.remaining);
                ps.setString(2, loan.status);
                ps.setLong(3, loan.overdueAt);
                ps.setLong(4, loan.id);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("更新好友借款", ex);
            }
        }
    }

    public List<FriendLoan> overdueFriendLoans(long now) {
        List<FriendLoan> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_friend_loans WHERE status IN ('ACTIVE','OVERDUE') AND due_at <= ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, now);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(readLoan(rs));
                    }
                }
            } catch (SQLException ex) {
                warn("读取逾期好友借款", ex);
            }
        }
        return result;
    }

    public boolean hasDefaultedLoan(UUID borrower) {
        String sql = "SELECT 1 FROM ap_friend_loans WHERE borrower_uuid = ? AND status = 'DEFAULTED'";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, borrower.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next();
                }
            } catch (SQLException ex) {
                warn("检查好友违约", ex);
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 队伍
    // ------------------------------------------------------------------

    public long createParty(Party party) {
        String sql = "INSERT INTO ap_parties(name, name_key, owner_uuid, owner_name, created_at) VALUES(?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, party.name);
                ps.setString(2, party.name.toLowerCase(Locale.ROOT));
                ps.setString(3, party.owner.toString());
                ps.setString(4, party.ownerName);
                ps.setLong(5, party.createdAt);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                }
            } catch (SQLException ex) {
                warn("创建队伍", ex);
            }
        }
        return 0;
    }

    public Party findParty(long id) {
        String sql = "SELECT * FROM ap_parties WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return readParty(rs);
                    }
                }
            } catch (SQLException ex) {
                warn("读取队伍", ex);
            }
        }
        return null;
    }

    public Party partyByName(String name) {
        String sql = "SELECT * FROM ap_parties WHERE name_key = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, name.toLowerCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return readParty(rs);
                    }
                }
            } catch (SQLException ex) {
                warn("按名称读取队伍", ex);
            }
        }
        return null;
    }

    private Party readParty(ResultSet rs) throws SQLException {
        Party party = new Party();
        party.id = rs.getLong("id");
        party.name = rs.getString("name");
        party.owner = uuid(rs.getString("owner_uuid"));
        party.ownerName = rs.getString("owner_name");
        party.createdAt = rs.getLong("created_at");
        return party;
    }

    public Party partyOfMember(UUID uuid) {
        String sql = "SELECT party_id FROM ap_party_members WHERE uuid = ?";
        long partyId = -1;
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        partyId = rs.getLong(1);
                    }
                }
            } catch (SQLException ex) {
                warn("读取成员队伍", ex);
            }
        }
        return partyId <= 0 ? null : findParty(partyId);
    }

    public void addPartyMember(long partyId, UUID uuid, String name, String role) {
        String sql = "INSERT INTO ap_party_members(uuid, party_id, name, role, joined_at) VALUES(?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                ps.setLong(2, partyId);
                ps.setString(3, name);
                ps.setString(4, role);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("加入队伍", ex);
            }
        }
    }

    public void removePartyMember(UUID uuid) {
        String sql = "DELETE FROM ap_party_members WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("退出队伍", ex);
            }
        }
    }

    public List<PartyMember> partyMembers(long partyId) {
        List<PartyMember> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_party_members WHERE party_id = ? ORDER BY joined_at";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, partyId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        PartyMember member = new PartyMember();
                        member.partyId = rs.getLong("party_id");
                        member.uuid = uuid(rs.getString("uuid"));
                        member.name = rs.getString("name");
                        member.role = rs.getString("role");
                        member.joinedAt = rs.getLong("joined_at");
                        result.add(member);
                    }
                }
            } catch (SQLException ex) {
                warn("读取队伍成员", ex);
            }
        }
        return result;
    }

    public PartyMember partyMember(UUID uuid) {
        String sql = "SELECT * FROM ap_party_members WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        PartyMember member = new PartyMember();
                        member.partyId = rs.getLong("party_id");
                        member.uuid = uuid(rs.getString("uuid"));
                        member.name = rs.getString("name");
                        member.role = rs.getString("role");
                        member.joinedAt = rs.getLong("joined_at");
                        return member;
                    }
                }
            } catch (SQLException ex) {
                warn("读取队伍成员", ex);
            }
        }
        return null;
    }

    public void setPartyOwner(long partyId, UUID owner, String ownerName) {
        String sql = "UPDATE ap_parties SET owner_uuid = ?, owner_name = ? WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                ps.setString(2, ownerName);
                ps.setLong(3, partyId);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("转移队长", ex);
            }
        }
    }

    public void setPartyMemberRole(UUID uuid, String role) {
        String sql = "UPDATE ap_party_members SET role = ? WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, role);
                ps.setString(2, uuid.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("更新队伍角色", ex);
            }
        }
    }

    public void deleteParty(long partyId) {
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement("DELETE FROM ap_party_members WHERE party_id = ?")) {
                ps.setLong(1, partyId);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除队伍成员", ex);
            }
            try (PreparedStatement ps = connection().prepareStatement("DELETE FROM ap_party_invites WHERE party_id = ?")) {
                ps.setLong(1, partyId);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除队伍邀请", ex);
            }
            try (PreparedStatement ps = connection().prepareStatement("DELETE FROM ap_parties WHERE id = ?")) {
                ps.setLong(1, partyId);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除队伍", ex);
            }
        }
    }

    public void addPartyInvite(long partyId, UUID uuid, String name) {
        String sql = "INSERT INTO ap_party_invites(party_id, uuid, name, created_at) VALUES(?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, partyId);
                ps.setString(2, uuid.toString());
                ps.setString(3, name);
                ps.setLong(4, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("写入队伍邀请", ex);
            }
        }
    }

    public List<String[]> partyInvites(UUID uuid) {
        List<String[]> result = new ArrayList<>();
        String sql = "SELECT party_id, created_at FROM ap_party_invites WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new String[]{String.valueOf(rs.getLong(1)), String.valueOf(rs.getLong(2))});
                    }
                }
            } catch (SQLException ex) {
                warn("读取队伍邀请", ex);
            }
        }
        return result;
    }

    public void deletePartyInvite(long partyId, UUID uuid) {
        String sql = "DELETE FROM ap_party_invites WHERE party_id = ? AND uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, partyId);
                ps.setString(2, uuid.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除队伍邀请", ex);
            }
        }
    }

    public void clearPartyInvites(UUID uuid) {
        String sql = "DELETE FROM ap_party_invites WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("清理队伍邀请", ex);
            }
        }
    }

    // ------------------------------------------------------------------
    // 领地
    // ------------------------------------------------------------------

    public long insertClaim(Claim claim) {
        String sql = "INSERT INTO ap_claims(name, name_key, owner_uuid, owner_name, world, min_x, min_y, min_z,"
                + " max_x, max_y, max_z, flags, created_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, claim.name);
                ps.setString(2, claim.nameKey);
                ps.setString(3, claim.owner.toString());
                ps.setString(4, claim.ownerName);
                ps.setString(5, claim.world);
                ps.setInt(6, claim.minX);
                ps.setInt(7, claim.minY);
                ps.setInt(8, claim.minZ);
                ps.setInt(9, claim.maxX);
                ps.setInt(10, claim.maxY);
                ps.setInt(11, claim.maxZ);
                ps.setString(12, claim.flags);
                ps.setLong(13, claim.createdAt);
                ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) {
                    if (rs.next()) {
                        return rs.getLong(1);
                    }
                }
            } catch (SQLException ex) {
                warn("写入领地", ex);
            }
        }
        return 0;
    }

    public List<Claim> claims() {
        List<Claim> result = new ArrayList<>();
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement("SELECT * FROM ap_claims");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(readClaim(rs));
                }
            } catch (SQLException ex) {
                warn("读取领地", ex);
            }
        }
        return result;
    }

    public List<Claim> claimsOf(UUID owner) {
        List<Claim> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_claims WHERE owner_uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(readClaim(rs));
                    }
                }
            } catch (SQLException ex) {
                warn("读取名下领地", ex);
            }
        }
        return result;
    }

    public Claim claimByKey(String key) {
        String sql = "SELECT * FROM ap_claims WHERE name_key = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, key.toLowerCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return readClaim(rs);
                    }
                }
            } catch (SQLException ex) {
                warn("按名称读取领地", ex);
            }
        }
        return null;
    }

    private Claim readClaim(ResultSet rs) throws SQLException {
        Claim claim = new Claim();
        claim.id = rs.getLong("id");
        claim.name = rs.getString("name");
        claim.nameKey = rs.getString("name_key");
        claim.owner = uuid(rs.getString("owner_uuid"));
        claim.ownerName = rs.getString("owner_name");
        claim.world = rs.getString("world");
        claim.minX = rs.getInt("min_x");
        claim.minY = rs.getInt("min_y");
        claim.minZ = rs.getInt("min_z");
        claim.maxX = rs.getInt("max_x");
        claim.maxY = rs.getInt("max_y");
        claim.maxZ = rs.getInt("max_z");
        claim.flags = rs.getString("flags");
        if (claim.flags == null || claim.flags.isEmpty()) {
            claim.flags = Claim.defaults();
        }
        claim.createdAt = rs.getLong("created_at");
        return claim;
    }

    public void updateClaimFlags(Claim claim) {
        String sql = "UPDATE ap_claims SET flags = ? WHERE id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, claim.flags);
                ps.setLong(2, claim.id);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("更新领地旗帜", ex);
            }
        }
    }

    public void deleteClaim(long id) {
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement("DELETE FROM ap_claim_members WHERE claim_id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除领地成员", ex);
            }
            try (PreparedStatement ps = connection().prepareStatement("DELETE FROM ap_claims WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除领地", ex);
            }
        }
    }

    public void addClaimMember(long claimId, UUID uuid, String name, String level) {
        String sql = "INSERT INTO ap_claim_members(claim_id, uuid, name, level, added_at) VALUES(?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, claimId);
                ps.setString(2, uuid.toString());
                ps.setString(3, name);
                ps.setString(4, level);
                ps.setLong(5, System.currentTimeMillis());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("添加领地成员", ex);
            }
        }
    }

    public void removeClaimMember(long claimId, UUID uuid) {
        String sql = "DELETE FROM ap_claim_members WHERE claim_id = ? AND uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, claimId);
                ps.setString(2, uuid.toString());
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("移除领地成员", ex);
            }
        }
    }

    public List<ClaimMember> claimMembers(long claimId) {
        List<ClaimMember> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_claim_members WHERE claim_id = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setLong(1, claimId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ClaimMember member = new ClaimMember();
                        member.claimId = rs.getLong("claim_id");
                        member.uuid = uuid(rs.getString("uuid"));
                        member.name = rs.getString("name");
                        member.level = rs.getString("level");
                        member.addedAt = rs.getLong("added_at");
                        result.add(member);
                    }
                }
            } catch (SQLException ex) {
                warn("读取领地成员", ex);
            }
        }
        return result;
    }

    /** 玩家被信任的领地（用于进入提示与快捷传送）。 */
    public List<ClaimMember> claimMemberships(UUID uuid) {
        List<ClaimMember> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_claim_members WHERE uuid = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, uuid.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ClaimMember member = new ClaimMember();
                        member.claimId = rs.getLong("claim_id");
                        member.uuid = uuid(rs.getString("uuid"));
                        member.name = rs.getString("name");
                        member.level = rs.getString("level");
                        member.addedAt = rs.getLong("added_at");
                        result.add(member);
                    }
                }
            } catch (SQLException ex) {
                warn("读取领地信任关系", ex);
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // 家园
    // ------------------------------------------------------------------

    public List<Home> homes(UUID owner) {
        List<Home> result = new ArrayList<>();
        String sql = "SELECT * FROM ap_homes WHERE owner_uuid = ? ORDER BY created_at";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Home home = new Home();
                        home.owner = uuid(rs.getString("owner_uuid"));
                        home.name = rs.getString("name");
                        home.world = rs.getString("world");
                        home.x = rs.getDouble("x");
                        home.y = rs.getDouble("y");
                        home.z = rs.getDouble("z");
                        home.yaw = rs.getFloat("yaw");
                        home.pitch = rs.getFloat("pitch");
                        home.createdAt = rs.getLong("created_at");
                        result.add(home);
                    }
                }
            } catch (SQLException ex) {
                warn("读取家园", ex);
            }
        }
        return result;
    }

    public Home home(UUID owner, String name) {
        String sql = "SELECT * FROM ap_homes WHERE owner_uuid = ? AND name_key = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                ps.setString(2, name.toLowerCase(Locale.ROOT));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        Home home = new Home();
                        home.owner = uuid(rs.getString("owner_uuid"));
                        home.name = rs.getString("name");
                        home.world = rs.getString("world");
                        home.x = rs.getDouble("x");
                        home.y = rs.getDouble("y");
                        home.z = rs.getDouble("z");
                        home.yaw = rs.getFloat("yaw");
                        home.pitch = rs.getFloat("pitch");
                        home.createdAt = rs.getLong("created_at");
                        return home;
                    }
                }
            } catch (SQLException ex) {
                warn("读取家园", ex);
            }
        }
        return null;
    }

    public void saveHome(Home home) {
        deleteHome(home.owner, home.name);
        String sql = "INSERT INTO ap_homes(owner_uuid, name, name_key, world, x, y, z, yaw, pitch, created_at)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?)";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, home.owner.toString());
                ps.setString(2, home.name);
                ps.setString(3, home.name.toLowerCase(Locale.ROOT));
                ps.setString(4, home.world);
                ps.setDouble(5, home.x);
                ps.setDouble(6, home.y);
                ps.setDouble(7, home.z);
                ps.setFloat(8, home.yaw);
                ps.setFloat(9, home.pitch);
                ps.setLong(10, home.createdAt);
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("保存家园", ex);
            }
        }
    }

    public void deleteHome(UUID owner, String name) {
        String sql = "DELETE FROM ap_homes WHERE owner_uuid = ? AND name_key = ?";
        synchronized (db) {
            try (PreparedStatement ps = connection().prepareStatement(sql)) {
                ps.setString(1, owner.toString());
                ps.setString(2, name.toLowerCase(Locale.ROOT));
                ps.executeUpdate();
            } catch (SQLException ex) {
                warn("删除家园", ex);
            }
        }
    }

    private void warn(String action, SQLException ex) {
        plugin.getLogger().warning("社交数据库[" + action + "]失败：" + ex.getMessage());
    }
}
