package com.aurora.studio.plus.feature;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.MailboxEntry;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * 邮箱增强：物品邮件、批量发送、新手礼包。
 * 与现有 /mail 信箱共用 am_mailbox 表，物品以 Base64 序列化后存在 payload 里，
 * 领取逻辑沿用现有 ITEM 类型，不会出现「两种邮件两种解析」的割裂。
 */
public final class MailAdmin implements Listener, CommandExecutor {

    private final AuroraPlusPlugin plugin;

    public MailAdmin(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        ensureTables();
    }

    private Connection conn() {
        try {
            return plugin.db().connection();
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    private void ensureTables() {
        try (PreparedStatement ps = conn().prepareStatement(
                "CREATE TABLE IF NOT EXISTS ap_mail_newbie ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, payload MEDIUMTEXT, created BIGINT)")) {
            ps.executeUpdate();
        } catch (Exception e) {
            // MySQL 不支持 AUTOINCREMENT 语法，退回不带主键自增的简单表
            try (PreparedStatement ps = conn().prepareStatement(
                    "CREATE TABLE IF NOT EXISTS ap_mail_newbie (payload MEDIUMTEXT, created BIGINT)")) {
                ps.executeUpdate();
            } catch (Exception ignored) {
            }
        }
    }

    // ---------------- 序列化 ----------------

    public static String encode(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return null;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             BukkitObjectOutputStream data = new BukkitObjectOutputStream(out)) {
            data.writeObject(item);
            data.flush();
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) {
            return null;
        }
    }

    public static ItemStack decode(String payload) {
        if (payload == null || payload.isBlank()) return null;
        try (ByteArrayInputStream in = new ByteArrayInputStream(Base64.getDecoder().decode(payload));
             BukkitObjectInputStream data = new BukkitObjectInputStream(in)) {
            Object obj = data.readObject();
            return obj instanceof ItemStack ? (ItemStack) obj : null;
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------- 发送 ----------------

    private void sendItem(UUID owner, ItemStack item, String note) {
        MailboxEntry entry = new MailboxEntry();
        entry.owner(owner);
        entry.type(MailboxEntry.Type.ITEM);
        entry.payload(encode(item));
        entry.amount(item.getAmount());
        entry.currency("INTERNAL");
        entry.createdAt(System.currentTimeMillis());
        entry.note(note);
        plugin.db().insertMailbox(entry);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase();
        if (name.equals("mailnewbie")) {
            return newbie(sender, args);
        }
        // /mailgive <玩家|all> [数量]
        if (!(sender instanceof Player player)) {
            sender.sendMessage("只能在游戏内执行（需要手持物品）。");
            return true;
        }
        if (!player.hasPermission("auroraplus.mail.admin")) {
            player.sendMessage(ChatColor.RED + "没有权限，需要 auroraplus.mail.admin。");
            return true;
        }
        if (args.length < 1) {
            player.sendMessage(ChatColor.YELLOW + "用法：/mailgive <玩家|all> [数量] —— 把你手上的物品寄过去");
            return true;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            player.sendMessage(ChatColor.RED + "手上没有物品。");
            return true;
        }
        int amount = hand.getAmount();
        if (args.length >= 2) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack gift = hand.clone();
        gift.setAmount(amount);
        if (args[0].equalsIgnoreCase("all")) {
            int sent = 0;
            for (Player online : Bukkit.getOnlinePlayers()) {
                sendItem(online.getUniqueId(), gift, ChatColor.GOLD + "全服发放");
                sent++;
            }
            player.sendMessage(ChatColor.GREEN + "[邮箱] 已向 " + sent + " 名在线玩家发放 "
                    + gift.getType().name() + " ×" + amount);
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(ChatColor.RED + "找不到在线玩家 " + args[0] + "。");
            return true;
        }
        sendItem(target.getUniqueId(), gift, ChatColor.GOLD + "来自 " + player.getName());
        player.sendMessage(ChatColor.GREEN + "[邮箱] 已寄给 " + target.getName() + "：" + gift.getType().name() + " ×" + amount);
        return true;
    }

    private boolean newbie(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("只能在游戏内执行。");
            return true;
        }
        if (!player.hasPermission("auroraplus.mail.admin")) {
            player.sendMessage(ChatColor.RED + "没有权限。");
            return true;
        }
        String sub = args.length == 0 ? "list" : args[0].toLowerCase();
        switch (sub) {
            case "add" -> {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType() == Material.AIR) {
                    player.sendMessage(ChatColor.RED + "请手持要加入礼包的物品。");
                    return true;
                }
                try (PreparedStatement ps = conn().prepareStatement(
                        "INSERT INTO ap_mail_newbie (payload, created) VALUES (?,?)")) {
                    ps.setString(1, encode(hand));
                    ps.setLong(2, System.currentTimeMillis());
                    ps.executeUpdate();
                    player.sendMessage(ChatColor.GREEN + "[新手礼包] 已加入：" + hand.getType().name()
                            + " ×" + hand.getAmount() + "，共 " + count() + " 件");
                } catch (Exception e) {
                    player.sendMessage(ChatColor.RED + "写入失败：" + e.getMessage());
                }
            }
            case "clear" -> {
                try (PreparedStatement ps = conn().prepareStatement("DELETE FROM ap_mail_newbie")) {
                    ps.executeUpdate();
                    player.sendMessage(ChatColor.YELLOW + "[新手礼包] 已清空。");
                } catch (Exception ignored) {
                }
            }
            default -> player.sendMessage(ChatColor.AQUA + "[新手礼包] 共 " + count()
                    + " 件。/mailnewbie add 加入手持物品，/mailnewbie clear 清空。首次进入服务器的玩家会自动收到。");
        }
        return true;
    }

    private int count() {
        try (PreparedStatement ps = conn().prepareStatement("SELECT COUNT(*) FROM ap_mail_newbie");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (player.hasPlayedBefore()) return;
        List<String> payloads = new ArrayList<>();
        try (PreparedStatement ps = conn().prepareStatement("SELECT payload FROM ap_mail_newbie")) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) payloads.add(rs.getString(1));
            }
        } catch (Exception ignored) {
        }
        if (payloads.isEmpty()) return;
        for (String payload : payloads) {
            ItemStack item = decode(payload);
            if (item == null) continue;
            sendItem(player.getUniqueId(), item, ChatColor.GOLD + "新手礼包");
        }
        player.sendMessage(ChatColor.GREEN + "[邮箱] 新手礼包已送达，输入 /mail 打开信箱领取。");
    }
}