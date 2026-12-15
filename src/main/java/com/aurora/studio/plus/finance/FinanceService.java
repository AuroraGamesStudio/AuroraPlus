package com.aurora.studio.plus.finance;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SqlDatabase;
import com.aurora.studio.plus.economy.EconomyProvider;
import com.aurora.studio.plus.model.BankAccount;
import com.aurora.studio.plus.model.Loan;
import com.aurora.studio.plus.model.LoanRequest;
import com.aurora.studio.plus.model.LoanTeam;
import com.aurora.studio.plus.model.RecordType;
import com.aurora.studio.plus.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 银行、信用卡、银行贷款与玩家借贷。
 * 所有资金都走服务器默认货币，账户余额单独记账，避免与钱包重复计算。
 */
public final class FinanceService {

    private static final long DAY = 24L * 60L * 60L * 1000L;

    private final AuroraPlusPlugin plugin;
    private final SqlDatabase database;

    public FinanceService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.db();
    }

    public boolean enabled() {
        return plugin.configs().financeEnabled();
    }

    public BankAccount account(Player player) {
        BankAccount account = database.findBankAccount(player.getUniqueId());
        if (account == null) {
            account = new BankAccount();
            account.owner(player.getUniqueId());
            account.name(player.getName());
            account.creditScore(600);
            account.cardNumber(randomCardNumber());
            account.lastInterest(System.currentTimeMillis());
            account.lastCreditInterest(System.currentTimeMillis());
            account.createdAt(System.currentTimeMillis());
            refreshLimit(account);
            database.saveBankAccount(account);
        } else {
            refreshLimit(account);
            if (!player.getName().equals(account.name())) {
                account.name(player.getName());
                database.saveBankAccount(account);
            }
        }
        return account;
    }

    public BankAccount account(UUID uuid) {
        return database.findBankAccount(uuid);
    }

    public void refreshLimit(BankAccount account) {
        double limit = plugin.configs().creditBaseLimit()
                + Math.max(0, account.creditScore() - 500) * plugin.configs().creditScoreStep();
        account.creditLimit(Math.min(plugin.configs().creditMaxLimit(), limit));
    }

    private String randomCardNumber() {
        StringBuilder builder = new StringBuilder("6222");
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 12; i++) {
            builder.append(random.nextInt(10));
        }
        return builder.toString();
    }

    public static String maskCard(String card) {
        if (card == null || card.length() < 8) {
            return "6222 **** **** ****";
        }
        return card.substring(0, 4) + " **** **** " + card.substring(card.length() - 4);
    }

    // ------------------------------------------------------------------
    // 储蓄卡 / 银行账户
    // ------------------------------------------------------------------

    public boolean deposit(Player player, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(amount),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return false;
        }
        BankAccount account = account(player);
        if (!economy.withdraw(player.getUniqueId(), amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(amount),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return false;
        }
        account.balance(round(account.balance() + amount));
        database.saveBankAccount(account);
        record(RecordType.BANK_DEPOSIT, player, amount, "存入储蓄卡");
        player.sendMessage(plugin.messages().prefixed("finance.bank.deposited",
                "amount", economy.format(amount),
                "balance", economy.format(account.balance())));
        return true;
    }

    public boolean withdraw(Player player, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        BankAccount account = account(player);
        EconomyProvider economy = plugin.economy();
        if (account.balance() + 1.0E-6D < amount) {
            player.sendMessage(plugin.messages().prefixed("finance.bank.not-enough",
                    "amount", economy.format(amount),
                    "balance", economy.format(account.balance())));
            return false;
        }
        account.balance(round(account.balance() - amount));
        database.saveBankAccount(account);
        economy.deposit(player.getUniqueId(), amount);
        record(RecordType.BANK_WITHDRAW, player, amount, "从储蓄卡取款");
        player.sendMessage(plugin.messages().prefixed("finance.bank.withdrew",
                "amount", economy.format(amount),
                "balance", economy.format(account.balance())));
        return true;
    }

    // ------------------------------------------------------------------
    // 信用卡
    // ------------------------------------------------------------------

    public boolean creditCash(Player player, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        BankAccount account = account(player);
        if (account.blacklisted()) {
            player.sendMessage(plugin.messages().prefixed("finance.blacklisted"));
            return false;
        }
        if (account.creditDebt() + amount > account.creditLimit() + 1.0E-6D) {
            player.sendMessage(plugin.messages().prefixed("finance.credit.over-limit",
                    "available", plugin.economy().format(account.availableCredit())));
            return false;
        }
        account.creditDebt(round(account.creditDebt() + amount));
        database.saveBankAccount(account);
        plugin.economy().deposit(player.getUniqueId(), amount);
        record(RecordType.CREDIT_CASH, player, amount, "信用卡取现");
        player.sendMessage(plugin.messages().prefixed("finance.credit.cash",
                "amount", plugin.economy().format(amount),
                "debt", plugin.economy().format(account.creditDebt()),
                "available", plugin.economy().format(account.availableCredit())));
        return true;
    }

    public boolean creditRepay(Player player, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        BankAccount account = account(player);
        if (account.creditDebt() <= 0.0D) {
            player.sendMessage(plugin.messages().prefixed("finance.credit.no-debt"));
            return false;
        }
        double pay = Math.min(amount, account.creditDebt());
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), pay)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(pay),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return false;
        }
        economy.withdraw(player.getUniqueId(), pay);
        account.creditDebt(round(account.creditDebt() - pay));
        account.creditScore(account.creditScore() + 2);
        refreshLimit(account);
        database.saveBankAccount(account);
        record(RecordType.CREDIT_REPAY, player, pay, "偿还信用卡");
        player.sendMessage(plugin.messages().prefixed("finance.credit.repaid",
                "amount", economy.format(pay),
                "debt", economy.format(account.creditDebt())));
        return true;
    }

    public void accrueCreditInterest() {
        long now = System.currentTimeMillis();
        long interval = plugin.configs().creditInterestMinutes() * 60_000L;
        for (BankAccount account : database.bankAccounts()) {
            if (account.creditDebt() <= 0.0D) {
                continue;
            }
            if (now - account.lastCreditInterest() < interval) {
                continue;
            }
            double interest = round(account.creditDebt() * plugin.configs().creditInterestRate());
            account.creditDebt(round(account.creditDebt() + interest));
            account.lastCreditInterest(now);
            database.saveBankAccount(account);
            Player online = Bukkit.getPlayer(account.owner());
            if (online != null) {
                online.sendMessage(plugin.messages().prefixed("finance.credit.interest",
                        "amount", plugin.economy().format(interest),
                        "debt", plugin.economy().format(account.creditDebt())));
            }
        }
    }

    public void accrueBankInterest() {
        long now = System.currentTimeMillis();
        long interval = plugin.configs().bankInterestMinutes() * 60_000L;
        for (BankAccount account : database.bankAccounts()) {
            if (account.balance() <= 0.0D) {
                continue;
            }
            if (now - account.lastInterest() < interval) {
                continue;
            }
            double interest = round(account.balance() * plugin.configs().bankInterestRate());
            if (interest <= 0.0D) {
                continue;
            }
            account.balance(round(account.balance() + interest));
            account.lastInterest(now);
            database.saveBankAccount(account);
            Player online = Bukkit.getPlayer(account.owner());
            if (online != null) {
                online.sendMessage(plugin.messages().prefixed("finance.bank.interest",
                        "amount", plugin.economy().format(interest),
                        "balance", plugin.economy().format(account.balance())));
            }
        }
    }

    // ------------------------------------------------------------------
    // 银行贷款
    // ------------------------------------------------------------------

    public double bankLoanRate(BankAccount account) {
        double rate = plugin.configs().loanBaseRate() + Math.max(0, 700 - account.creditScore()) * 0.001D;
        return Math.max(0.01D, Math.min(0.50D, round4(rate)));
    }

    public double maxBankLoan(BankAccount account) {
        if (account.blacklisted()) {
            return 0.0D;
        }
        double outstanding = account.creditDebt();
        for (Loan loan : database.loansByBorrower(account.owner())) {
            if (loan.bankLoan() && !Loan.PAID.equals(loan.status())) {
                outstanding += loan.remaining();
            }
        }
        return Math.max(0.0D, round(account.creditLimit() * plugin.configs().loanMaxMultiplier() - outstanding));
    }

    public boolean borrowBank(Player player, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        BankAccount account = account(player);
        if (account.blacklisted()) {
            player.sendMessage(plugin.messages().prefixed("finance.blacklisted"));
            return false;
        }
        double max = maxBankLoan(account);
        if (amount > max + 1.0E-6D) {
            player.sendMessage(plugin.messages().prefixed("finance.loan.limit",
                    "max", plugin.economy().format(max)));
            return false;
        }
        long now = System.currentTimeMillis();
        double rate = bankLoanRate(account);
        Loan loan = new Loan();
        loan.borrower(player.getUniqueId());
        loan.borrowerName(player.getName());
        loan.principal(amount);
        loan.remaining(round(amount * (1.0D + rate)));
        loan.rate(rate);
        loan.dueAt(now + plugin.configs().loanTermDays() * DAY);
        loan.status(Loan.ACTIVE);
        loan.createdAt(now);
        if (database.insertLoan(loan) <= 0) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return false;
        }
        plugin.economy().deposit(player.getUniqueId(), amount);
        account.creditScore(account.creditScore() + 3);
        refreshLimit(account);
        database.saveBankAccount(account);
        record(RecordType.LOAN_BORROW, player, amount, "银行贷款 #" + loan.id());
        player.sendMessage(plugin.messages().prefixed("finance.loan.borrowed",
                "id", loan.id(),
                "amount", plugin.economy().format(amount),
                "rate", percent(rate),
                "total", plugin.economy().format(loan.remaining()),
                "due", TimeUtil.date(loan.dueAt())));
        return true;
    }

    public List<Loan> loans(Player player) {
        return database.loansByBorrower(player.getUniqueId());
    }

    public Loan loan(long id) {
        return database.findLoan(id);
    }

    public boolean repayLoan(Player player, long loanId, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        Loan loan = database.findLoan(loanId);
        if (loan == null || !loan.borrower().equals(player.getUniqueId())
                || Loan.PAID.equals(loan.status())) {
            player.sendMessage(plugin.messages().prefixed("finance.loan.not-found"));
            return false;
        }
        double pay = Math.min(amount, loan.remaining());
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), pay)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(pay),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return false;
        }
        economy.withdraw(player.getUniqueId(), pay);
        if (loan.teamLoan()) {
            LoanTeam team = database.findLoanTeam(loan.teamId());
            if (team != null) {
                team.pool(round(team.pool() + pay));
                database.updateTeamPool(team.id(), team.pool());
            }
        } else if (loan.lender() != null) {
            economy.deposit(loan.lender(), pay);
        }
        loan.remaining(round(loan.remaining() - pay));
        boolean wasDefaulted = Loan.DEFAULTED.equals(loan.status());
        boolean paid = loan.remaining() <= 0.01D;
        if (paid) {
            loan.remaining(0.0D);
            loan.status(Loan.PAID);
        }
        database.updateLoan(loan);
        BankAccount account = account(player);
        account.creditScore(account.creditScore() + (paid ? (loan.bankLoan() ? 15 : 8) : 2));
        if (paid && wasDefaulted) {
            account.blacklisted(false);
        }
        refreshLimit(account);
        database.saveBankAccount(account);
        record(RecordType.LOAN_REPAY, player, pay,
                "还款 #" + loan.id() + (loan.bankLoan() ? "（银行）" : "（玩家）"));
        player.sendMessage(plugin.messages().prefixed(
                paid ? "finance.loan.paid" : "finance.loan.repaid",
                "id", loan.id(),
                "amount", economy.format(pay),
                "remaining", economy.format(loan.remaining())));
        if (loan.lender() != null) {
            Player lender = Bukkit.getPlayer(loan.lender());
            if (lender != null) {
                lender.sendMessage(plugin.messages().prefixed("finance.lend.received",
                        "borrower", player.getName(),
                        "amount", economy.format(pay),
                        "remaining", economy.format(loan.remaining())));
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 玩家借贷
    // ------------------------------------------------------------------

    public boolean createRequest(Player player, double amount, double rate, int days) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        if (rate < 0.0D || rate > 0.5D) {
            player.sendMessage(plugin.messages().prefixed("finance.lend.bad-rate"));
            return false;
        }
        if (days < 1 || days > 30) {
            player.sendMessage(plugin.messages().prefixed("finance.lend.bad-days"));
            return false;
        }
        LoanRequest request = new LoanRequest();
        request.borrower(player.getUniqueId());
        request.borrowerName(player.getName());
        request.amount(amount);
        request.rate(round4(rate));
        request.days(days);
        request.createdAt(System.currentTimeMillis());
        if (database.insertLoanRequest(request) <= 0) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return false;
        }
        player.sendMessage(plugin.messages().prefixed("finance.lend.created",
                "id", request.id(),
                "amount", plugin.economy().format(amount),
                "rate", percent(request.rate()),
                "days", days,
                "total", plugin.economy().format(request.total())));
        return true;
    }

    public List<LoanRequest> openRequests() {
        return database.openLoanRequests();
    }

    public boolean fundRequest(Player lender, long requestId) {
        LoanRequest request = database.findLoanRequest(requestId);
        if (request == null || !LoanRequest.OPEN.equals(request.status())) {
            lender.sendMessage(plugin.messages().prefixed("finance.lend.gone"));
            return false;
        }
        if (request.borrower().equals(lender.getUniqueId())) {
            lender.sendMessage(plugin.messages().prefixed("finance.lend.own"));
            return false;
        }
        EconomyProvider economy = plugin.economy();
        if (!economy.has(lender.getUniqueId(), request.amount())) {
            lender.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(request.amount()),
                    "balance", economy.format(economy.balance(lender.getUniqueId()))));
            return false;
        }
        if (!economy.withdraw(lender.getUniqueId(), request.amount())) {
            lender.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return false;
        }
        economy.deposit(request.borrower(), request.amount());

        long now = System.currentTimeMillis();
        Loan loan = new Loan();
        loan.borrower(request.borrower());
        loan.borrowerName(request.borrowerName());
        loan.lender(lender.getUniqueId());
        loan.lenderName(lender.getName());
        loan.principal(request.amount());
        loan.remaining(round(request.total()));
        loan.rate(request.rate());
        loan.dueAt(now + request.days() * DAY);
        loan.status(Loan.ACTIVE);
        loan.createdAt(now);
        database.insertLoan(loan);
        database.updateLoanRequestStatus(request.id(), LoanRequest.FUNDED);
        record(RecordType.LOAN_BORROW, lender, request.amount(),
                "放款给 " + request.borrowerName() + " #" + loan.id());

        lender.sendMessage(plugin.messages().prefixed("finance.lend.funded",
                "id", loan.id(),
                "borrower", request.borrowerName(),
                "amount", economy.format(request.amount()),
                "total", economy.format(loan.remaining()),
                "due", TimeUtil.date(loan.dueAt())));
        Player borrower = Bukkit.getPlayer(request.borrower());
        if (borrower != null) {
            borrower.sendMessage(plugin.messages().prefixed("finance.lend.received",
                    "borrower", lender.getName(),
                    "amount", economy.format(request.amount()),
                    "total", economy.format(loan.remaining()),
                    "id", loan.id()));
        }
        return true;
    }

    public List<LoanRequest> requests(Player player) {
        return database.openLoanRequests();
    }


    // ------------------------------------------------------------------
    // 玩家贷款团队
    // ------------------------------------------------------------------

    public List<LoanTeam> teams() {
        return database.loanTeams();
    }

    public LoanTeam team(long id) {
        return database.findLoanTeam(id);
    }

    public boolean createTeam(Player player, String name, String type) {
        BankAccount account = account(player);
        if (account.blacklisted()) {
            player.sendMessage(plugin.messages().prefixed("finance.blacklisted"));
            return false;
        }
        String safeName = name == null ? "" : name.trim();
        if (safeName.length() < 2 || safeName.length() > 16) {
            player.sendMessage(plugin.messages().prefixed("finance.team.bad-name"));
            return false;
        }
        if (database.findLoanTeamByName(safeName) != null) {
            player.sendMessage(plugin.messages().prefixed("finance.team.exists"));
            return false;
        }
        if (database.countTeamsOf(player.getUniqueId()) >= plugin.configs().teamMaxPerPlayer()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.too-many"));
            return false;
        }
        boolean shark = "shark".equalsIgnoreCase(type) || "高利贷".equals(type);
        LoanTeam team = new LoanTeam();
        team.name(safeName);
        team.type(shark ? LoanTeam.SHARK : LoanTeam.NORMAL);
        team.owner(player.getUniqueId());
        team.ownerName(player.getName());
        team.pool(0.0D);
        team.rate(shark ? 0.30D : 0.08D);
        team.days(shark ? 3 : 7);
        team.penaltyRate(shark ? 0.30D : 0.10D);
        team.minCredit(shark ? 300 : 550);
        team.createdAt(System.currentTimeMillis());
        long id = database.createLoanTeam(team);
        if (id <= 0) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return false;
        }
        database.addTeamMember(id, player.getUniqueId(), player.getName(), "OWNER");
        player.sendMessage(plugin.messages().prefixed("finance.team.created",
                "id", id,
                "name", safeName,
                "type", team.typeName(),
                "rate", percent(team.rate()),
                "days", team.days()));
        return true;
    }

    public boolean joinTeam(Player player, long teamId) {
        LoanTeam team = database.findLoanTeam(teamId);
        if (team == null) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-found"));
            return false;
        }
        if (account(player).blacklisted()) {
            player.sendMessage(plugin.messages().prefixed("finance.blacklisted"));
            return false;
        }
        if (database.isTeamMember(teamId, player.getUniqueId())) {
            player.sendMessage(plugin.messages().prefixed("finance.team.already"));
            return false;
        }
        if (database.countTeamsOf(player.getUniqueId()) >= plugin.configs().teamMaxPerPlayer()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.too-many"));
            return false;
        }
        if (database.countTeamMembers(teamId) >= plugin.configs().teamMaxMembers()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.full"));
            return false;
        }
        database.addTeamMember(teamId, player.getUniqueId(), player.getName(), "MEMBER");
        player.sendMessage(plugin.messages().prefixed("finance.team.joined",
                "name", team.name(),
                "type", team.typeName()));
        return true;
    }

    public boolean depositTeam(Player player, long teamId, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        LoanTeam team = database.findLoanTeam(teamId);
        if (team == null) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-found"));
            return false;
        }
        if (!database.isTeamMember(teamId, player.getUniqueId())) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-member"));
            return false;
        }
        EconomyProvider economy = plugin.economy();
        if (!economy.has(player.getUniqueId(), amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.no-money",
                    "amount", economy.format(amount),
                    "balance", economy.format(economy.balance(player.getUniqueId()))));
            return false;
        }
        economy.withdraw(player.getUniqueId(), amount);
        team.pool(round(team.pool() + amount));
        database.updateTeamPool(team.id(), team.pool());
        player.sendMessage(plugin.messages().prefixed("finance.team.deposited",
                "name", team.name(),
                "amount", economy.format(amount),
                "pool", economy.format(team.pool())));
        return true;
    }

    public boolean withdrawTeam(Player player, long teamId, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        LoanTeam team = database.findLoanTeam(teamId);
        if (team == null) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-found"));
            return false;
        }
        if (!team.owner().equals(player.getUniqueId())) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-owner"));
            return false;
        }
        if (!database.loansByTeam(teamId).isEmpty()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.withdraw-blocked"));
            return false;
        }
        if (team.pool() + 1.0E-6D < amount) {
            player.sendMessage(plugin.messages().prefixed("finance.team.no-pool",
                    "pool", plugin.economy().format(team.pool())));
            return false;
        }
        team.pool(round(team.pool() - amount));
        database.updateTeamPool(team.id(), team.pool());
        plugin.economy().deposit(player.getUniqueId(), amount);
        player.sendMessage(plugin.messages().prefixed("finance.team.withdrawn",
                "name", team.name(),
                "amount", plugin.economy().format(amount),
                "pool", plugin.economy().format(team.pool())));
        return true;
    }

    public boolean borrowFromTeam(Player player, long teamId, double amount) {
        if (!validAmount(amount)) {
            player.sendMessage(plugin.messages().prefixed("finance.invalid-amount"));
            return false;
        }
        LoanTeam team = database.findLoanTeam(teamId);
        if (team == null) {
            player.sendMessage(plugin.messages().prefixed("finance.team.not-found"));
            return false;
        }
        BankAccount account = account(player);
        if (account.blacklisted()) {
            player.sendMessage(plugin.messages().prefixed("finance.blacklisted"));
            return false;
        }
        if (account.creditScore() < team.minCredit()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.low-credit",
                    "score", team.minCredit()));
            return false;
        }
        if (amount > plugin.configs().teamMaxLoan()) {
            player.sendMessage(plugin.messages().prefixed("finance.team.loan-limit",
                    "max", plugin.economy().format(plugin.configs().teamMaxLoan())));
            return false;
        }
        if (team.pool() + 1.0E-6D < amount) {
            player.sendMessage(plugin.messages().prefixed("finance.team.no-pool",
                    "pool", plugin.economy().format(team.pool())));
            return false;
        }
        long now = System.currentTimeMillis();
        Loan loan = new Loan();
        loan.borrower(player.getUniqueId());
        loan.borrowerName(player.getName());
        loan.lenderName(team.name());
        loan.principal(amount);
        loan.remaining(round(amount * (1.0D + team.rate())));
        loan.rate(team.rate());
        loan.dueAt(now + team.days() * DAY);
        loan.status(Loan.ACTIVE);
        loan.teamId(team.id());
        loan.createdAt(now);
        if (database.insertLoan(loan) <= 0) {
            player.sendMessage(plugin.messages().prefixed("finance.database-error"));
            return false;
        }
        team.pool(round(team.pool() - amount));
        database.updateTeamPool(team.id(), team.pool());
        plugin.economy().deposit(player.getUniqueId(), amount);
        record(RecordType.LOAN_BORROW, player, amount, "团队贷款 #" + loan.id() + " " + team.name());
        player.sendMessage(plugin.messages().prefixed("finance.team.borrowed",
                "id", loan.id(),
                "name", team.name(),
                "amount", plugin.economy().format(amount),
                "rate", percent(team.rate()),
                "total", plugin.economy().format(loan.remaining()),
                "due", TimeUtil.date(loan.dueAt())));
        return true;
    }

    public List<Loan> teamLoans(long teamId) {
        return database.loansByTeam(teamId);
    }

    public int teamMemberCount(long teamId) {
        return database.countTeamMembers(teamId);
    }

    public List<String> teamMembers(long teamId) {
        return database.teamMemberNames(teamId);
    }

    // ------------------------------------------------------------------
    // 逾期与任务
    // ------------------------------------------------------------------

    public void tick() {
        accrueBankInterest();
        accrueCreditInterest();
        checkOverdue();
    }

    public void checkOverdue() {
        long now = System.currentTimeMillis();
        for (Loan loan : database.activeLoans()) {
            if (loan.dueAt() <= 0L || loan.dueAt() > now || Loan.PAID.equals(loan.status())) {
                continue;
            }
            LoanTeam team = loan.teamLoan() ? database.findLoanTeam(loan.teamId()) : null;
            double penalty = team != null ? team.penaltyRate() : plugin.configs().loanOverduePenalty();
            if (Loan.ACTIVE.equals(loan.status())) {
                loan.status(Loan.OVERDUE);
                loan.overdueAt(now);
                loan.remaining(round(loan.remaining() * (1.0D + penalty)));
                loan.dueAt(now + DAY);
                database.updateLoan(loan);
                changeScore(loan.borrower(), -10);
                notify(loan.borrower(), "finance.loan.overdue",
                        "id", loan.id(),
                        "amount", plugin.economy().format(loan.remaining()),
                        "due", TimeUtil.date(loan.dueAt()));
                continue;
            }
            loan.remaining(round(loan.remaining() * (1.0D + penalty)));
            loan.dueAt(now + DAY);
            if (loan.overdueAt() > 0L
                    && now - loan.overdueAt() >= plugin.configs().loanGraceDays() * DAY) {
                defaultLoan(loan);
            } else {
                database.updateLoan(loan);
                notify(loan.borrower(), "finance.loan.overdue",
                        "id", loan.id(),
                        "amount", plugin.economy().format(loan.remaining()),
                        "due", TimeUtil.date(loan.dueAt()));
            }
        }
    }

    /** 逾期超过宽限期：列入黑名单、冻结信贷，并强制扣款。 */
    private void defaultLoan(Loan loan) {
        double remaining = loan.remaining();
        double collected = 0.0D;
        EconomyProvider economy = plugin.economy();

        double wallet = economy.balance(loan.borrower());
        if (wallet > 0.0D && remaining > 0.0D) {
            double take = Math.min(wallet, remaining);
            if (economy.withdraw(loan.borrower(), take)) {
                collected += take;
                remaining -= take;
            }
        }
        BankAccount account = database.findBankAccount(loan.borrower());
        if (account != null && account.balance() > 0.0D && remaining > 0.0D) {
            double take = Math.min(account.balance(), remaining);
            account.balance(round(account.balance() - take));
            collected += take;
            remaining -= take;
        }
        remaining = round(remaining);
        payLoanOwner(loan, collected);
        loan.remaining(remaining);
        if (remaining <= 0.01D) {
            loan.remaining(0.0D);
            loan.status(Loan.PAID);
            if (account != null) {
                account.blacklisted(false);
            }
            notify(loan.borrower(), "finance.loan.collected-paid",
                    "id", loan.id(),
                    "amount", plugin.economy().format(collected));
        } else {
            loan.status(Loan.DEFAULTED);
            if (account != null) {
                account.blacklisted(true);
                account.creditScore(account.creditScore() - 50);
                refreshLimit(account);
            }
            Bukkit.broadcastMessage(com.aurora.studio.plus.util.Text.color(
                    "&8[&c&l极光金融&8] &c" + loan.borrowerName() + " 的贷款 #" + loan.id()
                            + " 已逾期 " + plugin.configs().loanGraceDays() + " 天，被列入黑名单，尚欠 &6"
                            + economy.format(remaining) + "&c。"));
        }
        database.updateLoan(loan);
        if (account != null) {
            database.saveBankAccount(account);
        }
        if (collected > 0.0D) {
            record(RecordType.LOAN_REPAY, Bukkit.getOfflinePlayer(loan.borrower()).getName(),
                    loan.borrower(), collected, "逾期强制执行 #" + loan.id());
        }
    }

    private void payLoanOwner(Loan loan, double amount) {
        if (amount <= 0.0D) {
            return;
        }
        if (loan.teamLoan()) {
            LoanTeam team = database.findLoanTeam(loan.teamId());
            if (team != null) {
                team.pool(round(team.pool() + amount));
                database.updateTeamPool(team.id(), team.pool());
            }
        } else if (loan.lender() != null) {
            plugin.economy().deposit(loan.lender(), amount);
        }
    }

    /** 供好友借贷等外部模块调整信用分。 */
    public void adjustCredit(UUID owner, int delta) {
        changeScore(owner, delta);
    }

    private void changeScore(UUID owner, int delta) {
        BankAccount account = database.findBankAccount(owner);
        if (account != null) {
            account.creditScore(account.creditScore() + delta);
            refreshLimit(account);
            database.saveBankAccount(account);
        }
    }

    private void notify(UUID owner, String key, Object... replacements) {
        Player online = Bukkit.getPlayer(owner);
        if (online != null) {
            online.sendMessage(plugin.messages().prefixed(key, replacements));
        }
    }

    private void record(RecordType type, String actorName, UUID actor, double money, String note) {
        plugin.records().log(type, actor, actorName, null, null, "",
                0, money, plugin.economies().defaultCurrency().id(), note);
    }

    private void record(RecordType type, Player player, double money, String note) {
        plugin.records().log(type, player.getUniqueId(), player.getName(), null, null,
                "", 0, money, plugin.economies().defaultCurrency().id(), note);
    }

    private boolean validAmount(double amount) {
        return amount > 0.0D && !Double.isNaN(amount) && !Double.isInfinite(amount) && amount <= 1.0E9D;
    }

    private double round(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }

    private double round4(double value) {
        return Math.round(value * 10000.0D) / 10000.0D;
    }

    public String percent(double rate) {
        return String.format(Locale.ROOT, "%.2f%%", rate * 100.0D);
    }
}
