package com.aurora.studio.plus.model;

import java.util.UUID;

/** 玩家的一个家。 */
public final class Home {
    public long id;
    public UUID owner;
    public String name;
    public String world;
    public double x;
    public double y;
    public double z;
    public float yaw;
    public float pitch;
    public long createdAt;

    public Home() {
    }

    public Home(UUID owner, String name, String world, double x, double y, double z, float yaw, float pitch) {
        this.owner = owner;
        this.name = name;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.createdAt = System.currentTimeMillis();
    }
}
