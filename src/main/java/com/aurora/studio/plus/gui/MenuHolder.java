package com.aurora.studio.plus.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.UUID;

/** 好友 / 队伍 / 领地界面共用的 Holder。 */
public final class MenuHolder implements InventoryHolder {

    private final String owner;
    private final String view;
    private Inventory inventory;
    private int page;
    private UUID target;
    private String targetName = "";
    private long id;

    public MenuHolder(String owner, String view) {
        this.owner = owner;
        this.view = view;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public void inventory(Inventory inventory) {
        this.inventory = inventory;
    }

    public String owner() {
        return owner;
    }

    public String view() {
        return view;
    }

    public int page() {
        return page;
    }

    public void page(int page) {
        this.page = page;
    }

    public UUID target() {
        return target;
    }

    public void target(UUID target) {
        this.target = target;
    }

    public String targetName() {
        return targetName;
    }

    public void targetName(String targetName) {
        this.targetName = targetName == null ? "" : targetName;
    }

    public long id() {
        return id;
    }

    public void id(long id) {
        this.id = id;
    }
}
