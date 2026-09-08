package net.frozenorb.potpvp.replay.model;

import java.util.*;
import net.frozenorb.potpvp.replay.event.ReplayEvent;
import net.frozenorb.potpvp.replay.model.ReplayData.BlockState;

public final class ReplayRecording {
    public final ReplayMetadata metadata;
    public final List<ReplayEntitySnapshot> initialEntities;
    public final List<BlockState> initialBlocks;
    public final List<ReplayEvent> events;
    public final List<ReplayKeyframe> keyframes;
    public final long estimatedBytes;
    public ReplayRecording(ReplayMetadata metadata,Collection<ReplayEntitySnapshot> initialEntities,
            Collection<BlockState> initialBlocks,Collection<ReplayEvent> events,Collection<ReplayKeyframe> keyframes) {
        this.metadata=Objects.requireNonNull(metadata); this.initialEntities=ReplayData.list(initialEntities);
        this.initialBlocks=ReplayData.list(initialBlocks); this.events=ReplayData.list(events); this.keyframes=ReplayData.list(keyframes);
        int lastTick=-1,lastSequence=-1;
        long bytes=1024L+this.initialBlocks.size()*64L;
        for (ReplayEntitySnapshot entity : this.initialEntities) bytes+=estimate(entity);
        for (ReplayEvent e:this.events) {
            bytes+=e.payload.size()+128L;
            if (e.tick>metadata.durationTicks || e.tick<lastTick || (e.tick==lastTick && e.sequence<=lastSequence))
                throw new IllegalArgumentException("Unordered event stream");
            lastTick=e.tick; lastSequence=e.sequence;
        }
        Set<Integer> ids=new HashSet<>();
        for (ReplayEntitySnapshot e:this.initialEntities)
            if (!ids.add(e.entityId)) throw new IllegalArgumentException("Duplicate initial entity");
        for (ReplayParticipant p:metadata.participants)
            if (!ids.contains(p.entityId)) throw new IllegalArgumentException("Participant missing initial snapshot");
        for (ReplayKeyframe frame : this.keyframes) {
            bytes+=64L+frame.blocks.size()*64L;
            for (ReplayEntitySnapshot entity : frame.entities) bytes+=estimate(entity);
        }
        estimatedBytes=bytes;
    }
    public static long estimate(ReplayEntitySnapshot entity) {
        long bytes=512L+entity.metadata.size()+entity.item.size()+entity.effects.size()*64L;
        for (net.frozenorb.potpvp.replay.model.ReplayData.Blob item : entity.inventory.contents) bytes+=item.size()+48L;
        for (net.frozenorb.potpvp.replay.model.ReplayData.Blob item : entity.inventory.armor) bytes+=item.size()+48L;
        return bytes;
    }
}
