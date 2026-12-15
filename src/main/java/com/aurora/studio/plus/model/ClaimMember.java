package com.aurora.studio.plus.model;

import java.util.UUID;

/** 领地信任成员。level: TRUSTED / MANAGER */
public final class ClaimMember {
    public long claimId;
    public UUID uuid;
    public String name;
    public String level = "TRUSTED";
    public long addedAt;
}
