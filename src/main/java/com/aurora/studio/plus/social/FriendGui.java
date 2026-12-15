package com.aurora.studio.plus.social;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.model.FriendBorrowRequest;
import com.aurora.studio.plus.model.FriendLoan;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 好友界面：好友列表、申请、借款记录、好友详情。 */
public final class FriendGui implements Listener {

    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 7; col++) {
                GRID[index++] = 10 + row * 9 + col;
            }
        }
    }

    private final AuroraPlusPlugin plugin;
    private final FriendService friends;
    private final Msg msg;

    public FriendGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.friends = plugin.friends();
        this.msg = plugin.msg();
    }

    public void openList(Player player) {
        openList(player, 0);
    }

    private void openList(Player player, int page) {
        List<FriendService.FriendInfo> list = friends.friends(player);
        int maxPage = Math.max(0, (list.size() - 1) / GRID.length);
        MenuHolder holder = new MenuHolder("friend", "LIST");
        Inventory inventory = Ui.chest(holder, 54, "&8好友 &7- &b极光Plus");
        holder.page(page);
        Ui.frame(inventory);
        int from = page * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= list.size()) {
                break;
            }
            FriendService.FriendInfo info = list.get(index);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6状态: " + (info.online() ? "&a在线" : "&7离线"));
            lore.add("  &f&l▶ &6钱包: &e" + msg.money(info.balance()));
            lore.add("  &f&l▶ &6点击查看好友操作");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(info.uuid()),
                    "&e" + info.name(), lore));
        }
        int requestCount = friends.requests(player).size();
        int loanCount = activeLoans(player).size();
        inventory.setItem(45, Ui.button(Material.WRITABLE_BOOK, "&b&l好友申请 &7(" + requestCount + ")",
                "点击查看待处理申请", "同意后即可互相借钱"));
        inventory.setItem(46, Ui.button(Material.GOLD_INGOT, "&6&l借款记录 &7(" + loanCount + ")",
                "查看借出/借入与还款"));
        inventory.setItem(47, Ui.button(Material.NAME_TAG, "&a&l添加好友", "点击后输入玩家名字"));
        inventory.setItem(48, Ui.button(Material.ARROW, "&e&l上一页", "第 " + (page + 1) + " 页"));
        inventory.setItem(49, Ui.icon(Material.PAPER, "&f&l好友 &e" + list.size(),
                List.of(Ui.SEP, "  &f&l▶ &6好友数: &e" + list.size(), Ui.SEP)));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private List<FriendLoan> activeLoans(Player player) {
        List<FriendLoan> result = new ArrayList<>();
        for (FriendLoan loan : friends.loans(player)) {
            if (loan.active()) {
                result.add(loan);
            }
        }
        return result;
    }

    public void openRequests(Player player) {
        MenuHolder holder = new MenuHolder("friend", "REQUESTS");
        Inventory inventory = Ui.chest(holder, 54, "&8好友申请 &7- &b极光Plus");
        Ui.frame(inventory);
        List<FriendService.FriendRequestInfo> requests = friends.requests(player);
        for (int i = 0; i < GRID.length && i < requests.size(); i++) {
            FriendService.FriendRequestInfo request = requests.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &a左键：同意好友");
            lore.add("  &f&l▶ &c右键：忽略申请");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(request.uuid()),
                    "&e" + request.name(), lore));
        }
        if (requests.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.PAPER, "&7暂无好友申请", "用 /friend add <玩家> 加好友"));
        }
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回好友列表"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openLoans(Player player) {
        MenuHolder holder = new MenuHolder("friend", "LOANS");
        Inventory inventory = Ui.chest(holder, 54, "&8借款记录 &7- &b极光Plus");
        Ui.frame(inventory);
        List<FriendLoan> loans = friends.loans(player);
        for (int i = 0; i < GRID.length && i < loans.size(); i++) {
            FriendLoan loan = loans.get(i);
            boolean lend = loan.lender.equals(player.getUniqueId());
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6编号: &e#" + loan.id);
            lore.add("  &f&l▶ &6对象: &f" + (lend ? loan.borrowerName : loan.lenderName)
                    + (lend ? " &7(你借给他)" : " &7(你向他借)"));
            lore.add("  &f&l▶ &6本金: &e" + msg.money(loan.principal) + " &6剩余: &e" + msg.money(loan.remaining));
            lore.add("  &f&l▶ &6利率: &e" + String.format(Locale.ROOT, "%.0f%%", loan.rate * 100)
                    + " &6到期: &f" + TimeUtil.dateTime(loan.dueAt));
            lore.add("  &f&l▶ &6状态: " + friends.statusName(loan.status));
            lore.add(Ui.SEP);
            if (!lend && loan.active()) {
                lore.add("  &f&l▶ &a左键：立即还清");
            } else if (lend && (FriendLoan.OVERDUE.equals(loan.status)
                    || FriendLoan.DEFAULTED.equals(loan.status))) {
                lore.add("  &f&l▶ &c左键：强制扣款");
            }
            Material material = FriendLoan.PAID.equals(loan.status) ? Material.LIME_DYE
                    : FriendLoan.OVERDUE.equals(loan.status) || FriendLoan.DEFAULTED.equals(loan.status)
                    ? Material.RED_DYE : Material.GOLD_NUGGET;
            inventory.setItem(GRID[i], Ui.icon(material, "&e" + (lend ? "借出" : "借入") + " #" + loan.id, lore));
        }
        if (loans.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.PAPER, "&7暂无借款记录",
                    "向好友借钱：/friend loan <好友> <金额> <天数>"));
        }
        int pending = friends.borrowRequests(player).size();
        inventory.setItem(45, Ui.button(Material.PAPER, "&b&l待批借款 &7(" + pending + ")",
                "好友向你申请的借款", "左键批准 / 右键拒绝"));
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回好友列表"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openBorrowRequests(Player player) {
        MenuHolder holder = new MenuHolder("friend", "BORROWS");
        Inventory inventory = Ui.chest(holder, 54, "&8待批借款 &7- &b极光Plus");
        Ui.frame(inventory);
        List<FriendBorrowRequest> requests = friends.borrowRequests(player);
        for (int i = 0; i < GRID.length && i < requests.size(); i++) {
            FriendBorrowRequest request = requests.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(Ui.SEP);
            lore.add("  &f&l▶ &6编号: &e#" + request.id);
            lore.add("  &f&l▶ &6借款人: &f" + request.borrowerName);
            lore.add("  &f&l▶ &6金额: &e" + msg.money(request.amount)
                    + " &6利息: &e" + String.format(Locale.ROOT, "%.0f%%", request.rate * 100));
            lore.add("  &f&l▶ &6期限: &e" + request.days + " &6天，应还 &e"
                    + msg.money(request.amount * (1 + request.rate)));
            lore.add("  &f&l▶ &a左键放款 / &c右键拒绝");
            lore.add(Ui.SEP);
            inventory.setItem(GRID[i], Ui.head(Bukkit.getOfflinePlayer(request.borrower),
                    "&e" + request.borrowerName, lore));
        }
        if (requests.isEmpty()) {
            inventory.setItem(22, Ui.button(Material.PAPER, "&7暂无待批借款", "好友发来的借款申请会出现在这里"));
        }
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回借款记录"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openDetail(Player player, FriendService.FriendInfo info) {
        MenuHolder holder = new MenuHolder("friend", "DETAIL");
        Inventory inventory = Ui.chest(holder, 54, "&8好友 &7- &e" + info.name());
        holder.target(info.uuid());
        holder.targetName(info.name());
        Ui.frame(inventory);
        inventory.setItem(13, Ui.head(Bukkit.getOfflinePlayer(info.uuid()), "&e&l" + info.name(), List.of(
                Ui.SEP,
                "  &f&l▶ &6状态: " + (info.online() ? "&a在线" : "&7离线"),
                "  &f&l▶ &6钱包: &e" + msg.money(info.balance()),
                Ui.SEP)));
        inventory.setItem(20, Ui.button(Material.GOLD_INGOT, "&6&l向他借钱",
                "输入：金额 天数（例 5000 7）",
                "利息 " + String.format(Locale.ROOT, "%.0f%%", friends.rate() * 100)));
        inventory.setItem(24, Ui.button(Material.PAPER, "&b&l发私聊", "点击后输入消息内容"));
        inventory.setItem(29, Ui.button(Material.BARRIER, "&c&l删除好友", "解除好友关系"));
        inventory.setItem(48, Ui.button(Material.OAK_DOOR, "&c&l返回好友列表"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder holder)
                || !holder.owner().equals("friend")) {
            return;
        }
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        switch (holder.view()) {
            case "LIST" -> handleList(player, holder, slot);
            case "REQUESTS" -> handleRequests(player, slot, event.isRightClick());
            case "LOANS" -> handleLoans(player, slot);
            case "BORROWS" -> handleBorrows(player, slot, event.isRightClick());
            case "DETAIL" -> handleDetail(player, holder, slot);
            default -> {
            }
        }
    }

    private void handleList(Player player, MenuHolder holder, int slot) {
        if (isGrid(slot)) {
            List<FriendService.FriendInfo> list = friends.friends(player);
            int index = holder.page() * GRID.length + gridIndex(slot);
            if (index >= 0 && index < list.size()) {
                openDetail(player, list.get(index));
            }
            return;
        }
        switch (slot) {
            case 45 -> openRequests(player);
            case 46 -> openLoans(player);
            case 47 -> plugin.prompts().ask(player, "&7输入要添加的玩家名字：", input -> {
                friends.addFriend(player, input.trim());
                openList(player);
            });
            case 48 -> {
                if (holder.page() > 0) {
                    openList(player, holder.page() - 1);
                }
            }
            case 50 -> openList(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleRequests(Player player, int slot, boolean rightClick) {
        if (slot == 48) {
            openList(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<FriendService.FriendRequestInfo> requests = friends.requests(player);
        int index = gridIndex(slot);
        if (index >= requests.size()) {
            return;
        }
        FriendService.FriendRequestInfo request = requests.get(index);
        if (rightClick) {
            friends.deny(player, request.name());
        } else {
            friends.accept(player, request.name());
        }
        openRequests(player);
    }

    private void handleLoans(Player player, int slot) {
        if (slot == 48) {
            openList(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 45) {
            openBorrowRequests(player);
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<FriendLoan> loans = friends.loans(player);
        int index = gridIndex(slot);
        if (index >= loans.size()) {
            return;
        }
        FriendLoan loan = loans.get(index);
        if (loan.borrower.equals(player.getUniqueId()) && loan.active()) {
            friends.repay(player, loan.id, loan.remaining);
        } else if (loan.lender.equals(player.getUniqueId()) && loan.active()
                && (FriendLoan.OVERDUE.equals(loan.status) || FriendLoan.DEFAULTED.equals(loan.status))) {
            friends.seize(player, loan.id);
        } else {
            msg.send(player, "&7这笔借款当前没有可执行的操作。");
        }
        openLoans(player);
    }

    private void handleBorrows(Player player, int slot, boolean rightClick) {
        if (slot == 48) {
            openLoans(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (!isGrid(slot)) {
            return;
        }
        List<FriendBorrowRequest> requests = friends.borrowRequests(player);
        int index = gridIndex(slot);
        if (index >= requests.size()) {
            return;
        }
        FriendBorrowRequest request = requests.get(index);
        if (rightClick) {
            friends.decline(player, request.id);
        } else {
            friends.approve(player, request.id);
        }
        openBorrowRequests(player);
    }

    private void handleDetail(Player player, MenuHolder holder, int slot) {
        switch (slot) {
            case 20 -> plugin.prompts().ask(player, "&7输入：&f金额 天数&7（例：5000 7）", input -> {
                String[] parts = input.trim().split("\\s+");
                if (parts.length < 2) {
                    msg.send(player, "&c格式：金额 天数，例如 5000 7");
                    return;
                }
                try {
                    friends.requestBorrow(player, holder.targetName(),
                            Double.parseDouble(parts[0]), Integer.parseInt(parts[1]));
                } catch (NumberFormatException ex) {
                    msg.send(player, "&c金额或天数格式不对。");
                }
            });
            case 24 -> plugin.prompts().ask(player, "&7输入要发给 &f" + holder.targetName() + " &7的消息：", input ->
                    plugin.chat().send(player, holder.targetName(), input));
            case 29 -> {
                friends.remove(player, holder.targetName());
                openList(player);
            }
            case 48 -> openList(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private boolean isGrid(int slot) {
        for (int grid : GRID) {
            if (grid == slot) {
                return true;
            }
        }
        return false;
    }

    private int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof MenuHolder holder && holder.owner().equals("friend")) {
            event.setCancelled(true);
        }
    }
}
