package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import java.util.List;
import net.frozenorb.potpvp.replay.event.ReplayEvent;

/** Deterministic server-tick event cursor, independent of Bukkit and wall-clock time. */
public final class ReplayTimeline {
    public interface Renderer { void render(ReplayEvent event) throws IOException; }
    private final List<ReplayEvent> events;
    private final int duration;
    private final ReplayClock clock;
    private int index;
    public ReplayTimeline(List<ReplayEvent> events, int duration, ReplayClock clock) {
        this.events = events; this.duration = duration; this.clock = clock;
    }
    public int eventIndex() { return index; }
    public void tick(Renderer renderer) throws IOException { clock.tick(); dispatch(renderer); }
    public void dispatch(Renderer renderer) throws IOException {
        if (clock.getState() == ReplayClock.State.STOPPED || clock.getState() == ReplayClock.State.FINISHED) return;
        while (index < events.size() && events.get(index).tick <= clock.getPlayhead()) {
            renderer.render(events.get(index)); index++;
        }
        if (clock.getPlayhead() >= duration && index == events.size()) clock.finish();
    }
    public void restart() { index = 0; clock.restart(); }
    public void restore(int nextEvent, double tick) {
        if (nextEvent < 0 || nextEvent > events.size() || tick < 0 || tick > duration) throw new IllegalArgumentException("Invalid replay cursor");
        index = nextEvent; clock.completeSeek(tick, false);
    }
}
