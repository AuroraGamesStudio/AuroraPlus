package com.aurora.studio.plus.mail;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.gui.MenuHolder;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Text;
import com.aurora.studio.plus.util.TimeUtil;
import com.aurora.studio.plus.util.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** 站内邮件界面：列表 / 详情 / 写信，全部走箱子 GUI。 */
public final class MailGui implements Listener {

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
    private final MailStore store;
    private final Msg msg;

    public MailGui(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.store = new MailStore(plugin);
        this.msg = plugin.msg();
    }

    public MailStore store() {
        return store;
    }

    // ==================================================================
    // 列表
    // ==================================================================

    public void openList(Player player) {
        openList(player, 0);
    }

    public void openList(Player player, int page) {
        List<MailStore.Mail> mails = store.list(player.getUniqueId());
        int maxPage = Math.max(0, (mails.size() - 1) / GRID.length);
        int current = Math.max(0, Math.min(page, maxPage));

        MenuHolder holder = new MenuHolder("mail", "LIST");
        Inventory inventory = Ui.chest(holder, 54, "&8邮箱 &7- &b站内信件");
        holder.page(current);
        Ui.frame(inventory);

        int unread = 0;
        for (MailStore.Mail mail : mails) {
            if (!mail.read()) {
                unread++;
            }
        }

        int from = current * GRID.length;
        for (int i = 0; i < GRID.length; i++) {
            int index = from + i;
            if (index >= mails.size()) {
                break;
            }
            inventory.setItem(GRID[i], item(mails.get(index)));
        }

        inventory.setItem(4, Ui.icon(Material.CHEST, "&b&l站内邮箱", List.of(
                Ui.SEP,
                "  &f&l▶ &6总信件: &e" + mails.size() + " &7封",
                "  &f&l▶ &6未读: &e" + unread + " &7封",
                "  &f&l▶ &6点击信纸查看全文",
                Ui.SEP)));

        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l上一页", "第 " + (current + 1) + " / " + (maxPage + 1) + " 页"));
        inventory.setItem(47, Ui.button(Material.WRITABLE_BOOK, "&a&l写邮件", "点击后依次输入收件人和内容"));
        inventory.setItem(48, Ui.button(Material.LIME_DYE, "&a&l全部标记已读", "把所有未读信件标为已读"));
        inventory.setItem(49, Ui.button(Material.LAVA_BUCKET, "&c&l清空邮箱", "删除自己的全部信件"));
        inventory.setItem(50, Ui.button(Material.ARROW, "&e&l下一页", "共 " + (maxPage + 1) + " 页"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));

        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    private ItemStack item(MailStore.Mail mail) {
        List<String> lore = new ArrayList<>();
        lore.add(Ui.SEP);
        lore.add("  &f&l▶ &6发件人: &e" + mail.sender());
        lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(mail.created()));
        lore.add("  &f&l▶ &6状态: " + (mail.read() ? "&7已读" : "&a未读"));
        lore.add("  &f&l▶ &6编号: &7#" + mail.id());
        lore.add("&7  ──────────");
        for (String line : wrap(mail.content(), 40, 4)) {
            lore.add("  &f" + line);
        }
        lore.add(Ui.SEP);
        lore.add("  &f&l▶ &b点击查看全文");
        lore.add(Ui.SEP);
        return Ui.icon(mail.read() ? Material.PAPER : Material.WRITTEN_BOOK,
                (mail.read() ? "&f" : "&a&l") + "来自 " + mail.sender(), lore);
    }

    // ==================================================================
    // 详情
    // ==================================================================

    public void openDetail(Player player, long id) {
        MailStore.Mail mail = store.find(player.getUniqueId(), id);
        if (mail == null) {
            msg.send(player, "&c这封信已经不在了。");
            openList(player);
            return;
        }
        if (!mail.read()) {
            store.markRead(player.getUniqueId(), id);
        }
        MenuHolder holder = new MenuHolder("mail", "DETAIL");
        Inventory inventory = Ui.chest(holder, 54, "&8邮箱 &7- &b信件 #" + id);
        holder.id(id);
        Ui.frame(inventory);

        List<String> lore = new ArrayList<>();
        lore.add(Ui.SEP);
        lore.add("  &f&l▶ &6发件人: &e" + mail.sender());
        lore.add("  &f&l▶ &6时间: &7" + TimeUtil.dateTime(mail.created()));
        lore.add("&7  ──────────");
        for (String line : wrap(mail.content(), 38, 14)) {
            lore.add("  &f" + line);
        }
        lore.add(Ui.SEP);
        inventory.setItem(4, Ui.icon(Material.WRITTEN_BOOK, "&e&l信件 #" + id, lore));

        OfflinePlayer sender = Bukkit.getOfflinePlayer(mail.sender());
        inventory.setItem(22, Ui.head(sender, "&b&l" + mail.sender(),
                List.of(Ui.SEP, "  &f&l▶ &6点击回信", Ui.SEP)));

        inventory.setItem(45, Ui.button(Material.ARROW, "&e&l返回邮箱", "回到信件列表"));
        inventory.setItem(49, Ui.button(Material.RED_DYE, "&c&l删除这封", "删除后无法恢复"));
        inventory.setItem(53, Ui.button(Material.BARRIER, "&c&l关闭"));

        com.aurora.studio.plus.util.Ui.nav(inventory);
        player.openInventory(inventory);
    }

