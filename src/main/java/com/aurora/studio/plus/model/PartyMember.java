package com.aurora.studio.plus.model;

import java.util.UUID;

/** 队伍成员。role: OWNER / MEMBER */
public final class PartyMember {
    public long partyId;
    public UUID uuid;
    public String name;
    public String role = "MEMBER";
    public long joinedAt;
}
