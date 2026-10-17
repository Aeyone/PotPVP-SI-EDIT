package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.integration.ReplayArenaLease;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import net.frozenorb.potpvp.replay.viewer.ReplayViewerSession;
import org.bukkit.entity.Player;

import static net.frozenorb.potpvp.PotPvPLang.getAccuracyColor;

public final class ReplaySession {
    private final UUID sessionId = UUID.randomUUID();
    private final UUID owner;
    private final ReplayRecording recording;
    private final ReplayArenaLease arena;
    private final ReplayProtocolAdapter protocol;
    private final Map<Player, View> views = new LinkedHashMap<>();
    private ReplayStateReducer recordedState;
    private final ReplayClock clock = new ReplayClock();
    private final ReplayTimeline timeline;
    private int warmup = 5;
    private boolean started, closed, stopping, synchronizing = true;
    private volatile Map<Integer, String> tabLines = Collections.emptyMap();
    private final Set<String> ghostNames;
    private final String matchType;
    private int seekGeneration;
    private ReplayKeyframe pendingSeek;

    private static final class View {
        final ReplayViewerSession state;
        final ReplayScene scene;
        final ReplayCleanup cleanup = new ReplayCleanup();
        ReplayKeyframe joining;
        boolean ready, resultSent;
        View(ReplayViewerSession state, ReplayScene scene) { this.state = state; this.scene = scene; }
    }

