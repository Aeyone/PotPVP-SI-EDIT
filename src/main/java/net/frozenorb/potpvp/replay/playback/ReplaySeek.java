package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import net.frozenorb.potpvp.replay.model.*;

/** Restores the nearest complete checkpoint, then reduces outcomes without replaying transient effects. */
public final class ReplaySeek {
    private ReplaySeek() { }
    public static ReplayKeyframe stateAt(ReplayRecording recording, int tick) throws IOException {
        tick = Math.max(0, Math.min(tick, recording.metadata.durationTicks));
        ReplayKeyframe previous = new ReplayKeyframe(0, 0, recording.initialEntities, recording.initialBlocks);
        for (ReplayKeyframe frame : recording.keyframes) if (frame.tick <= tick && frame.tick >= previous.tick) previous = frame;
        ReplayStateReducer state = new ReplayStateReducer(recording, previous);
        int index = previous.eventIndex;
        while (index < recording.events.size() && recording.events.get(index).tick <= tick) state.apply(recording.events.get(index++));
        return state.snapshot(tick, index);
    }
}
