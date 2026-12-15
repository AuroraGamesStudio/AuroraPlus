package com.aurora.studio.plus.service;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.Listing;
import com.aurora.studio.plus.model.MailboxEntry;
import com.aurora.studio.plus.model.MarketRecord;
import com.aurora.studio.plus.model.RecordType;
import org.bukkit.entity.Player;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * 交易记录器：把上架、成交、出价等动作写进 am_records，供 /market transaction 查询。
 */
public final class RecordService {

    private static final SimpleDateFormat TIME = new SimpleDateFormat("MM-dd HH:mm");

    private final AuroraPlusPlugin plugin;

    public RecordService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean enabled() {
        return plugin.configs().recorderEnabled();
    }

    public void log(RecordType type, UUID actor, String actorName, UUID target, String targetName,
                    String itemName, int amount, double money, String currency, String note) {
        if (!enabled()) {
            return;
        }
        MarketRecord record = new MarketRecord();
        record.type(type);
        record.actorUuid(actor);
        record.actorName(actorName);
        record.targetUuid(target);
        record.targetName(targetName);
        record.itemName(itemName == null ? "" : itemName);
        record.amount(amount);
        record.money(money);
        record.currency(currency == null ? "INTERNAL" : currency);
        record.createdAt(System.currentTimeMillis());
        record.note(note == null ? "" : note);
        plugin.db().insertRecord(record);
    }

    public void logListing(Player seller, Listing listing, RecordType type, String note) {
        log(type, seller.getUniqueId(), seller.getName(), null, null,
                listing.itemName(), listing.amount(), listing.price(), listing.currency(), note);
    }

    public List<String> describe(List<MarketRecord> records) {
        List<String> lines = new ArrayList<>();
        for (MarketRecord record : records) {
            com.aurora.studio.plus.model.MoneyCurrency currency =
                    com.aurora.studio.plus.model.MoneyCurrency.byId(record.currency());
            String money = record.money() <= 0 ? "" : " &7| &e"
                    + plugin.economies().get(currency).format(record.money());
            String target = record.targetName() == null || record.targetName().isEmpty()
                    ? "" : " &7→ &f" + record.targetName();
            lines.add("&8[" + TIME.format(new Date(record.createdAt())) + "] &d"
                    + record.type().displayName() + " &f" + record.itemName()
                    + (record.amount() > 0 ? " &7x" + record.amount() : "")
                    + money + target
                    + (record.note() == null || record.note().isEmpty() ? "" : " &8(" + record.note() + ")"));
        }
        if (lines.isEmpty()) {
            lines.add("&7暂无记录。");
        }
        return lines;
    }

    public int purge(int days) {
        if (days <= 0) {
            return 0;
        }
        long before = System.currentTimeMillis() - days * 86400_000L;
        return plugin.db().purgeRecords(before);
    }

    public int count(UUID uuid) {
        return plugin.db().countRecords(uuid);
    }
}
