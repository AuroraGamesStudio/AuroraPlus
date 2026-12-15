package com.aurora.studio.plus.model;

import java.util.Locale;

/**
 * 交易记录类型。
 */
public enum RecordType {

    LIST("上架"),
    SOLD("售出"),
    BOUGHT("买入"),
    CANCEL("下架"),
    EXPIRE("过期"),
    BID("出价"),
    BUYOUT("一口价"),
    REFUND("退款"),
    CLAIM("领取"),
    PAY("转账"),
    STOCK_BUY("股票买入"),
    STOCK_SELL("股票卖出"),
    BANK_DEPOSIT("银行存款"),
    BANK_WITHDRAW("银行取款"),
    LOAN_BORROW("贷款借入"),
    LOAN_REPAY("贷款还款"),
    CREDIT_CASH("信用卡取现"),
    CREDIT_REPAY("信用卡还款"),
    LOTTERY_BUY("购买彩票"),
    LOTTERY_WIN("彩票中奖"),
    GAMBLE_BET("博彩下注"),
    GAMBLE_WIN("博彩赢得"),
    ADMIN("管理");

    private final String displayName;

    RecordType(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static RecordType byName(String name) {
        if (name == null) {
            return LIST;
        }
        try {
            return valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return LIST;
        }
    }
}
