package net.frozenorb.potpvp.replay.model;

import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

public final class ReplayEntitySnapshot {
    public enum Kind { PLAYER, ITEM, ARROW, FISHING_HOOK, SNOWBALL, EGG, ENDER_PEARL, SPLASH_POTION, EXPERIENCE_BOTTLE, FIREBALL, SMALL_FIREBALL }
    public final int entityId,ownerId,objectData;
    public final UUID uuid;
    public final Kind kind;
    public final Position position;
    public final Velocity velocity;
    public final float headYaw;
    public final Vitals vitals;
    public final Inventory inventory;
    public final List<Effect> effects;
    public final Blob metadata,item;

    public ReplayEntitySnapshot(int entityId,UUID uuid,Kind kind,int ownerId,int objectData,Position position,
            Velocity velocity,float headYaw,Vitals vitals,Inventory inventory,Collection<Effect> effects,Blob metadata,Blob item) {
        if (entityId<=0 || ownerId<0 || !Float.isFinite(headYaw)) throw new IllegalArgumentException("Invalid entity");
        this.entityId=entityId; this.uuid=Objects.requireNonNull(uuid); this.kind=Objects.requireNonNull(kind);
        this.ownerId=ownerId; this.objectData=objectData; this.position=Objects.requireNonNull(position);
        this.velocity=Objects.requireNonNull(velocity); this.headYaw=headYaw; this.vitals=Objects.requireNonNull(vitals);
        this.inventory=Objects.requireNonNull(inventory); this.effects=ReplayData.list(effects);
        this.metadata=Objects.requireNonNull(metadata); this.item=Objects.requireNonNull(item);
    }
}
