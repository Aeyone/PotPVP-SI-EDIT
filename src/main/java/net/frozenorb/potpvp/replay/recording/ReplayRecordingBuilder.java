package net.frozenorb.potpvp.replay.recording;

import java.util.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

/** Main-thread-owned mutable capture buffer; finish returns immutable data for IO. */
public final class ReplayRecordingBuilder {
    private final ReplayMetadata metadata;
    private final List<ReplayEntitySnapshot> initial;
    private final List<ReplayEvent> events=new ArrayList<>();
    private final Map<BlockPosition,BlockState> originals=new LinkedHashMap<>();
    private final int maxEvents,maxTicks;
    private final long maxBytes;
    private long bytes;
    private int lastTick=-1,sequence;
    private boolean closed,truncated;
    public ReplayRecordingBuilder(ReplayMetadata metadata,List<ReplayEntitySnapshot> initial,int maxEvents,int maxTicks,long maxBytes) {
        this.metadata=metadata; this.initial=ReplayData.list(initial); this.maxEvents=maxEvents; this.maxTicks=maxTicks; this.maxBytes=maxBytes;
        for (ReplayEntitySnapshot snapshot : initial) bytes += ReplayRecording.estimate(snapshot);
        if (bytes > maxBytes) throw new IllegalArgumentException("Initial snapshot exceeds recording memory limit");
    }
    public boolean append(int tick,ReplayEventType type,int entity,Blob payload) {
        if(closed || truncated) return false;
        if(tick>maxTicks || events.size()>=maxEvents || bytes+payload.size()+128>maxBytes) { truncated=true; return false; }
        if(tick<lastTick) throw new IllegalArgumentException("Capture time moved backwards");
        if(tick!=lastTick) { lastTick=tick; sequence=0; }
        if(sequence>=8192) { truncated=true; return false; }
        events.add(new ReplayEvent(type,tick,sequence++,entity,payload)); bytes+=payload.size()+128; return true;
    }
    public void original(BlockState block) {
        if(!closed && !originals.containsKey(block.position)) {
            if(originals.size()>=8192 || bytes+64>maxBytes) { truncated=true; return; }
            originals.put(block.position,block); bytes+=64;
        }
    }
    public boolean isTruncated() { return truncated; }
    public void truncate() { truncated=true; }
    public int eventCount() { return events.size(); }
    public long estimatedBytes() { return bytes; }
    public ReplayRecording finish(int tick,int winner,String reason) {
        if(closed) throw new IllegalStateException("Recording already finished");
        closed=true; int duration=Math.max(0,Math.min(tick,maxTicks));
        return new ReplayRecording(metadata.finish(duration,winner,reason,truncated),initial,originals.values(),events,Collections.emptyList());
    }
}
