package net.frozenorb.potpvp.replay.recording;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.logging.Level;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.match.*;
import net.frozenorb.potpvp.replay.ReplaySettings;
import net.frozenorb.potpvp.replay.model.ReplayRecording;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class ReplayRecordingManager {
    private final PotPvPSI plugin;
    private final ReplaySettings settings;
    private final ReplayProtocolAdapter protocol;
    private final Consumer<ReplayRecording> save;
    private final LongSupplier pendingBytes;
    private final Map<Match, MatchReplayRecorder> active = new LinkedHashMap<>();
    private int tick;

    public ReplayRecordingManager(PotPvPSI plugin, ReplaySettings settings, ReplayProtocolAdapter protocol, Consumer<ReplayRecording> save, LongSupplier pendingBytes) {
        this.plugin = plugin; this.settings = settings; this.protocol = protocol; this.save = save; this.pendingBytes = pendingBytes;
    }
    public void start(Match match) {
        if (active.containsKey(match) || (match.isRanked() ? !settings.ranked : !settings.unranked)) return;
        if (active.size() >= settings.maxRecordings || bytes() >= settings.totalBytes) {
            plugin.getLogger().warning("Replay recording capacity reached; match " + match.get_id() + " will not be recorded");
            return;
        }
        try { active.put(match, new MatchReplayRecorder(plugin, match, protocol, settings, tick)); }
        catch (RuntimeException ex) { plugin.getLogger().log(Level.SEVERE, "Cannot start replay for match " + match.get_id(), ex); }
    }
    public void tick() {
        tick++;
        for (MatchReplayRecorder recorder : new ArrayList<>(active.values())) {
            try {
                recorder.advance(tick);
                if (recorder.full() || recorder.tickOffset() >= settings.maxTicks || bytes() > settings.totalBytes) {
                    recorder.truncate();
                    finish(recorder.match(), "RECORDING_LIMIT");
                }
                else if (recorder.match().getState() == MatchState.TERMINATED) finish(recorder.match(), "TERMINATED");
            } catch (RuntimeException ex) { failed(recorder, ex); }
        }
    }
    private long bytes() { long bytes = pendingBytes.getAsLong(); for (MatchReplayRecorder r : active.values()) bytes += r.bytes(); return bytes; }
    public MatchReplayRecorder player(UUID player) {
        for (MatchReplayRecorder r : active.values()) if (r.owns(player)) return r;
        return null;
    }
    public MatchReplayRecorder at(Location location) {
        for (MatchReplayRecorder r : active.values()) if (r.contains(location)) return r;
        return null;
    }
    public Collection<MatchReplayRecorder> active() { return new ArrayList<>(active.values()); }
    public boolean hasRecording(String id) {
        for (Match match : active.keySet()) if (match.get_id().equals(id)) return true;
        return false;
    }
    public void observe(MatchReplayRecorder recorder, Consumer<MatchReplayRecorder> action) {
        if (recorder == null || active.get(recorder.match()) != recorder) return;
        try { action.accept(recorder); }
        catch (RuntimeException ex) { failed(recorder, ex); }
    }
    public void death(Match match, Player player) { observe(active.get(match), r -> r.death(player)); }
    public void message(Match match, String text) { observe(active.get(match), r -> r.message(text)); }
    public void lightning(Match match, Location location) { observe(active.get(match), r -> r.lightning(BukkitReplayState.position(location, false))); }
    public void result(Match match) { observe(active.get(match), MatchReplayRecorder::result); }
    public void finish(Match match, String reason) {
        MatchReplayRecorder recorder = active.remove(match); // remove before snapshot/IO, even if either fails
        if (recorder == null) return;
        try { save.accept(recorder.finish(reason)); }
        catch (RuntimeException ex) { plugin.getLogger().log(Level.SEVERE, "Cannot finish replay for match " + match.get_id(), ex); }
    }
    private void failed(MatchReplayRecorder recorder, RuntimeException ex) {
        active.remove(recorder.match());
        plugin.getLogger().log(Level.SEVERE, "Replay capture stopped for match " + recorder.match().get_id(), ex);
        // Never let an observer exception escape into damage, death, or match logic.
    }
    public void shutdown() { for (Match match : new ArrayList<>(active.keySet())) finish(match, "SERVER_SHUTDOWN"); }
}
