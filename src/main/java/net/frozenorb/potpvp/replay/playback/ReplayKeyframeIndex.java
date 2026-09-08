package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import java.util.*;
import net.frozenorb.potpvp.replay.event.ReplayPayloads;
import net.frozenorb.potpvp.replay.model.*;

/** Builds trusted seek checkpoints on the IO worker from immutable recorded outcomes. */
public final class ReplayKeyframeIndex {
    private ReplayKeyframeIndex() { }
    public static ReplayRecording build(ReplayRecording recording, int interval) throws IOException {
        if (interval <= 0) throw new IllegalArgumentException("Keyframe interval must be positive");
        ReplayStateReducer state = new ReplayStateReducer(recording);
        List<ReplayKeyframe> frames = new ArrayList<>();
        int index = 0;
        long bytes = 0;
        int step = Math.max(interval, (int) ((recording.metadata.durationTicks + 511L) / 512));
        for (long cursor = 0; cursor <= recording.metadata.durationTicks; cursor += step) {
            int tick = (int) cursor;
            while (index < recording.events.size() && recording.events.get(index).tick <= tick) state.apply(recording.events.get(index++));
            if (bytes < 8L * 1024 * 1024) {
                ReplayKeyframe frame = state.snapshot(tick, index);
                long size = frame.blocks.size() * 32L;
                for (ReplayEntitySnapshot entity : frame.entities) size += ReplayPayloads.entity(entity).size();
                if (bytes + size <= 8L * 1024 * 1024) { frames.add(frame); bytes += size; }
                else bytes = 8L * 1024 * 1024;
            }
        }
        while (index < recording.events.size()) state.apply(recording.events.get(index++));
        return new ReplayRecording(recording.metadata, recording.initialEntities, recording.initialBlocks, recording.events, frames);
    }
    public static void validate(ReplayRecording recording) throws IOException {
        ReplayStateReducer state = new ReplayStateReducer(recording);
        for (net.frozenorb.potpvp.replay.event.ReplayEvent event : recording.events) state.apply(event);
    }
}
