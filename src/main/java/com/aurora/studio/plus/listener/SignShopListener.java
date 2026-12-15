package com.aurora.studio.plus.listener;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.model.SignShop;
import com.aurora.studio.plus.service.SignShopService;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 牌子商店监听：写牌、右键购买、左键破坏返还。
 */
public final class SignShopListener implements Listener {

    private final AuroraPlusPlugin plugin;
    private final SignShopService service;

    public SignShopListener(AuroraPlusPlugin plugin, SignShopService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent event) {
        String first = event.getLine(0);
        if (first == null) {
            return;
        }
        String head = first.trim();
        if (!head.equalsIgnoreCase("[市场]") && !head.equalsIgnoreCase("[market]")
                && !head.equalsIgnoreCase("[商店]")) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("auroraplus.use")) {
            player.sendMessage(plugin.messages().prefixed("no-permission"));
            event.setCancelled(true);
            return;
        }
        Block block = event.getBlock();
        if (!(block.getState() instanceof Sign sign)) {
            return;
        }
        if (plugin.db().findSignShop(block.getWorld().getName(), block.getX(), block.getY(), block.getZ()) != null) {
            event.setCancelled(true);
            player.sendMessage(plugin.messages().prefixed("signshop.existing"));
            return;
        }
        String[] lines = {event.getLine(0), event.getLine(1), event.getLine(2), event.getLine(3)};
        SignShopService.CreateResult result = service.create(player, sign, lines);
        if (result != SignShopService.CreateResult.SUCCESS) {
            player.sendMessage(plugin.messages().prefixed("signshop." + keyOf(result)));
        } else {
            player.sendMessage(plugin.messages().prefixed("signshop.created"));
        }
    }

    private String keyOf(SignShopService.CreateResult result) {
        return switch (result) {
            case NO_ITEM -> "no-item";
            case BAD_PRICE -> "bad-price";
            case BAD_AMOUNT -> "bad-amount";
            default -> result.name().toLowerCase(java.util.Locale.ROOT);
        };
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Block block = event.getClickedBlock();
        if (block == null || !(block.getState() instanceof Sign)) {
            return;
        }
        SignShop shop = plugin.db().findSignShop(block.getWorld().getName(),
                block.getX(), block.getY(), block.getZ());
        if (shop == null) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            if (player.getUniqueId().equals(shop.ownerUuid()) || player.hasPermission("auroraplus.admin")) {
                event.setCancelled(true);
                service.remove(shop, true);
                block.setType(org.bukkit.Material.AIR);
                player.sendMessage(plugin.messages().prefixed("signshop.removed"));
            }
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            service.purchase(player, shop);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!(block.getState() instanceof Sign)) {
            return;
        }
        SignShop shop = plugin.db().findSignShop(block.getWorld().getName(),
                block.getX(), block.getY(), block.getZ());
        if (shop == null) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.getUniqueId().equals(shop.ownerUuid()) && !player.hasPermission("auroraplus.admin")) {
            event.setCancelled(true);
            player.sendMessage(plugin.messages().prefixed("signshop.not-owner"));
            return;
        }
        service.remove(shop, true);
        player.sendMessage(plugin.messages().prefixed("signshop.removed"));
    }
}
