package net.frozenorb.potpvp.replay.event;

import java.util.Objects;
import net.frozenorb.potpvp.replay.model.ReplayData.Blob;

/** Payload is a stable domain schema (ReplayPayloads), never a serialized NMS packet. */
public final class ReplayEvent {
    public final ReplayEventType type;
    public final int tick,sequence,entityId;
    public final Blob payload;
    public ReplayEvent(ReplayEventType type,int tick,int sequence,int entityId,Blob payload) {
        if (tick<0 || sequence<0 || entityId<0) throw new IllegalArgumentException("Invalid event");
        this.type=Objects.requireNonNull(type); this.tick=tick; this.sequence=sequence; this.entityId=entityId;
        this.payload=Objects.requireNonNull(payload);
    }
}