    // ==================================================================
    // 写信
    // ==================================================================

    public void compose(Player player) {
        plugin.prompts().ask(player, "&7输入收件人名字：", name -> {
            if (name == null || name.isBlank()) {
                msg.send(player, "&c收件人不能为空。");
                return;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(name.trim());
            if (target.getName() == null && !target.hasPlayedBefore()) {
                msg.send(player, "&c找不到这个玩家：&f" + name);
                return;
            }
            String targetName = target.getName() == null ? name.trim() : target.getName();
            plugin.prompts().ask(player, "&7输入要寄给 &f" + targetName + " &7的内容：", content -> {
                if (content == null || content.isBlank()) {
                    msg.send(player, "&c内容不能为空。");
                    return;
                }
                if (content.length() > 400) {
                    content = content.substring(0, 400);
                }
                store.send(target.getUniqueId(), player.getName(), content);
                int unread = store.unread(target.getUniqueId());
                msg.send(player, "&a已寄给 &f" + targetName + "&a，对方有 &e" + unread + " &a封未读。");
                Player online = target.isOnline() ? target.getPlayer() : null;
                if (online != null) {
                    msg.send(online, "&e你收到一封新邮件，输入 &a/mail &e打开邮箱。");
                }
            });
        });
    }

    // ==================================================================
    // 事件
    // ==================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder() instanceof MenuHolder holder) || !"mail".equals(holder.owner())) {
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
        if ("LIST".equals(holder.view())) {
            handleList(player, holder, slot);
        } else {
            handleDetail(player, holder, slot);
        }
    }

    private void handleList(Player player, MenuHolder holder, int slot) {
        int index = gridIndex(slot);
        if (index >= 0) {
            List<MailStore.Mail> mails = store.list(player.getUniqueId());
            int target = holder.page() * GRID.length + index;
            if (target < mails.size()) {
                openDetail(player, mails.get(target).id());
            }
            return;
        }
        switch (slot) {
            case 45 -> openList(player, holder.page() - 1);
            case 47 -> compose(player);
            case 48 -> {
                store.markAllRead(player.getUniqueId());
                msg.send(player, "&a已全部标记为已读。");
                openList(player, holder.page());
            }
            case 49 -> {
                store.clear(player.getUniqueId());
                msg.send(player, "&a邮箱已清空。");
                openList(player, 0);
            }
            case 50 -> openList(player, holder.page() + 1);
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    private void handleDetail(Player player, MenuHolder holder, int slot) {
        switch (slot) {
            case 22 -> {
                MailStore.Mail mail = store.find(player.getUniqueId(), holder.id());
                String target = mail == null ? "" : mail.sender();
                player.closeInventory();
                if (target.isEmpty()) {
                    msg.send(player, "&c找不到这封信的发件人。");
                    return;
                }
                plugin.prompts().ask(player, "&7输入要回给 &f" + target + " &7的内容：", content -> {
                    if (content == null || content.isBlank()) {
                        msg.send(player, "&c内容不能为空。");
                        return;
                    }
                    OfflinePlayer sender = Bukkit.getOfflinePlayer(target);
                    store.send(sender.getUniqueId(), player.getName(),
                            content.length() > 400 ? content.substring(0, 400) : content);
                    msg.send(player, "&a回信已寄出。");
                    Player online = sender.isOnline() ? sender.getPlayer() : null;
                    if (online != null) {
                        msg.send(online, "&e你收到一封新邮件，输入 &a/mail &e打开邮箱。");
                    }
                });
            }
            case 45 -> openList(player, 0);
            case 49 -> {
                store.delete(player.getUniqueId(), holder.id());
                msg.send(player, "&7已删除信件 #" + holder.id());
                openList(player, 0);
            }
            case 53 -> player.closeInventory();
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder holder
                && "mail".equals(holder.owner())) {
            event.setCancelled(true);
        }
    }

    /** 上线提醒未读邮件。 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player player = event.getPlayer();
            if (!player.isOnline()) {
                return;
            }
            int unread = store.unread(player.getUniqueId());
            if (unread > 0) {
                msg.send(player, "&e你有 &a" + unread + " &e封未读邮件，输入 &a/mail &e打开邮箱。");
            }
        }, 40L);
    }

    private static int gridIndex(int slot) {
        for (int i = 0; i < GRID.length; i++) {
            if (GRID[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    /** 把长文本按宽度切成若干行，超出上限的用省略号收尾。 */
    private static List<String> wrap(String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null) {
            return lines;
        }
        String clean = Text.color(text).replace("\n", " ");
        int index = 0;
        while (index < clean.length() && lines.size() < maxLines) {
            int end = Math.min(clean.length(), index + width);
            lines.add(clean.substring(index, end));
            index = end;
        }
        if (index < clean.length() && !lines.isEmpty()) {
            lines.set(lines.size() - 1, lines.get(lines.size() - 1) + "…");
        }
        return lines;
    }
}