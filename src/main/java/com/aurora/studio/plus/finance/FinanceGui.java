package com.aurora.studio.plus.finance;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.config.ConfigManager;
import com.aurora.studio.plus.config.MessageManager;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.BankAccount;
import com.aurora.studio.plus.model.GambleGame;
import com.aurora.studio.plus.model.Loan;
import com.aurora.studio.plus.model.LoanRequest;
import com.aurora.studio.plus.model.LoanTeam;
import com.aurora.studio.plus.model.LotteryRound;
import com.aurora.studio.plus.model.LotteryTicket;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 极光金融界面：银行、贷款、玩家借贷、信用卡、储蓄卡、彩票、十种游戏内博彩。
 */
public final class FinanceGui implements Listener {

    private static final long TIMEOUT = 60_000L;
    private static final String SEP = "&8&l▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬▬";
    private static final int[] GRID = new int[28];

    static {
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int column = 0; column < 7; column++) {
                GRID[index++] = 10 + row * 9 + column;
            }
        }
    }

    private enum Action {
        BANK_DEPOSIT, BANK_WITHDRAW, CREDIT_CASH, CREDIT_REPAY,
        DEBIT_DEPOSIT, DEBIT_WITHDRAW, LOAN_REPAY, LEND_CREATE,
        TEAM_CREATE, TEAM_DEPOSIT, TEAM_BORROW, TEAM_WITHDRAW
    }

    private record Pending(Action action, long loanId, long createdAt) {
    }

    public static final class Holder implements InventoryHolder {

        public enum View {
            HUB, BANK, CREDIT, DEBIT, LOANS, LOAN_BOARD, TEAMS, TEAM_DETAIL, LOTTERY, GAMBLE, GAME
        }

        private final View view;
        private int page;
        private long loanId;
        private long teamId;
        private String gameId = "";
        private double bet = 100.0D;
        private Inventory inventory;

        public Holder(View view) {
            this.view = view;
        }

        public View view() {
            return view;
        }

        public int page() {
            return page;
        }

        public Holder page(int page) {
            this.page = page;
            return this;
        }

        public long loanId() {
            return loanId;
        }

        public Holder loanId(long loanId) {
            this.loanId = loanId;
            return this;
        }

        public long teamId() {
            return teamId;
        }

        public Holder teamId(long teamId) {
            this.teamId = teamId;
            return this;
        }

        public String gameId() {
            return gameId;
        }

        public Holder gameId(String gameId) {
            this.gameId = gameId;
            return this;
        }

        public double bet() {
            return bet;
        }

        public Holder bet(double bet) {
            this.bet = bet;
            return this;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        public void inventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }

    private final AuroraPlusPlugin plugin;
    private final ConfigManager configs;
    private final MessageManager messages;
    private final SqlDatabase database;
    private final FinanceService finance;
    private final GambleService gamble;
    private final LotteryService lottery;
    private final EconomyProvider economy;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public FinanceGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.configs = plugin.configs();
        this.messages = plugin.messages();
        this.database = plugin.db();
        this.finance = plugin.finance();
        this.gamble = plugin.gamble();
        this.lottery = plugin.lottery();
        this.economy = plugin.economy();
    }

    // ------------------------------------------------------------------
    // 金融中心
    // ------------------------------------------------------------------

    public void openHub(Player player) {
        if (!configs.financeEnabled()) {
            player.sendMessage(messages.prefixed("finance.disabled"));
            return;
        }
        if (plugin.openExternalFinance(player)) {
            return;
        }
        BankAccount account = finance.account(player);
        Holder holder = new Holder(Holder.View.HUB);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l极光金融 &5&l| &9&l金融中心"));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.NETHER_STAR, "&6&l极光金融中心", List.of(
                SEP,
                "  &f&l▶ &6钱包余额: &e" + economy.format(economy.balance(player.getUniqueId())),
                "  &f&l▶ &6储蓄卡余额: &e" + economy.format(account.balance()),
                "  &f&l▶ &6信用卡欠款: &e" + economy.format(account.creditDebt()),
                "  &f&l▶ &6信用分: &e" + account.creditScore(),
                "  &f&l▶ &6彩票奖池: &e" + economy.format(lottery.currentRound().pot()),
                SEP,
                "",
                "&7所有资金均为服务器虚拟货币")));

        inventory.setItem(10, icon(Material.GOLD_INGOT, "&6&l银行储蓄", List.of(
                SEP,
                "  &f&l▶ &6存款余额: &e" + economy.format(account.balance()),
                "  &f&l▶ &6利息: &e" + String.format(Locale.ROOT, "%.2f%%", configs.bankInterestRate() * 100.0D)
                        + " &7/ " + configs.bankInterestMinutes() + "分钟",
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(11, icon(Material.WRITTEN_BOOK, "&6&l银行贷款", List.of(
                SEP,
                "  &f&l▶ &6最高可借: &e" + economy.format(finance.maxBankLoan(account)),
                "  &f&l▶ &6利率: &e" + finance.percent(finance.bankLoanRate(account)),
                "  &f&l▶ &6期限: &e" + configs.loanTermDays() + " 天",
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(12, icon(Material.PAPER, "&b&l玩家借贷", List.of(
                SEP,
                "  &f&l▶ &6向其他玩家借钱或放款",
                "  &f&l▶ &6当前需求: &e" + database.openLoanRequests().size() + " &7条",
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(13, icon(Material.GOLD_NUGGET, "&e&l信用卡", List.of(
                SEP,
                "  &f&l▶ &6额度: &e" + economy.format(account.creditLimit()),
                "  &f&l▶ &6欠款: &e" + economy.format(account.creditDebt()),
                "  &f&l▶ &6可用: &e" + economy.format(account.availableCredit()),
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(14, icon(Material.DIAMOND, "&a&l储蓄卡", List.of(
                SEP,
                "  &f&l▶ &6卡号: &7" + FinanceService.maskCard(account.cardNumber()),
                "  &f&l▶ &6余额: &e" + economy.format(account.balance()),
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(15, icon(Material.FIREWORK_ROCKET, "&d&l彩票", List.of(
                SEP,
                "  &f&l▶ &6奖池: &e" + economy.format(lottery.currentRound().pot()),
                "  &f&l▶ &6单价: &e" + economy.format(configs.lotteryTicketPrice()),
                "  &f&l▶ &6下期开奖: &e" + TimeUtil.dateTime(lottery.nextDrawAt(lottery.currentRound())),
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(16, icon(Material.DRAGON_BREATH, "&c&l游戏博彩", List.of(
                SEP,
                "  &f&l▶ &6十种玩法：猜硬币、骰子、轮盘……",
                "  &f&l▶ &c仅限游戏内虚拟币娱乐",
                "  &f&l▶ &4现实中禁止赌博",
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(17, icon(Material.SHIELD, "&c&l贷款团队", List.of(
                SEP,
                "  &f&l▶ &6玩家组建的普通贷款团队 / 高利贷团队",
                "  &f&l▶ &6团队资金池放款，逾期有惩罚",
                "  &f&l▶ &6团队数量: &e" + finance.teams().size() + " &7个",
                SEP,
                "",
                "&a点击进入")));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回主菜单", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    /**
     * 供 ArcMenu 等外部界面直接打开某个金融子页面。
     * 支持 hub / bank / loan / lend / credit / debit / lottery / gamble / team。
     */
    public void openNamed(Player player, String view) {
        if (!configs.financeEnabled()) {
            player.sendMessage(messages.prefixed("finance.disabled"));
            return;
        }
        String key = view == null ? "hub" : view.toLowerCase(Locale.ROOT);
        switch (key) {
            case "bank", "银行", "储蓄" -> openBank(player);
            case "loan", "贷款", "银行贷款" -> openLoans(player, 0);
            case "lend", "借贷", "玩家借贷" -> openLoanBoard(player, 0);
            case "credit", "信用卡" -> openCredit(player);
            case "debit", "储蓄卡" -> openDebit(player);
            case "lottery", "彩票" -> openLottery(player);
            case "gamble", "赌博", "博彩" -> openGamble(player);
            case "team", "团队", "贷款团队" -> openTeams(player, 0);
            default -> openHub(player);
        }
    }

    // ------------------------------------------------------------------
    // 银行贷款团队
    // ------------------------------------------------------------------

    public void openTeams(Player player, int page) {
        List<LoanTeam> teams = finance.teams();
        int maxPage = Math.max(0, (teams.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));
        Holder holder = new Holder(Holder.View.TEAMS).page(current);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l极光金融 &5&l| &9&l贷款团队 " + (current + 1) + "&7/" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.SHIELD, "&c&l贷款团队", List.of(
                SEP,
                "  &f&l▶ &6普通团队：低利率、低罚息",
                "  &f&l▶ &c高利贷团队：高利率、高罚息、宽限期短",
                "  &f&l▶ &6团队用资金池放款，队员可共同注资",
                SEP)));
        int start = current * GRID.length;
        int index = 0;
        for (int i = start; i < teams.size() && index < GRID.length; i++, index++) {
            inventory.setItem(GRID[index], teamIcon(teams.get(i)));
        }
        if (teams.isEmpty()) {
            inventory.setItem(GRID[0], icon(Material.BARRIER, "&7暂无贷款团队", List.of(SEP)));
        }
        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of()));
        inventory.setItem(48, icon(Material.WRITABLE_BOOK, "&a&l创建团队", List.of(
                SEP, "  &f&l▶ &6输入：&e名称 类型",
                "  &f&l▶ &7类型：&fnormal &7或 &cshark",
                "  &f&l▶ &7例如：&f极光钱庄 normal", SEP)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of()));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private ItemStack teamIcon(LoanTeam team) {
        List<String> lore = new ArrayList<>();
        lore.add(SEP);
        lore.add("  &f&l▶ &6编号: &e#" + team.id());
        lore.add("  &f&l▶ &6类型: " + (team.shark() ? "&c高利贷团队" : "&a普通贷款团队"));
        lore.add("  &f&l▶ &6队长: &f" + team.ownerName());
        lore.add("  &f&l▶ &6资金池: &e" + economy.format(team.pool()));
        lore.add("  &f&l▶ &6利率: &e" + finance.percent(team.rate()));
        lore.add("  &f&l▶ &6期限: &e" + team.days() + " 天");
        lore.add("  &f&l▶ &6逾期罚息: &c" + finance.percent(team.penaltyRate()) + " &7/天");
        lore.add("  &f&l▶ &6信用要求: &e" + team.minCredit());
        lore.add("  &f&l▶ &6成员: &e" + finance.teamMemberCount(team.id()) + " &7人");
        lore.add(SEP);
        lore.add("&a点击查看 / 加入 / 借款");
        return icon(team.shark() ? Material.NETHERITE_SWORD : Material.SHIELD,
                (team.shark() ? "&c&l" : "&a&l") + team.name(), lore);
    }

    public void openTeam(Player player, long teamId) {
        LoanTeam team = finance.team(teamId);
        if (team == null) {
            openTeams(player, 0);
            return;
        }
        Holder holder = new Holder(Holder.View.TEAM_DETAIL).teamId(teamId);
        Inventory inventory = Bukkit.createInventory(holder, 27,
                Text.color("&8&l贷款团队 &5&l| &9&l" + team.name()));
        holder.inventory(inventory);
        frame(inventory);
        boolean member = database.isTeamMember(teamId, player.getUniqueId());
        boolean owner = team.owner().equals(player.getUniqueId());
        inventory.setItem(4, icon(team.shark() ? Material.NETHERITE_SWORD : Material.SHIELD,
                (team.shark() ? "&c&l" : "&a&l") + team.name(), List.of(
                SEP,
                "  &f&l▶ &6类型: " + (team.shark() ? "&c高利贷团队" : "&a普通贷款团队"),
                "  &f&l▶ &6队长: &f" + team.ownerName(),
                "  &f&l▶ &6资金池: &e" + economy.format(team.pool()),
                "  &f&l▶ &6利率: &e" + finance.percent(team.rate()) + " &7/ " + team.days() + " 天",
                "  &f&l▶ &6逾期罚息: &c" + finance.percent(team.penaltyRate()) + " &7/天",
                "  &f&l▶ &6信用要求: &e" + team.minCredit(),
                "  &f&l▶ &6成员: &e" + finance.teamMemberCount(teamId) + " &7人",
                "  &f&l▶ &6我的身份: &f" + (owner ? "队长" : member ? "队员" : "路人"),
                SEP)));
        if (!member) {
            inventory.setItem(10, icon(Material.EMERALD, "&a&l加入团队", List.of(
                    SEP, "  &f&l▶ &6加入后可向资金池注资", SEP, "&a点击加入")));
        } else {
            inventory.setItem(10, icon(Material.GOLD_INGOT, "&6&l向资金池注资", List.of(
                    SEP, "  &f&l▶ &6把钱包的钱注入团队资金池", SEP, "&a点击输入金额")));
        }
        inventory.setItem(11, icon(Material.PAPER, "&e&l向团队借款", List.of(
                SEP,
                "  &f&l▶ &6最多可借: &e" + economy.format(Math.min(team.pool(), configs.teamMaxLoan())),
                "  &f&l▶ &6信用要求: &e" + team.minCredit(),
                "  &f&l▶ &6应还: &e" + finance.percent(team.rate()) + " 利息",
                SEP,
                "",
                "&a点击输入借款金额")));
        if (owner) {
            inventory.setItem(12, icon(Material.GOLD_BLOCK, "&6&l队长提取资金池", List.of(
                    SEP, "  &f&l▶ &6有未结清团队贷款时不可提取", SEP, "&a点击输入金额")));
        }
        inventory.setItem(15, icon(Material.BOOK, "&b&l团队贷款", List.of(
                SEP,
                "  &f&l▶ &6未结清: &e" + finance.teamLoans(teamId).size() + " &7笔",
                "  &f&l▶ &6点击在聊天栏查看", SEP)));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回团队列表", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ------------------------------------------------------------------
    // 银行 / 信用卡 / 储蓄卡
    // ------------------------------------------------------------------

    public void openBank(Player player) {
        BankAccount account = finance.account(player);
        Holder holder = new Holder(Holder.View.BANK);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l极光金融 &5&l| &9&l银行储蓄"));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.GOLD_INGOT, "&6&l储蓄账户", List.of(
                SEP,
                "  &f&l▶ &6持卡人: &f" + player.getName(),
                "  &f&l▶ &6卡号: &7" + FinanceService.maskCard(account.cardNumber()),
                "  &f&l▶ &6存款: &e" + economy.format(account.balance()),
                "  &f&l▶ &6钱包: &e" + economy.format(economy.balance(player.getUniqueId())),
                "  &f&l▶ &6利息: &e" + String.format(Locale.ROOT, "%.2f%%", configs.bankInterestRate() * 100.0D)
                        + " &7/ " + configs.bankInterestMinutes() + "分钟",
                SEP)));
        inventory.setItem(10, icon(Material.EMERALD, "&a&l存款", List.of(
                SEP, "  &f&l▶ &6把钱包里的钱存入储蓄卡", SEP, "", "&a点击输入金额")));
        inventory.setItem(11, icon(Material.GOLD_BLOCK, "&6&l取款", List.of(
                SEP, "  &f&l▶ &6从储蓄卡取到钱包", SEP, "", "&a点击输入金额")));
        inventory.setItem(13, icon(Material.WRITTEN_BOOK, "&e&l贷款", List.of(
                SEP, "  &f&l▶ &6查看可借额度与还款", SEP)));
        inventory.setItem(15, icon(Material.DIAMOND, "&b&l储蓄卡", List.of(
                SEP, "  &f&l▶ &6卡号: &7" + FinanceService.maskCard(account.cardNumber()), SEP)));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回金融中心", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openCredit(Player player) {
        BankAccount account = finance.account(player);
        Holder holder = new Holder(Holder.View.CREDIT);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l极光金融 &5&l| &9&l信用卡"));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.GOLD_NUGGET, "&e&l信用卡账单", List.of(
                SEP,
                "  &f&l▶ &6卡号: &7" + FinanceService.maskCard(account.cardNumber()),
                "  &f&l▶ &6总额度: &e" + economy.format(account.creditLimit()),
                "  &f&l▶ &6已用额度: &e" + economy.format(account.creditDebt()),
                "  &f&l▶ &6可用额度: &e" + economy.format(account.availableCredit()),
                "  &f&l▶ &6信用分: &e" + account.creditScore(),
                "  &f&l▶ &6利息: &e" + String.format(Locale.ROOT, "%.2f%%", configs.creditInterestRate() * 100.0D)
                        + " &7/ " + configs.creditInterestMinutes() + "分钟",
                SEP)));
        inventory.setItem(10, icon(Material.EMERALD, "&a&l信用卡取现", List.of(
                SEP, "  &f&l▶ &6在可用额度内取现到钱包", SEP, "", "&a点击输入金额")));
        inventory.setItem(11, icon(Material.GOLD_INGOT, "&6&l还款", List.of(
                SEP, "  &f&l▶ &6偿还信用卡欠款", SEP, "", "&a点击输入金额")));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回金融中心", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openDebit(Player player) {
        BankAccount account = finance.account(player);
        Holder holder = new Holder(Holder.View.DEBIT);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l极光金融 &5&l| &9&l储蓄卡"));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.DIAMOND, "&b&l储蓄卡", List.of(
                SEP,
                "  &f&l▶ &6卡号: &7" + FinanceService.maskCard(account.cardNumber()),
                "  &f&l▶ &6余额: &e" + economy.format(account.balance()),
                "  &f&l▶ &6钱包: &e" + economy.format(economy.balance(player.getUniqueId())),
                SEP)));
        inventory.setItem(10, icon(Material.GOLD_BLOCK, "&6&l取款", List.of(
                SEP, "  &f&l▶ &6从储蓄卡取到钱包", SEP, "", "&a点击输入金额")));
        inventory.setItem(11, icon(Material.EMERALD, "&a&l存款", List.of(
                SEP, "  &f&l▶ &6把钱包的钱存入储蓄卡", SEP, "", "&a点击输入金额")));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回金融中心", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ------------------------------------------------------------------
    // 贷款与玩家借贷
    // ------------------------------------------------------------------

    public void openLoans(Player player, int page) {
        List<Loan> loans = new ArrayList<>();
        for (Loan loan : database.loansByBorrower(player.getUniqueId())) {
            if (!Loan.PAID.equals(loan.status())) {
                loans.add(loan);
            }
        }
        for (Loan loan : database.loansByLender(player.getUniqueId())) {
            if (!Loan.PAID.equals(loan.status())) {
                loans.add(loan);
            }
        }
        int maxPage = Math.max(0, (loans.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));
        BankAccount account = finance.account(player);
        Holder holder = new Holder(Holder.View.LOANS).page(current);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l极光金融 &5&l| &9&l贷款 " + (current + 1) + "&7/" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.WRITTEN_BOOK, "&6&l贷款总览", List.of(
                SEP,
                "  &f&l▶ &6信用分: &e" + account.creditScore(),
                "  &f&l▶ &6信用卡欠款: &e" + economy.format(account.creditDebt()),
                "  &f&l▶ &6可借额度: &e" + economy.format(finance.maxBankLoan(account)),
                "  &f&l▶ &6银行贷款利率: &e" + finance.percent(finance.bankLoanRate(account)),
                SEP)));
        int start = current * GRID.length;
        int index = 0;
        for (int i = start; i < loans.size() && index < GRID.length; i++, index++) {
            inventory.setItem(GRID[index], loanIcon(loans.get(i), player));
        }
        if (loans.isEmpty()) {
            inventory.setItem(GRID[0], icon(Material.BARRIER, "&7暂无未结清贷款", List.of(SEP)));
        }
        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of(SEP, "  &f&l▶ &6当前: &e" + (current + 1), SEP)));
        inventory.setItem(47, icon(Material.EMERALD, "&a&l借 1,000", List.of(SEP, "  &f&l▶ &6点击申请银行贷款", SEP)));
        inventory.setItem(48, icon(Material.GOLD_INGOT, "&6&l借 5,000", List.of(SEP, "  &f&l▶ &6点击申请银行贷款", SEP)));
        inventory.setItem(49, icon(Material.DIAMOND, "&b&l借 10,000", List.of(SEP, "  &f&l▶ &6点击申请银行贷款", SEP)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of(SEP, "  &f&l▶ &6当前: &e" + (current + 1), SEP)));
        inventory.setItem(51, icon(Material.PAPER, "&b&l玩家借贷", List.of(SEP, "  &f&l▶ &6去借其他玩家的钱", SEP)));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private ItemStack loanIcon(Loan loan, Player viewer) {
        boolean mine = loan.borrower().equals(viewer.getUniqueId());
        List<String> lore = new ArrayList<>();
        lore.add(SEP);
        lore.add("  &f&l▶ &6编号: &e#" + loan.id());
        lore.add("  &f&l▶ &6类型: &f" + (loan.bankLoan() ? "银行贷款" : "玩家借贷"));
        lore.add("  &f&l▶ &6借款人: &f" + loan.borrowerName());
        if (!loan.bankLoan()) {
            lore.add("  &f&l▶ &6放款人: &f" + loan.lenderName());
        }
        lore.add("  &f&l▶ &6本金: &e" + economy.format(loan.principal()));
        lore.add("  &f&l▶ &6应还: &e" + economy.format(loan.remaining()));
        lore.add("  &f&l▶ &6利率: &e" + finance.percent(loan.rate()));
        lore.add("  &f&l▶ &6到期: &e" + TimeUtil.date(loan.dueAt()));
        lore.add("  &f&l▶ &6状态: " + (Loan.OVERDUE.equals(loan.status()) ? "&c逾期" : "&a正常"));
        lore.add(SEP);
        lore.add(mine ? "&a点击输入还款金额" : "&7等待借款人还款");
        return icon(mine ? Material.PAPER : Material.MAP, "&e&l贷款 #" + loan.id(), lore);
    }

    public void openLoanBoard(Player player, int page) {
        List<LoanRequest> requests = finance.openRequests();
        int maxPage = Math.max(0, (requests.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));
        Holder holder = new Holder(Holder.View.LOAN_BOARD).page(current);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l极光金融 &5&l| &9&l玩家借贷 " + (current + 1) + "&7/" + (maxPage + 1)));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.PAPER, "&b&l玩家借贷市场", List.of(
                SEP,
                "  &f&l▶ &6发布需求，等待其他玩家放款",
                "  &f&l▶ &6当前需求: &e" + requests.size() + " &7条",
                SEP,
                "",
                "&aShift+点击需求即可放款")));
        int start = current * GRID.length;
        int index = 0;
        for (int i = start; i < requests.size() && index < GRID.length; i++, index++) {
            inventory.setItem(GRID[index], requestIcon(requests.get(i), player));
        }
        if (requests.isEmpty()) {
            inventory.setItem(GRID[0], icon(Material.BARRIER, "&7暂无借款需求", List.of(SEP)));
        }
        inventory.setItem(45, icon(Material.ARROW, "&e&l上一页", List.of()));
        inventory.setItem(48, icon(Material.WRITABLE_BOOK, "&a&l发布借款需求", List.of(
                SEP, "  &f&l▶ &6输入：&e金额 利率 天数",
                "  &f&l▶ &7例如：&f1000 5 7 &7（5% / 7天）", SEP)));
        inventory.setItem(49, icon(Material.WRITTEN_BOOK, "&6&l我的贷款", List.of(SEP, "  &f&l▶ &6查看与还款", SEP)));
        inventory.setItem(50, icon(Material.ARROW, "&e&l下一页", List.of()));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private ItemStack requestIcon(LoanRequest request, Player viewer) {
        List<String> lore = new ArrayList<>();
        lore.add(SEP);
        lore.add("  &f&l▶ &6编号: &e#" + request.id());
        lore.add("  &f&l▶ &6借款人: &f" + request.borrowerName());
        lore.add("  &f&l▶ &6借款金额: &e" + economy.format(request.amount()));
        lore.add("  &f&l▶ &6利率: &e" + finance.percent(request.rate()));
        lore.add("  &f&l▶ &6期限: &e" + request.days() + " 天");
        lore.add("  &f&l▶ &6到期应还: &e" + economy.format(request.total()));
        lore.add("  &f&l▶ &6发布时间: &7" + TimeUtil.dateTime(request.createdAt()));
        lore.add(SEP);
        lore.add(request.borrower().equals(viewer.getUniqueId())
                ? "&7这是你自己的需求" : "&aShift+点击放款");
        return icon(Material.PAPER, "&b&l借款需求 #" + request.id(), lore);
    }

    // ------------------------------------------------------------------
    // 彩票
    // ------------------------------------------------------------------

    public void openLottery(Player player) {
        LotteryRound round = lottery.currentRound();
        Holder holder = new Holder(Holder.View.LOTTERY);
        Inventory inventory = Bukkit.createInventory(holder, 27, Text.color("&8&l极光金融 &5&l| &9&l彩票"));
        holder.inventory(inventory);
        frame(inventory);
        long left = Math.max(0L, lottery.nextDrawAt(round) - System.currentTimeMillis());
        inventory.setItem(4, icon(Material.FIREWORK_ROCKET, "&d&l极光彩票 第 " + round.id() + " 期", List.of(
                SEP,
                "  &f&l▶ &6奖池: &e" + economy.format(round.pot()),
                "  &f&l▶ &6单价: &e" + economy.format(configs.lotteryTicketPrice()),
                "  &f&l▶ &6距离开奖: &e" + TimeUtil.duration(left),
                "  &f&l▶ &6开奖号码: &73 位数字（000-999）",
                SEP,
                "  &f&l▶ &660% 奖池：三位全中",
                "  &f&l▶ &610% 奖池：后两位相同",
                "  &f&l▶ &65% 奖池：末位相同",
                "  &f&l▶ &7未中奖部分滚入下一期",
                SEP)));
        inventory.setItem(10, icon(Material.PAPER, "&a&l买 1 张", List.of(
                SEP, "  &f&l▶ &6花费: &e" + economy.format(configs.lotteryTicketPrice()), SEP)));
        inventory.setItem(11, icon(Material.MAP, "&a&l买 5 张", List.of(
                SEP, "  &f&l▶ &6花费: &e" + economy.format(configs.lotteryTicketPrice() * 5), SEP)));
        inventory.setItem(12, icon(Material.FILLED_MAP, "&a&l买 10 张", List.of(
                SEP, "  &f&l▶ &6花费: &e" + economy.format(configs.lotteryTicketPrice() * 10), SEP)));
        inventory.setItem(14, icon(Material.BOOK, "&b&l我的彩票", List.of(
                SEP, "  &f&l▶ &6点击在聊天栏查看最近 10 张", SEP)));
        inventory.setItem(22, icon(Material.OAK_DOOR, "&c&l返回金融中心", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ------------------------------------------------------------------
    // 博彩
    // ------------------------------------------------------------------

    public void openGamble(Player player) {
        if (!gamble.enabled()) {
            player.sendMessage(messages.prefixed("finance.gamble.disabled"));
            return;
        }
        Holder holder = new Holder(Holder.View.GAMBLE);
        Inventory inventory = Bukkit.createInventory(holder, 54, Text.color("&8&l极光金融 &5&l| &9&l游戏博彩"));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(Material.DRAGON_BREATH, "&c&l游戏博彩", List.of(
                SEP,
                "  &f&l▶ &6下注范围: &e" + economy.format(configs.gambleMinBet())
                        + " &7- &e" + economy.format(configs.gambleMaxBet()),
                "  &f&l▶ &4本功能仅为游戏内虚拟币娱乐",
                "  &f&l▶ &4现实中禁止赌博，赌博违法且有害",
                SEP)));
        int slot = 0;
        for (GambleGame game : gamble.games()) {
            List<String> lore = new ArrayList<>();
            lore.add(SEP);
            lore.add("  &f&l▶ &6规则: &7" + game.rules());
            lore.add("  &f&l▶ &6默认下注: &e100");
            lore.add(SEP);
            lore.add("&a点击进入");
            inventory.setItem(GRID[slot++], icon(game.material(), "&e&l" + game.displayName(), lore));
        }
        inventory.setItem(49, icon(Material.BARRIER, "&c&l返回金融中心", List.of()));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    public void openGame(Player player, GambleGame game, double bet) {
        Holder holder = new Holder(Holder.View.GAME).gameId(game.id()).bet(bet);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                Text.color("&8&l游戏博彩 &5&l| &9&l" + game.displayName()));
        holder.inventory(inventory);
        frame(inventory);
        inventory.setItem(4, icon(game.material(), "&e&l" + game.displayName(), List.of(
                SEP,
                "  &f&l▶ &6规则: &7" + game.rules(),
                "  &f&l▶ &6当前下注: &e" + economy.format(bet),
                "  &f&l▶ &6可用余额: &e" + economy.format(economy.balance(player.getUniqueId())),
                SEP)));
        List<GambleGame.Choice> choices = game.choices();
        if (!choices.isEmpty()) {
            if (game == GambleGame.LUCKY_NUMBER) {
                for (int i = 0; i < choices.size(); i++) {
                    GambleGame.Choice choice = choices.get(i);
                    inventory.setItem(10 + i, icon(Material.PAPER, "&e&l数字 " + choice.label(), List.of(
                            SEP, "  &f&l▶ &6下注: &e" + economy.format(bet), SEP, "&a点击开奖")));
                }
            } else {
                int[] slots = {11, 13, 15};
                for (int i = 0; i < choices.size() && i < slots.length; i++) {
                    GambleGame.Choice choice = choices.get(i);
                    inventory.setItem(slots[i], icon(Material.PAPER, "&e&l" + choice.label(), List.of(
                            SEP, "  &f&l▶ &6下注: &e" + economy.format(bet), SEP, "&a点击下注")));
                }
            }
        } else {
            inventory.setItem(13, icon(Material.EMERALD, "&a&l开始", List.of(
                    SEP,
                    "  &f&l▶ &6点击底部下注金额直接开奖",
                    SEP)));
        }
        inventory.setItem(45, icon(Material.GOLD_NUGGET, "&6&l下注 10", List.of(SEP)));
        inventory.setItem(46, icon(Material.GOLD_INGOT, "&6&l下注 100", List.of(SEP)));
        inventory.setItem(47, icon(Material.GOLD_BLOCK, "&6&l下注 1,000", List.of(SEP)));
        inventory.setItem(48, icon(Material.ARROW, "&c&l返回博彩大厅", List.of()));
        inventory.setItem(49, icon(Material.PAPER, "&f&l当前下注: &e" + economy.format(bet), List.of(
                SEP, "  &f&l▶ &6先选金额，再选选项", SEP)));
        inventory.setItem(53, icon(Material.BARRIER, "&c&l关闭", List.of()));
        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ------------------------------------------------------------------
    // 点击
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(top)) {
            return;
        }
        int slot = event.getRawSlot();
        switch (holder.view()) {
            case HUB -> handleHub(player, slot);
            case BANK -> handleBank(player, slot);
            case CREDIT -> handleCredit(player, slot);
            case DEBIT -> handleDebit(player, slot);
            case LOANS -> handleLoans(player, holder, slot);
            case LOAN_BOARD -> handleLoanBoard(player, holder, slot, event.isShiftClick());
            case TEAMS -> handleTeams(player, holder, slot);
            case TEAM_DETAIL -> handleTeamDetail(player, holder, slot);
            case LOTTERY -> handleLottery(player, slot);
            case GAMBLE -> handleGamble(player, slot);
            case GAME -> handleGame(player, holder, slot);
            default -> {
            }
        }
    }

    private void handleHub(Player player, int slot) {
        switch (slot) {
            case 10 -> openBank(player);
            case 11 -> openLoans(player, 0);
            case 12 -> openLoanBoard(player, 0);
            case 13 -> openCredit(player);
            case 14 -> openDebit(player);
            case 15 -> openLottery(player);
            case 16 -> openGamble(player);
            case 17 -> openTeams(player, 0);
            case 22 -> plugin.gui().openMain(player);
            default -> {
            }
        }
    }

    private void handleBank(Player player, int slot) {
        switch (slot) {
            case 10 -> prompt(player, Action.BANK_DEPOSIT, 0L, "finance.prompt.deposit");
            case 11 -> prompt(player, Action.BANK_WITHDRAW, 0L, "finance.prompt.withdraw");
            case 13 -> openLoans(player, 0);
            case 15 -> openDebit(player);
            case 22 -> openHub(player);
            default -> {
            }
        }
    }

    private void handleCredit(Player player, int slot) {
        switch (slot) {
            case 10 -> prompt(player, Action.CREDIT_CASH, 0L, "finance.prompt.cash");
            case 11 -> prompt(player, Action.CREDIT_REPAY, 0L, "finance.prompt.repay-credit");
            case 22 -> openHub(player);
            default -> {
            }
        }
    }

    private void handleDebit(Player player, int slot) {
        switch (slot) {
            case 10 -> prompt(player, Action.DEBIT_WITHDRAW, 0L, "finance.prompt.withdraw");
            case 11 -> prompt(player, Action.DEBIT_DEPOSIT, 0L, "finance.prompt.deposit");
            case 22 -> openHub(player);
            default -> {
            }
        }
    }

    private void handleLoans(Player player, Holder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<Loan> loans = new ArrayList<>();
            for (Loan loan : database.loansByBorrower(player.getUniqueId())) {
                if (!Loan.PAID.equals(loan.status())) {
                    loans.add(loan);
                }
            }
            for (Loan loan : database.loansByLender(player.getUniqueId())) {
                if (!Loan.PAID.equals(loan.status())) {
                    loans.add(loan);
                }
            }
            int absolute = holder.page() * GRID.length + index;
            if (absolute < loans.size() && loans.get(absolute).borrower().equals(player.getUniqueId())) {
                prompt(player, Action.LOAN_REPAY, loans.get(absolute).id(), "finance.prompt.repay-loan");
            }
            return;
        }
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openLoans(player, holder.page() - 1);
                }
            }
            case 47 -> {
                finance.borrowBank(player, 1000.0D);
                openLoans(player, holder.page());
            }
            case 48 -> {
                finance.borrowBank(player, 5000.0D);
                openLoans(player, holder.page());
            }
            case 49 -> {
                finance.borrowBank(player, 10000.0D);
                openLoans(player, holder.page());
            }
            case 50 -> openLoans(player, holder.page() + 1);
            case 51 -> openLoanBoard(player, 0);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleLoanBoard(Player player, Holder holder, int slot, boolean shift) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<LoanRequest> requests = finance.openRequests();
            int absolute = holder.page() * GRID.length + index;
            if (absolute < requests.size()) {
                LoanRequest request = requests.get(absolute);
                if (shift) {
                    finance.fundRequest(player, request.id());
                    openLoanBoard(player, holder.page());
                } else {
                    player.sendMessage(messages.prefixed("finance.lend.shift-hint"));
                }
            }
            return;
        }
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openLoanBoard(player, holder.page() - 1);
                }
            }
            case 48 -> prompt(player, Action.LEND_CREATE, 0L, "finance.prompt.lend-create");
            case 49 -> openLoans(player, 0);
            case 50 -> openLoanBoard(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleTeams(Player player, Holder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<LoanTeam> teams = finance.teams();
            int absolute = holder.page() * GRID.length + index;
            if (absolute < teams.size()) {
                openTeam(player, teams.get(absolute).id());
            }
            return;
        }
        switch (slot) {
            case 45 -> {
                if (holder.page() > 0) {
                    openTeams(player, holder.page() - 1);
                }
            }
            case 48 -> prompt(player, Action.TEAM_CREATE, 0L, "finance.prompt.team-create");
            case 50 -> openTeams(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleTeamDetail(Player player, Holder holder, int slot) {
        LoanTeam team = finance.team(holder.teamId());
        if (team == null) {
            openTeams(player, 0);
            return;
        }
        switch (slot) {
            case 10 -> {
                if (database.isTeamMember(team.id(), player.getUniqueId())) {
                    prompt(player, Action.TEAM_DEPOSIT, team.id(), "finance.prompt.team-deposit");
                } else {
                    finance.joinTeam(player, team.id());
                    openTeam(player, team.id());
                }
            }
            case 11 -> prompt(player, Action.TEAM_BORROW, team.id(), "finance.prompt.team-borrow");
            case 12 -> {
                if (team.owner().equals(player.getUniqueId())) {
                    prompt(player, Action.TEAM_WITHDRAW, team.id(), "finance.prompt.team-withdraw");
                }
            }
            case 15 -> {
                player.closeInventory();
                player.sendMessage(Text.color("&8&l▬▬▬ &b&l团队贷款 &8&l▬▬▬"));
                for (Loan loan : finance.teamLoans(team.id())) {
                    player.sendMessage(Text.color("  &f&l▶ &e#" + loan.id() + " &f" + loan.borrowerName()
                            + " &7应还 " + economy.format(loan.remaining())
                            + " &7到期 " + TimeUtil.date(loan.dueAt())));
                }
            }
            case 22 -> openTeams(player, 0);
            default -> {
            }
        }
    }

    private void handleLottery(Player player, int slot) {
        switch (slot) {
            case 10 -> {
                lottery.buy(player, 1);
                openLottery(player);
            }
            case 11 -> {
                lottery.buy(player, 5);
                openLottery(player);
            }
            case 12 -> {
                lottery.buy(player, 10);
                openLottery(player);
            }
            case 14 -> {
                player.closeInventory();
                player.sendMessage(Text.color("&8&l▬▬▬ &6&l我的彩票 &8&l▬▬▬"));
                for (LotteryTicket ticket : lottery.myTickets(player, 10)) {
                    player.sendMessage(Text.color("  &f&l▶ &e第 " + ticket.roundId() + " 期 &7"
                            + lottery.describeTicket(ticket)));
                }
            }
            case 22 -> openHub(player);
            default -> {
            }
        }
    }

    private void handleGamble(Player player, int slot) {
        int index = gridIndex(slot);
        if (index >= 0 && index < gamble.games().size()) {
            openGame(player, gamble.games().get(index), 100.0D);
            return;
        }
        switch (slot) {
            case 49 -> openHub(player);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleGame(Player player, Holder holder, int slot) {
        GambleGame game = GambleGame.byId(holder.gameId());
        if (game == null) {
            openGamble(player);
            return;
        }
        if (slot == 48) {
            openGamble(player);
            return;
        }
        if (slot == 53) {
            player.closeInventory();
            return;
        }
        if (slot == 13 && !game.needsChoice()) {
            gamble.play(player, game, holder.bet(), "");
            openGame(player, game, holder.bet());
            return;
        }
        if (slot == 45 || slot == 46 || slot == 47) {
            double bet = slot == 45 ? 10.0D : slot == 46 ? 100.0D : 1000.0D;
            if (game.needsChoice()) {
                openGame(player, game, bet);
            } else {
                gamble.play(player, game, bet, "");
                openGame(player, game, bet);
            }
            return;
        }
        GambleGame.Choice choice = null;
        if (game == GambleGame.LUCKY_NUMBER) {
            if (slot >= 10 && slot <= 19) {
                choice = game.choices().get(slot - 10);
            }
        } else if (slot == 11 && game.choices().size() > 0) {
            choice = game.choices().get(0);
        } else if (slot == 13 && game.choices().size() > 1) {
            choice = game.choices().get(1);
        } else if (slot == 15 && game.choices().size() > 2) {
            choice = game.choices().get(2);
        }
        if (choice != null) {
            gamble.play(player, game, holder.bet(), choice.id());
            openGame(player, game, holder.bet());
        }
    }

    // ------------------------------------------------------------------
    // 聊天输入
    // ------------------------------------------------------------------

    private void prompt(Player player, Action action, long loanId, String key) {
        pending.put(player.getUniqueId(), new Pending(action, loanId, System.currentTimeMillis()));
        player.closeInventory();
        player.sendMessage(messages.prefixed(key));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Pending action = pending.remove(event.getPlayer().getUniqueId());
        if (action == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (System.currentTimeMillis() - action.createdAt() > TIMEOUT) {
            Bukkit.getScheduler().runTask(plugin, () -> player.sendMessage(messages.prefixed("finance.timeout")));
            return;
        }
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.isEmpty() || text.equalsIgnoreCase("cancel") || text.equals("取消")) {
                player.sendMessage(messages.prefixed("finance.cancelled"));
                openHub(player);
                return;
            }
            switch (action.action()) {
                case BANK_DEPOSIT -> {
                    if (parseAmount(text) > 0) {
                        finance.deposit(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openBank(player);
                }
                case BANK_WITHDRAW -> {
                    if (parseAmount(text) > 0) {
                        finance.withdraw(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openBank(player);
                }
                case DEBIT_WITHDRAW -> {
                    if (parseAmount(text) > 0) {
                        finance.withdraw(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openDebit(player);
                }
                case DEBIT_DEPOSIT -> {
                    if (parseAmount(text) > 0) {
                        finance.deposit(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openDebit(player);
                }
                case CREDIT_CASH -> {
                    if (parseAmount(text) > 0) {
                        finance.creditCash(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openCredit(player);
                }
                case CREDIT_REPAY -> {
                    if (parseAmount(text) > 0) {
                        finance.creditRepay(player, parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openCredit(player);
                }
                case LOAN_REPAY -> {
                    double amount = parseAmount(text);
                    if (amount > 0) {
                        finance.repayLoan(player, action.loanId(), amount);
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openLoans(player, 0);
                }
                case TEAM_CREATE -> {
                    String[] parts = text.split("\\s+");
                    String name = parts[0];
                    String type = parts.length > 1 ? parts[1] : "normal";
                    finance.createTeam(player, name, type);
                    openTeams(player, 0);
                }
                case TEAM_DEPOSIT -> {
                    if (parseAmount(text) > 0) {
                        finance.depositTeam(player, action.loanId(), parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openTeam(player, action.loanId());
                }
                case TEAM_BORROW -> {
                    if (parseAmount(text) > 0) {
                        finance.borrowFromTeam(player, action.loanId(), parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openTeam(player, action.loanId());
                }
                case TEAM_WITHDRAW -> {
                    if (parseAmount(text) > 0) {
                        finance.withdrawTeam(player, action.loanId(), parseAmount(text));
                    } else {
                        player.sendMessage(messages.prefixed("finance.invalid-amount"));
                    }
                    openTeam(player, action.loanId());
                }
                case LEND_CREATE -> {
                    String[] parts = text.split("\\s+");
                    if (parts.length < 3) {
                        player.sendMessage(messages.prefixed("finance.lend.usage"));
                    } else {
                        double amount = parseAmount(parts[0]);
                        double rate = parseAmount(parts[1]);
                        int days;
                        try {
                            days = Integer.parseInt(parts[2].replaceAll("[^0-9]", ""));
                        } catch (NumberFormatException ex) {
                            days = 0;
                        }
                        if (rate > 1.0D) {
                            rate = rate / 100.0D;
                        }
                        if (amount <= 0 || days <= 0) {
                            player.sendMessage(messages.prefixed("finance.lend.usage"));
                        } else {
                            finance.createRequest(player, amount, rate, days);
                        }
                    }
                    openLoanBoard(player, 0);
                }
                default -> {
                }
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private double parseAmount(String text) {
        try {
            return Double.parseDouble(text.replace(",", "").replace("，", "").trim());
        } catch (NumberFormatException ex) {
            return -1.0D;
        }
    }

    private int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    private void frame(Inventory inventory) {
        ItemStack pane = icon(Material.BLACK_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, pane);
        }
        if (inventory.getSize() == 54) {
            for (int slot : GRID) {
                inventory.setItem(slot, null);
            }
        }
    }

    private ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(Text.color(name));
            if (lore != null && !lore.isEmpty()) {
                meta.setLore(Text.color(lore));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public void closeAll() {
        pending.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Holder) {
                player.closeInventory();
            }
        }
    }
}
