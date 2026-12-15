package com.aurora.studio.plus.hook;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.MoneyCurrency;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/**
 * PlaceholderAPI 占位符：
 * %auroramarket_balance%      默认货币余额
 * %auroramarket_balance_vault% / _points% / _internal%  指定货币余额
 * %auroramarket_balance_points_raw%                    指定货币原始数值
 * %auroramarket_listings%     在售商品数
 * %auroramarket_mailbox%      待领邮件
 * %auroramarket_sold%         成交笔数（作为卖家）
 * %auroramarket_bought%       购买笔数
 * %auroramarket_revenue%      售出总额
 * %auroramarket_spent%        购买总额
 * %auroramarket_limit%        上架上限
 * %auroramarket_currency%     默认货币符号
 * %auroramarket_stock_value%  持仓总市值
 * %auroramarket_stock_cost%   持仓总成本
 * %auroramarket_stock_profit% 持仓浮动盈亏
 * %auroramarket_bank_balance% 储蓄卡余额
 * %auroramarket_credit_debt%  信用卡欠款
 * %auroramarket_credit_limit% 信用卡额度
 * %auroramarket_credit_score% 信用分
 * %auroramarket_loan_remaining% 未结清贷款应还总额
 * %auroramarket_lottery_pot%  当前彩票奖池
 */
public final class MarketPlaceholders extends PlaceholderExpansion {

    private final AuroraPlusPlugin plugin;
    private final String identifier;

    public MarketPlaceholders(AuroraPlusPlugin plugin, String identifier) {
        this.plugin = plugin;
        this.identifier = identifier;
    }

    @Override
    public String getIdentifier() {
        return identifier;
    }

    @Override
    public String getAuthor() {
        return "AuroraGamesStudio";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null) {
            return "";
        }
        String key = params.toLowerCase(java.util.Locale.ROOT);

        if (key.startsWith("balance_")) {
            String suffix = key.substring("balance_".length());
            boolean raw = suffix.endsWith("_raw");
            if (raw) {
                suffix = suffix.substring(0, suffix.length() - "_raw".length());
            }
            MoneyCurrency target = MoneyCurrency.byId(suffix);
            if (!plugin.economies().available(target)) {
                return "";
            }
            com.aurora.studio.plus.economy.EconomyProvider provider = plugin.economies().get(target);
            double value = provider.balance(player.getUniqueId());
            return raw ? String.valueOf(value) : provider.format(value);
        }

        MoneyCurrency currency = plugin.economies().defaultCurrency();
        switch (key) {
            case "points":
                if (!plugin.economies().available(MoneyCurrency.POINTS)) {
                    return "";
                }
                return plugin.economies().get(MoneyCurrency.POINTS)
                        .format(plugin.economies().get(MoneyCurrency.POINTS).balance(player.getUniqueId()));
            case "money":
                return plugin.economies().format(currency,
                        plugin.economies().get(currency).balance(player.getUniqueId()));
            case "balance":
                return plugin.economies().format(currency,
                        plugin.economies().get(currency).balance(player.getUniqueId()));
            case "balance_raw":
                return String.valueOf(plugin.economies().get(currency).balance(player.getUniqueId()));
            case "listings":
                return String.valueOf(plugin.db().countBySeller(player.getUniqueId()));
            case "mailbox":
                return String.valueOf(plugin.db().countMailbox(player.getUniqueId()));
            case "sold":
                return String.valueOf(plugin.db().soldCount(player.getUniqueId()));
            case "bought":
                return String.valueOf(plugin.db().boughtCount(player.getUniqueId()));
            case "revenue":
                return plugin.economies().format(currency, plugin.db().revenue(player.getUniqueId()));
            case "spent":
                return plugin.economies().format(currency, plugin.db().spent(player.getUniqueId()));
            case "limit":
                if (player.isOnline() && player.getPlayer() != null) {
                    return String.valueOf(plugin.market().listingLimit(player.getPlayer()));
                }
                return String.valueOf(plugin.configs().maxListings());
            case "currency":
                return plugin.economies().symbol(currency);
            case "active":
                return String.valueOf(plugin.db().totalActive());
            case "stock_value":
                return plugin.economies().format(currency, plugin.stocks().marketValue(player.getUniqueId()));
            case "stock_cost":
                return plugin.economies().format(currency, plugin.stocks().costValue(player.getUniqueId()));
            case "stock_profit": {
                double profit = plugin.stocks().marketValue(player.getUniqueId())
                        - plugin.stocks().costValue(player.getUniqueId());
                return (profit >= 0 ? "+" : "-")
                        + plugin.economies().format(currency, Math.abs(profit));
            }
            case "bank_balance": {
                var account = plugin.finance().account(player.getUniqueId());
                return plugin.economies().format(currency, account == null ? 0.0D : account.balance());
            }
            case "credit_debt": {
                var account = plugin.finance().account(player.getUniqueId());
                return plugin.economies().format(currency, account == null ? 0.0D : account.creditDebt());
            }
            case "credit_limit": {
                var account = plugin.finance().account(player.getUniqueId());
                return plugin.economies().format(currency, account == null ? 0.0D : account.creditLimit());
            }
            case "credit_score": {
                var account = plugin.finance().account(player.getUniqueId());
                return String.valueOf(account == null ? 600 : account.creditScore());
            }
            case "loan_remaining": {
                double total = 0.0D;
                for (com.aurora.studio.plus.model.Loan loan : plugin.db().loansByBorrower(player.getUniqueId())) {
                    if (!com.aurora.studio.plus.model.Loan.PAID.equals(loan.status())) {
                        total += loan.remaining();
                    }
                }
                return plugin.economies().format(currency, total);
            }
            case "lottery_pot":
                return plugin.economies().format(currency, plugin.lottery().currentRound().pot());
            case "stock_shares": {
                long total = 0L;
                for (com.aurora.studio.plus.model.StockHolding holding
                        : plugin.stocks().holdings(player.getUniqueId())) {
                    total += holding.shares();
                }
                return String.valueOf(total);
            }
            default:
                return null;
        }
    }
}
