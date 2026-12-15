package com.aurora.studio.plus.model;

import java.util.UUID;

/** 玩家队伍（组队系统，不是贷款团队）。 */
public final class Party {
    public long id;
    public String name;
    public UUID owner;
    public String ownerName;
    public long createdAt;

    public Party() {
    }

    public Party(String name, UUID owner, String ownerName) {
        this.name = name;
        this.owner = owner;
        this.ownerName = ownerName;
        this.createdAt = System.currentTimeMillis();
    }
}