    public ReplaySession(UUID owner, ReplayRecording recording, ReplayProtocolAdapter protocol, ReplayArenaLease arena) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.recording = recording; this.arena = arena; this.protocol = protocol;
        Set<String> names = new HashSet<>(); for (ReplayParticipant p : recording.metadata.participants) names.add(p.name);
        ghostNames = Collections.unmodifiableSet(names);
        Map<Integer, Integer> teamSizes = new TreeMap<>();
        for (ReplayParticipant p : recording.metadata.participants) teamSizes.merge(p.team, 1, Integer::sum);
        matchType = teamSizes.size() == 2
            ? teamSizes.values().stream().map(String::valueOf).collect(java.util.stream.Collectors.joining("v")) : "FFA";
        resetRecordedState(null);
        timeline = new ReplayTimeline(recording.events, recording.metadata.durationTicks, clock);
    }
    public String replayId() { return recording.metadata.replayId; }
    public UUID sessionId() { return sessionId; }
    public ReplayMetadata metadata() { return recording.metadata; }
    public UUID owner() { return owner; }
    public boolean isOwner(UUID player) { return owner.equals(player); }
    public void requireOpen() {
        if (isClosed()) throw new IllegalStateException("This replay has ended.");
    }
    public Set<String> ghostNames() { return ghostNames; }
    public long estimatedBytes() { return recording.estimatedBytes; }
    public Collection<Player> viewers() { return new ArrayList<>(views.keySet()); }
    public ReplayClock clock() { return clock; }
    public ReplayArenaLease arena() { return arena; }
    public ReplayViewerSession viewerState(Player player) { return views.get(player).state; }
    public boolean isClosed() { return closed || stopping; }
    public boolean beginStop() {
        if (isClosed()) return false;
        stopping = true;
        seekGeneration++;
        pendingSeek = null;
        clock.stop();
        return true;
    }
    public void addViewer(Player player) {
        if (isClosed() || views.containsKey(player)) throw new IllegalStateException("Replay viewer already joined or replay closed.");
        if (!arena.contains(arena.location(recording.metadata.camera))) throw new IllegalArgumentException("Replay camera is outside its arena");
        View view = new View(new ReplayViewerSession(player), new ReplayScene(sessionId, recording, player, protocol, arena));
        if (started) view.joining = recordedState.snapshot((int) Math.min(clock.getPlayhead(), recording.metadata.durationTicks), timeline.eventIndex());
        views.put(player, view); // Teleport guards must already know this viewer's own transaction.
        synchronizing = true;
        view.scene.hideWorldEntities();
        view.state.enter(arena.location(recording.metadata.camera));
        hotbars();
    }
    public void tick() throws IOException {
        if (isClosed()) return;
        if (views.isEmpty()) { clock.stop(); return; }
        for (View view : views.values()) view.scene.flushBlocks();
        if (clock.getState() == ReplayClock.State.SEEKING) {
            boolean ready = pendingSeek != null;
            for (View view : views.values()) {
                view.scene.freeze();
                if (pendingSeek != null && !view.ready) view.ready = view.scene.restore(pendingSeek);
                ready &= view.ready;
            }
            if (ready) {
                resetRecordedState(pendingSeek);
                timeline.restore(pendingSeek.eventIndex, pendingSeek.tick); pendingSeek = null;
                started = true; warmup = 0; synchronizing = false;
                for (View view : views.values()) { view.joining = null; view.resultSent = false; view.scene.speed(clock.getSpeed(), false); }
                updateTab(); hotbars();
            }
            return;
        }
        if (!started && warmup-- > 0) return;
        // Late joins restore the current state in bounded block batches. Hold the shared cursor,
        // without changing PAUSED/FINISHED/speed, until every viewer has the same baseline.
        boolean ready = true;
        for (View view : views.values()) {
            if (!view.ready) {
                view.ready = view.joining == null ? view.scene.initial() : view.scene.restore(view.joining);
                if (view.ready) view.scene.speed(clock.getSpeed(), clock.getState() != ReplayClock.State.PLAYING);
            }
            ready &= view.ready;
        }
        if (!ready) { for (View view : views.values()) view.scene.freeze(); return; }
        if (synchronizing) {
            for (View view : views.values()) view.scene.speed(clock.getSpeed(), clock.getState() != ReplayClock.State.PLAYING);
            synchronizing = false;
        }
        if (!started) { started = true; timeline.dispatch(this::render); }
        else { timeline.tick(this::render); }
        if (clock.getState() == ReplayClock.State.PAUSED || clock.getState() == ReplayClock.State.FINISHED)
            for (View view : views.values()) view.scene.freeze();
        updateTab();
        if (clock.getState() == ReplayClock.State.FINISHED) {
            hotbars();
        }
    }
    private void render(net.frozenorb.potpvp.replay.event.ReplayEvent event) throws IOException {
        recordedState.apply(event);

        for (View view : views.values()) {
            view.scene.event(event);
        }

        if (event.type == net.frozenorb.potpvp.replay.event.ReplayEventType.MATCH_RESULT) {
            for (Map.Entry<Player, View> entry : views.entrySet()) {
                View view = entry.getValue();

                if (!view.resultSent) {
                    view.resultSent = true;
                    showResult(entry.getKey(), view.scene);
                }
            }
        }
    }
    private ReplayScene scene() { return views.values().iterator().next().scene; }
    private void resetRecordedState(ReplayKeyframe frame) {
        try { recordedState = frame == null ? new ReplayStateReducer(recording) : new ReplayStateReducer(recording, frame); }
        catch (IOException ex) { throw new IllegalArgumentException("Invalid replay state", ex); }
    }
    public void hotbars() { for (Player player : viewers()) PotPvPSI.getInstance().getReplayService().menus().hotbar(player); }
    public void pause() { requireOpen(); clock.pause(); if (started) for (View view : views.values()) view.scene.freeze(); hotbars(); }
    public void resume() { requireOpen(); clock.resume(); for (View view : views.values()) view.scene.speed(clock.getSpeed(), false); hotbars(); }
    public void speed(double value) { requireOpen(); clock.setSpeed(value); for (View view : views.values()) view.scene.speed(value, clock.getState() != ReplayClock.State.PLAYING); hotbars(); }
    public void restart() {
        requireOpen();
        seekGeneration++; pendingSeek = null;
        for (View view : views.values()) { view.scene.clearEntities(); view.ready = false; view.resultSent = false; view.joining = null; }
        resetRecordedState(null); started = false; synchronizing = true; warmup = 2; timeline.restart(); hotbars();
    }
    public void resyncBlocks(Player player) { if (!closed && views.containsKey(player)) views.get(player).scene.resendBlocks(); }
    public void correctBlocks(Player player, org.bukkit.block.Block block) {
        View view = views.get(player);
        if (isClosed() || view == null || block == null || !player.getWorld().equals(block.getWorld())) return;
        view.scene.correctBlock(block);
        // Also undo predicted placement and the other half of doors/beds next to the clicked block.
        for (org.bukkit.block.BlockFace face : BLOCK_FACES) view.scene.correctBlock(block.getRelative(face));
    }

    private static final org.bukkit.block.BlockFace[] BLOCK_FACES = {
        org.bukkit.block.BlockFace.UP, org.bukkit.block.BlockFace.DOWN,
        org.bukkit.block.BlockFace.NORTH, org.bukkit.block.BlockFace.SOUTH,
        org.bukkit.block.BlockFace.EAST, org.bukkit.block.BlockFace.WEST
    };
    public boolean supportsSeek() { return true; }
    public void seek(double seconds) {
        requireOpen();
        if (!Double.isFinite(seconds)) throw new IllegalArgumentException("Invalid replay position.");
        int target = (int) Math.max(0, Math.min(recording.metadata.durationTicks, seconds * 20));
        clock.beginSeek(); pendingSeek = null; int generation = ++seekGeneration;
        for (View view : views.values()) view.ready = false;
        hotbars();
        net.frozenorb.potpvp.PotPvPSI.getInstance().getReplayService().prepareSeek(recording, target, (frame, error) -> {
            if (isClosed() || generation != seekGeneration) return;
            if (error != null) clock.stop();
            else pendingSeek = frame;
        });
    }
    public List<String> scores() {
        ReplayScene scene = scene();
        List<String> lines = new ArrayList<>();
        lines.add(PotPvPSI.getInstance().getDominantColor() + "&lWatching Replay");
        lines.add("&b" + matchType + " " + recording.metadata.kitName);
        lines.add(" ");
        if (Objects.equals(matchType, "1v1")) {
            for (ReplayParticipant p : recording.metadata.participants) {
                if (lines.size() >= 8) break;
                if (lines.size() > 3) lines.add("         &fVS");

                double hearts = Math.round(scene.health(p.entityId)) / 2D;
                String color = hearts > 8 ? "&a" : hearts > 6 ? "&e" : hearts > 4 ? "&6" : hearts > 1 ? "&c" : "&4";
                String text = color + String.format(Locale.ROOT, "%.1f", hearts) + " \u2764";
                lines.add("&e" + p.name + " " + text);
            }
            lines.add("  ");
        }
        lines.add(PotPvPSI.getInstance().getDominantColor() + "&lDuration: &f" + time(Math.min(clock.getPlayhead(), recording.metadata.durationTicks)) + "/" + time(recording.metadata.durationTicks));
        lines.add("&bSpeed: &f" + (clock.getSpeed() == 1 ? "1" : clock.getSpeed()) + "x");
        if (clock.getState() == ReplayClock.State.PAUSED) lines.add("&ePAUSED");
        if (clock.getState() == ReplayClock.State.FINISHED) lines.add("&eReplay finished");
        if (clock.getState() == ReplayClock.State.SEEKING) lines.add("&eSeeking...");
        return Collections.unmodifiableList(lines);
    }

    private static String time(double ticks) { int seconds = (int) ticks / 20; return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60); }
    public Map<Integer, String> tabLines() { return tabLines; }
    private void updateTab() {
        ReplayScene scene = scene();
        Map<String, String[]> stats = new HashMap<>();
        for (String line : new String(scene.tab().bytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
            String[] parts = line.split(","); if (parts.length == 3) stats.put(parts[0], parts);
        }

        Map<Integer, String> lines = new HashMap<>();
        int[] rows = {5, 5};
        if (Objects.equals(matchType, "1v1")) {
            lines.put(3, "&d&lPlayer One"); lines.put(43, "&b&lPlayer Two");
        } else {
            lines.put(3, "&d&lTeam One"); lines.put(43, "&b&lTeam Two");
        }
        for (ReplayParticipant p : recording.metadata.participants) {
            int team = p.team % 2, column = team * 40;
            String color = team == 0 ? "&d" : "&b";
            int row = rows[team]++;
            if (row >= 18) continue;
            String[] values = stats.get(p.uuid.toString());
            lines.put(column + row, color + p.name + (values == null ? "" : " &7(" + values[2] + "ms)"));
            if (Objects.equals(matchType, "1v1") && values != null && !values[1].equals("-1")) {
                lines.put(column + 7, "&fAccuracy: " + getAccuracyColor(Integer.parseInt(values[1])) + values[1] + "%");
            }
        }
        tabLines = Collections.unmodifiableMap(lines);
    }
    private void showResult(Player viewer, ReplayScene scene) {
        List<net.frozenorb.potpvp.postmatchinv.PostMatchPlayer> snapshots = new ArrayList<>();
        if (scene.result().size() > 0) {
            snapshots.addAll(Arrays.asList(net.frozenorb.potpvp.PotPvPSI.getGson().fromJson(
                new String(scene.result().bytes(), java.nio.charset.StandardCharsets.UTF_8), net.frozenorb.potpvp.postmatchinv.PostMatchPlayer[].class)));
        }
        net.frozenorb.potpvp.PotPvPSI.getInstance().getPostMatchInvHandler().messageReplay(viewer, recording.metadata, snapshots);
    }
    public void removeViewer(Player player, Predicate<UUID> stillWatching) {
        View view = views.remove(player);
        if (view == null) return;
        try { view.cleanup.close(view.scene::close, () -> view.state.restore(stillWatching), view.scene::refreshWorldEntities); }
        finally { if (views.isEmpty()) closeEmpty(); }
    }
    public void closeEmpty() {
        if (closed || !views.isEmpty()) return;
        closed = true; clock.stop(); arena.close();
    }
}
