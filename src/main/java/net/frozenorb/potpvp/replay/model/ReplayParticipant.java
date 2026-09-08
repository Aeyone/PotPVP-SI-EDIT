package net.frozenorb.potpvp.replay.model;

import java.util.*;

public final class ReplayParticipant {
    public final int entityId,team;
    public final UUID uuid;
    public final String name;
    public final List<ReplayData.Property> properties;
    public ReplayParticipant(int entityId,int team,UUID uuid,String name,Collection<ReplayData.Property> properties) {
        if (entityId<=0 || team<0 || name.isEmpty() || name.length()>16)
            throw new IllegalArgumentException("Invalid participant");
        this.entityId=entityId; this.team=team; this.uuid=Objects.requireNonNull(uuid); this.name=name;
        this.properties=ReplayData.list(properties);
    }
}
