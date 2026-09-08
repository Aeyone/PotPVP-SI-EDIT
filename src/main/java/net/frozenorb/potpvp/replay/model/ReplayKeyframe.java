package net.frozenorb.potpvp.replay.model;

import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayData.BlockState;

/** Complete state BEFORE eventIndex; seeking must rebuild entities and blocks from this state. */
public final class ReplayKeyframe {
    public final int tick,eventIndex;
    public final List<ReplayEntitySnapshot> entities;
    public final List<BlockState> blocks;
    public ReplayKeyframe(int tick,int eventIndex,Collection<ReplayEntitySnapshot> entities,Collection<BlockState> blocks) {
        if (tick<0 || eventIndex<0) throw new IllegalArgumentException("Invalid keyframe");
        this.tick=tick; this.eventIndex=eventIndex; this.entities=ReplayData.list(entities); this.blocks=ReplayData.list(blocks);
    }
}
