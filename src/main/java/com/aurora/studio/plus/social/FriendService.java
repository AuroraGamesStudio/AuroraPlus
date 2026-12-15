package com.aurora.studio.plus.social;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SocialStore;
import com.aurora.studio.plus.model.FriendBorrowRequest;
import com.aurora.studio.plus.model.FriendLoan;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 好友关系与好友借贷。
 *
 * 借款流程：借款人申请 → 好友批准（钱立刻到账）→ 到期前还款；
 * 逾期会加收罚息并扣信用分，超过宽限期标记违约，违约期间禁止再借。
 */
public final class FriendService {

    public record FriendInfo(UUID uuid, String name, boolean online, double balance) {
    }

    public record FriendRequestInfo(UUID uuid, String name) {
    }

    private final AuroraPlusPlugin plugin;
    private final SocialStore store;
    private final Msg msg;

    public FriendService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.store = plugin.social();
        this.msg = plugin.msg();
    }

    public double maxLoan() {
        return plugin.getConfig().getDouble("friend.loan.max-amount", 1000000D);
    }

    public double rate() {
        return plugin.getConfig().getDouble("friend.loan.rate", 0.05D);
    }

    public double penaltyRate() {
        return plugin.getConfig().getDouble("friend.loan.penalty-rate", 0.20D);
    }

    public int graceDays() {
        return plugin.getConfig().getInt("friend.loan.grace-days", 3);
    }

    public int maxDays() {
        return plugin.getConfig().getInt("friend.loan.max-days", 30);
    }

    public List<FriendInfo> friends(Player player) {
        List<FriendInfo> result = new ArrayList<>();
        for (String[] row : store.friends(player.getUniqueId())) {
            try {
                UUID uuid = UUID.fromString(row[0]);
                OfflinePlayer target = Bukkit.getOfflinePlayer(uuid);
                result.add(new FriendInfo(uuid, row[1] == null ? Players.name(target) : row[1],
                        target.isOnline(), plugin.economy().balance(uuid)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }

    public List<FriendRequestInfo> requests(Player player) {
        List<FriendRequestInfo> result = new ArrayList<>();
        for (String[] row : store.friendRequests(player.getUniqueId())) {
            try {
                result.add(new FriendRequestInfo(UUID.fromString(row[0]), row[1]));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return result;
    }

    public boolean areFriends(UUID first, UUID second) {
        return store.areFriends(first, second);
    }

    /** 发起好友申请；如果对方也申请过自己，直接成为好友。 */
    public boolean addFriend(Player player, String targetName) {
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(player, "&c找不到玩家 &f" + targetName + "&c，请检查名字是否正确。");
            return false;
        }
        UUID targetId = target.getUniqueId();
        if (targetId.equals(player.getUniqueId())) {
            msg.send(player, "&c不能加自己为好友。");
            return false;
        }
        if (areFriends(player.getUniqueId(), targetId)) {
            msg.send(player, "&e" + Players.name(target) + " 已经是你的好友了。");
            return false;
        }
        if (store.hasFriendRequest(targetId, player.getUniqueId())) {
            store.deleteFriendRequest(targetId, player.getUniqueId());
            store.addFriend(player.getUniqueId(), player.getName(), targetId, Players.name(target));
            msg.send(player, "&a你和 &f" + Players.name(target) + " &a互相申请，已直接成为好友。");
            if (target.isOnline() && target.getPlayer() != null) {
                msg.send(target.getPlayer(), "&a你和 &f" + player.getName() + " &a互相申请，已直接成为好友。");
            }
            return true;
        }
        store.addFriendRequest(player.getUniqueId(), player.getName(), targetId);
        msg.send(player, "&a好友申请已发送给 &f" + Players.name(target) + "&a。");
        if (target.isOnline() && target.getPlayer() != null) {
            msg.send(target.getPlayer(), "&e" + player.getName() + " 想加你为好友，输入 &f/friend accept "
                    + player.getName() + " &e接受。");
        }
        return true;
    }

    public boolean accept(Player player, String fromName) {
        OfflinePlayer from = Players.resolve(fromName);
        if (from == null || from.getName() == null) {
            msg.send(player, "&c找不到申请人 &f" + fromName + "。");
            return false;
        }
        String key = from.getName();
        boolean found = false;
        for (String[] row : store.friendRequests(player.getUniqueId())) {
            if (!key.equalsIgnoreCase(row[1])) {
                continue;
            }
            UUID fromId = UUID.fromString(row[0]);
            store.deleteFriendRequest(fromId, player.getUniqueId());
            if (!store.areFriends(player.getUniqueId(), fromId)) {
                store.addFriend(player.getUniqueId(), player.getName(), fromId, row[1]);
            }
            found = true;
            msg.send(player, "&a已添加 &f" + row[1] + " &a为好友。");
            if (from.isOnline() && from.getPlayer() != null) {
                msg.send(from.getPlayer(), "&a" + player.getName() + " 通过了你的好友申请。");
            }
            break;
        }
        if (!found) {
            msg.send(player, "&c没有来自 &f" + fromName + " &c的好友申请。");
        }
        return found;
    }

    public int acceptAll(Player player) {
        int count = 0;
        for (String[] row : store.friendRequests(player.getUniqueId())) {
            UUID fromId = UUID.fromString(row[0]);
            store.deleteFriendRequest(fromId, player.getUniqueId());
            if (!store.areFriends(player.getUniqueId(), fromId)) {
                store.addFriend(player.getUniqueId(), player.getName(), fromId, row[1]);
                count++;
            }
        }
        if (count > 0) {
            msg.send(player, "&a已接受 &e" + count + " &a个好友申请。");
        } else {
            msg.send(player, "&7没有待处理的好友申请。");
        }
        return count;
    }

    public boolean deny(Player player, String fromName) {
        OfflinePlayer from = Players.resolve(fromName);
        if (from == null || from.getName() == null) {
            msg.send(player, "&c找不到申请人 &f" + fromName + "。");
            return false;
        }
        store.deleteFriendRequest(from.getUniqueId(), player.getUniqueId());
        msg.send(player, "&7已忽略 &f" + from.getName() + " &7的好友申请。");
        return true;
    }

    public boolean remove(Player player, String targetName) {
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(player, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (!areFriends(player.getUniqueId(), target.getUniqueId())) {
            msg.send(player, "&e" + Players.name(target) + " 不在你的好友列表里。");
            return false;
        }
        store.removeFriend(player.getUniqueId(), target.getUniqueId());
        msg.send(player, "&7已把 &f" + Players.name(target) + " &7从好友列表移除。");
        if (target.isOnline() && target.getPlayer() != null) {
            msg.send(target.getPlayer(), "&7" + player.getName() + " 把你从好友列表移除了。");
        }
        return true;
    }

    public boolean requestBorrow(Player borrower, String lenderName, double amount, int days) {
        if (amount <= 0 || Double.isNaN(amount) || Double.isInfinite(amount)) {
            msg.send(borrower, "&c金额必须大于 0。");
            return false;
        }
        if (amount > maxLoan()) {
            msg.send(borrower, "&c好友借款上限是 &e" + msg.money(maxLoan()) + "&c。");
            return false;
        }
        if (days < 1 || days > maxDays()) {
            msg.send(borrower, "&c期限必须在 1~" + maxDays() + " 天之间。");
            return false;
        }
        OfflinePlayer lender = Players.resolve(lenderName);
        if (lender == null) {
            msg.send(borrower, "&c找不到玩家 &f" + lenderName + "。");
            return false;
        }
        if (lender.getUniqueId().equals(borrower.getUniqueId())) {
            msg.send(borrower, "&c不能向自己借钱。");
            return false;
        }
        if (!areFriends(borrower.getUniqueId(), lender.getUniqueId())) {
            msg.send(borrower, "&c只能向好友借钱，先输入 &f/friend add " + lenderName + " &c加好友。");
            return false;
        }
        if (store.hasDefaultedLoan(borrower.getUniqueId())) {
            msg.send(borrower, "&c你有未结清的违约借款，先还清才能再借：&f/friend loans");
            return false;
        }
        FriendBorrowRequest request = new FriendBorrowRequest();
        request.lender = lender.getUniqueId();
        request.lenderName = Players.name(lender);
        request.borrower = borrower.getUniqueId();
        request.borrowerName = borrower.getName();
        request.amount = amount;
        request.rate = rate();
        request.days = days;
        long id = store.addBorrowRequest(request);
        if (id <= 0) {
            msg.send(borrower, "&c申请写入失败，请稍后再试。");
            return false;
        }
        msg.send(borrower, "&a借款申请 #" + id + " 已发给 &f" + request.lenderName
                + "&a：&e" + msg.money(amount) + "&a，" + days + " 天，利息 "
                + String.format(Locale.ROOT, "%.0f%%", request.rate * 100));
        if (lender.isOnline() && lender.getPlayer() != null) {
            msg.send(lender.getPlayer(), "&e" + borrower.getName() + " 向你借 &e" + msg.money(amount)
                    + " &e（" + days + " 天），输入 &f/friend approve " + id + " &e放款。");
        }
        return true;
    }

    public List<FriendBorrowRequest> borrowRequests(Player lender) {
        return store.borrowRequests(lender.getUniqueId());
    }

    public boolean approve(Player lender, long id) {
        FriendBorrowRequest request = store.borrowRequest(id);
        if (request == null) {
            msg.send(lender, "&c申请 #" + id + " 不存在或已处理。");
            return false;
        }
        if (!request.lender.equals(lender.getUniqueId())) {
            msg.send(lender, "&c这不是发给你的借款申请。");
            return false;
        }
        if (!plugin.economy().has(lender.getUniqueId(), request.amount)) {
            msg.send(lender, "&c余额不足，需要 &e" + msg.money(request.amount) + "&c。");
            return false;
        }
        if (!plugin.economy().withdraw(lender.getUniqueId(), request.amount)) {
            msg.send(lender, "&c扣款失败，请稍后再试。");
            return false;
        }
        plugin.economy().deposit(request.borrower, request.amount);
        FriendLoan loan = new FriendLoan();
        loan.lender = request.lender;
        loan.lenderName = lender.getName();
        loan.borrower = request.borrower;
        loan.borrowerName = request.borrowerName;
        loan.principal = request.amount;
        loan.remaining = round(request.amount * (1 + request.rate));
        loan.rate = request.rate;
        loan.dueAt = System.currentTimeMillis() + request.days * 86400000L;
        loan.status = FriendLoan.ACTIVE;
        loan.createdAt = System.currentTimeMillis();
        long loanId = store.addFriendLoan(loan);
        store.deleteBorrowRequest(id);
        msg.send(lender, "&a已放款 &e" + msg.money(request.amount) + " &a给 &f" + request.borrowerName
                + "&a，借款编号 #" + loanId + "。");
        Player borrower = Bukkit.getPlayer(request.borrower);
        if (borrower != null) {
            msg.send(borrower, "&a" + lender.getName() + " 已借给你 &e" + msg.money(request.amount)
                    + "&a，应还 &e" + msg.money(loan.remaining) + "&a，编号 #" + loanId
                    + "，到期 " + com.aurora.studio.plus.util.TimeUtil.dateTime(loan.dueAt));
        }
        return true;
    }

    public boolean decline(Player lender, long id) {
        FriendBorrowRequest request = store.borrowRequest(id);
        if (request == null || !request.lender.equals(lender.getUniqueId())) {
            msg.send(lender, "&c申请 #" + id + " 不存在或不属于你。");
            return false;
        }
        store.deleteBorrowRequest(id);
        msg.send(lender, "&7已拒绝 #" + id + "。");
        Player borrower = Bukkit.getPlayer(request.borrower);
        if (borrower != null) {
            msg.send(borrower, "&7" + lender.getName() + " 拒绝了你的借款申请 #" + id + "。");
        }
        return true;
    }

    public List<FriendLoan> loans(Player player) {
        return store.friendLoans(player.getUniqueId());
    }

    public boolean repay(Player borrower, long id, double amount) {
        FriendLoan loan = store.friendLoan(id);
        if (loan == null) {
            msg.send(borrower, "&c借款 #" + id + " 不存在。");
            return false;
        }
        if (!loan.borrower.equals(borrower.getUniqueId())) {
            msg.send(borrower, "&c这笔钱不是你借的。");
            return false;
        }
        if (!loan.active()) {
            msg.send(borrower, "&7借款 #" + id + " 已经结清。");
            return false;
        }
        double pay = Math.min(amount, loan.remaining);
        if (pay <= 0) {
            msg.send(borrower, "&c还款金额必须大于 0。");
            return false;
        }
        if (!plugin.economy().has(borrower.getUniqueId(), pay)) {
            msg.send(borrower, "&c余额不足，当前应还 &e" + msg.money(loan.remaining) + "&c。");
            return false;
        }
        if (!plugin.economy().withdraw(borrower.getUniqueId(), pay)) {
            msg.send(borrower, "&c扣款失败，请稍后再试。");
            return false;
        }
        plugin.economy().deposit(loan.lender, pay);
        loan.remaining = round(loan.remaining - pay);
        if (loan.remaining <= 0.01) {
            loan.remaining = 0;
            loan.status = FriendLoan.PAID;
        }
        store.updateFriendLoan(loan);
        msg.send(borrower, "&a已还款 &e" + msg.money(pay) + " &a给 &f" + loan.lenderName
                + "&a，剩余 &e" + msg.money(loan.remaining) + "。");
        Player lender = Bukkit.getPlayer(loan.lender);
        if (lender != null) {
            msg.send(lender, "&a" + borrower.getName() + " 还给你 &e" + msg.money(pay)
                    + "&a，该笔剩余 &e" + msg.money(loan.remaining) + "。");
        }
        return true;
    }

    /** 出借人强制扣款：只对逾期/违约借款生效。 */
    public boolean seize(Player lender, long id) {
        FriendLoan loan = store.friendLoan(id);
        if (loan == null || !loan.lender.equals(lender.getUniqueId())) {
            msg.send(lender, "&c借款 #" + id + " 不存在或不属于你。");
            return false;
        }
        if (!overdue(loan)) {
            msg.send(lender, "&c这笔借款还没逾期，不能强制扣款。");
            return false;
        }
        double available = plugin.economy().balance(loan.borrower);
        double take = Math.min(available, loan.remaining);
        if (take <= 0.01) {
            loan.status = FriendLoan.DEFAULTED;
            store.updateFriendLoan(loan);
            msg.send(lender, "&c对方余额为 0，已标记为违约，#" + id + " 进入坏账。");
            return false;
        }
        if (!plugin.economy().withdraw(loan.borrower, take)) {
            msg.send(lender, "&c扣款失败。");
            return false;
        }
        plugin.economy().deposit(lender.getUniqueId(), take);
        loan.remaining = round(loan.remaining - take);
        if (loan.remaining <= 0.01) {
            loan.remaining = 0;
            loan.status = FriendLoan.PAID;
        } else {
            loan.status = FriendLoan.DEFAULTED;
        }
        store.updateFriendLoan(loan);
        msg.send(lender, "&a已从 &f" + loan.borrowerName + " &a强制扣回 &e" + msg.money(take)
                + "&a，剩余 &e" + msg.money(loan.remaining) + "。");
        Player borrower = Bukkit.getPlayer(loan.borrower);
        if (borrower != null) {
            msg.send(borrower, "&c" + lender.getName() + " 对你的逾期借款 #" + id
                    + " 强制扣款 &e" + msg.money(take) + "&c，剩余 &e" + msg.money(loan.remaining) + "。");
        }
        return true;
    }

    private boolean overdue(FriendLoan loan) {
        return FriendLoan.OVERDUE.equals(loan.status) || FriendLoan.DEFAULTED.equals(loan.status)
                || (FriendLoan.ACTIVE.equals(loan.status) && loan.dueAt <= System.currentTimeMillis());
    }

    /** 后台任务：逾期罚息、信用扣分、违约标记。 */
    public void tick() {
        long now = System.currentTimeMillis();
        for (FriendLoan loan : store.overdueFriendLoans(now)) {
            if (FriendLoan.ACTIVE.equals(loan.status)) {
                loan.status = FriendLoan.OVERDUE;
                loan.overdueAt = now;
                loan.remaining = round(loan.remaining * (1 + penaltyRate()));
                store.updateFriendLoan(loan);
                plugin.finance().adjustCredit(loan.borrower, -15);
                notifyLoan(loan, "&c你在好友 &f" + loan.lenderName + " &c的借款 #" + loan.id
                        + " 已逾期，加收罚息后应还 &e" + msg.money(loan.remaining)
                        + "&c，信用分 -15。");
                Player lender = Bukkit.getPlayer(loan.lender);
                if (lender != null) {
                    msg.send(lender, "&e" + loan.borrowerName + " 的借款 #" + loan.id
                            + " 已逾期，应还 &e" + msg.money(loan.remaining) + "&e。");
                }
            } else if (FriendLoan.OVERDUE.equals(loan.status)
                    && now > loan.overdueAt + graceDays() * 86400000L) {
                loan.status = FriendLoan.DEFAULTED;
                store.updateFriendLoan(loan);
                plugin.finance().adjustCredit(loan.borrower, -40);
                notifyLoan(loan, "&4你的好友借款 #" + loan.id + " 已违约，信用分 -40，"
                        + "在还清前无法再申请好友借款。");
                Player lender = Bukkit.getPlayer(loan.lender);
                if (lender != null) {
                    msg.send(lender, "&4" + loan.borrowerName + " 的借款 #" + loan.id
                            + " 已违约，可用 &f/friend seize " + loan.id + " &4强制扣款。");
                }
            }
        }
    }

    private void notifyLoan(FriendLoan loan, String text) {
        Player borrower = Bukkit.getPlayer(loan.borrower);
        if (borrower != null) {
            msg.send(borrower, text);
        }
    }

    public String statusName(String status) {
        return switch (status) {
            case FriendLoan.PAID -> "&a已结清";
            case FriendLoan.OVERDUE -> "&c已逾期";
            case FriendLoan.DEFAULTED -> "&4已违约";
            default -> "&e进行中";
        };
    }

    private double round(double value) {
        return Math.round(value * 100D) / 100D;
    }
}
