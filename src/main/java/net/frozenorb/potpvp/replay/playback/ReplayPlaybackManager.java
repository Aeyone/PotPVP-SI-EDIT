package net.frozenorb.potpvp.replay.playback;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.integration.ReplayArenaLease;
import net.frozenorb.potpvp.replay.model.ReplayRecording;
import net.frozenorb.potpvp.replay.model.ReplayData.BlockPosition;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

/** One shared main-thread scheduler drives every session; concurrent maps only expose immutable status to packet/UI threads. */
public final class ReplayPlaybackManager {
    private final PotPvPSI plugin;
    private final ReplayProtocolAdapter protocol;
    private final int limit;
    private final long memoryLimit;
    private final Set<UUID> busy = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<UUID, ReplaySession> sessions = new ConcurrentHashMap<>();
    private final Map<Integer, ReplaySession> viewerEntities = new ConcurrentHashMap<>();
    private final Map<UUID, List<String>> scores = new ConcurrentHashMap<>();
    private final Set<Player> changedChunks = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<UUID, Interaction> interactions = new ConcurrentHashMap<>();

    private static final class Interaction {
        final Player player;
        final ReplaySession session;
        final Set<BlockPosition> blocks = new LinkedHashSet<>();
        boolean control, inventory;
        Interaction(Player player, ReplaySession session) { this.player = player; this.session = session; }
    }

    public ReplayPlaybackManager(PotPvPSI plugin, ReplayProtocolAdapter protocol, int limit, long memoryLimit) {
        this.plugin = plugin; this.protocol = protocol; this.limit = limit; this.memoryLimit = memoryLimit;
    }
    public long retainedBytes() { long bytes = 0; for (ReplaySession session : sessions()) bytes += session.estimatedBytes(); return bytes; }
    public boolean busy(UUID uuid) { return busy.contains(uuid); }
    public boolean isolated(Player reference) { return session(reference) != null; }
    public ReplaySession session(Player player) { return session(player.getUniqueId()); }
    public ReplaySession session(UUID player) { return sessions.get(player); }
    public List<String> scores(UUID uuid) { return scores.getOrDefault(uuid, Collections.emptyList()); }
    public Collection<ReplaySession> sessions() { return new HashSet<>(sessions.values()); }
    public boolean sameSession(Player a, Player b) { ReplaySession session = session(a); return session != null && session == session(b); }
    public boolean peerEntity(Player viewer, int entityId) { return peerEntity(viewer.getUniqueId(), entityId); }
    public boolean peerEntity(UUID viewer, int entityId) { ReplaySession session = session(viewer); return session != null && session == viewerEntities.get(entityId); }
    public void reserve(Player player) {
        if (busy.size() >= limit) throw new IllegalStateException("Replay capacity is temporarily full.");
        if (!busy.add(player.getUniqueId())) throw new IllegalStateException("You are already watching or loading a replay.");
    }
    public void chunksChanged(Player reference) { changedChunks.add(reference); }
    public void queueInteraction(Player player, BlockPosition block, boolean control, boolean inventory) {
        ReplaySession session = session(player);
        if (session == null) return;
        interactions.compute(player.getUniqueId(), (id, pending) -> {
            if (pending == null || pending.session != session) pending = new Interaction(player, session);
            if (block != null && pending.blocks.size() < 32) pending.blocks.add(block);
            pending.control |= control; pending.inventory |= inventory;
            return pending;
        });
    }

    /** Drain network input on the main thread, once per viewer/tick. Never load chunks from packet coordinates. */
    public void handleInteractions(java.util.function.Consumer<Player> control) {
        for (UUID id : interactions.keySet()) {
            Interaction input = interactions.remove(id);
            if (input == null || session(id) != input.session || input.session.isClosed() || !input.player.isOnline()) continue;
            Player player = input.player;
            org.bukkit.Location at = player.getLocation();
            org.bukkit.World world = at.getWorld();
            for (BlockPosition p : input.blocks) {
                if (p.y < 0 || p.y >= 256 || Math.abs(p.x - at.getX()) > 8
                    || Math.abs(p.y - at.getY()) > 8 || Math.abs(p.z - at.getZ()) > 8
                    || !world.isChunkLoaded(p.x >> 4, p.z >> 4)) continue;
                input.session.correctBlocks(player, world.getBlockAt(p.x, p.y, p.z));
            }
            if (input.inventory) player.updateInventory();
            if (input.control) control.accept(player);
        }
    }
    public void start(Player player, ReplayRecording recording) {
        if (!busy(player.getUniqueId()) || session(player) != null) throw new IllegalStateException("Replay reservation expired");
        if (recording.metadata.protocolVersion != protocol.protocolVersion()) throw new IllegalArgumentException("This replay uses an incompatible server protocol.");
        if (recording.initialBlocks.size() > 8192) throw new IllegalArgumentException("This replay contains too many block changes to restore safely.");
        if (recording.estimatedBytes + retainedBytes() > memoryLimit) throw new IllegalStateException("Replay memory is busy. Please try again shortly.");
        ReplayArenaLease arena = new ReplayArenaLease(plugin.getArenaHandler(), recording.metadata);
        ReplaySession session;
        try { session = new ReplaySession(player.getUniqueId(), recording, protocol, arena); }
        catch (RuntimeException ex) { arena.close(); throw ex; }
        attach(player, session);
    }
    public void join(Player player, ReplaySession session) {
        if (session.isClosed() || !sessions.containsValue(session)) throw new IllegalStateException("This replay has ended.");
        reserve(player);
        attach(player, session);
    }
    private void attach(Player player, ReplaySession session) {
        sessions.put(player.getUniqueId(), session); viewerEntities.put(player.getEntityId(), session);
        try {
            session.addViewer(player);
            for (Player peer : session.viewers()) net.frozenorb.potpvp.util.VisibilityUtils.updateVisibility(peer);
        } catch (RuntimeException ex) { stop(player, null); session.closeEmpty(); throw ex; }
    }
    public void tick() {
        for (ReplaySession session : sessions()) {
            try {
                for (Player player : session.viewers()) if (!player.isOnline()) stop(player, null);
                if (session.isClosed()) continue;
                session.tick();
                ReplayClock.State state = session.clock().getState();
                if (state == ReplayClock.State.STOPPED) stopSession(session, "Replay stopped.");
                else for (Player player : session.viewers()) {
                    if (changedChunks.remove(player)) session.resyncBlocks(player);
                    scores.put(player.getUniqueId(), session.scores());
                }
            } catch (Exception ex) {
                plugin.getLogger().log(Level.SEVERE, "Replay playback failed: " + session.replayId(), ex);
                stopSession(session, "Replay playback failed. Your state has been restored. Please contact an administrator.");
            }
        }
    }
    public void stop(Player player, String message) {
        ReplaySession session = session(player);
        if (session != null && session.isOwner(player.getUniqueId())) {
            stopSession(session, message == null ? "Replay ended." : message);
            // Also release a reservation if the host failed before addViewer stored its transaction.
            stopViewer(player, null, false);
        } else {
            stopViewer(player, message, false);
        }
    }
    private void stopViewer(Player player, String message, boolean returnToLobby) {
        interactions.remove(player.getUniqueId());
        ReplaySession session = sessions.remove(player.getUniqueId());
        viewerEntities.remove(player.getEntityId());
        boolean reserved = busy.remove(player.getUniqueId()); scores.remove(player.getUniqueId()); changedChunks.remove(player);
        if (session != null) {
            try { session.removeViewer(player, this::busy); }
            catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Replay cleanup failed: " + session.replayId() + " viewer " + player.getUniqueId(), ex);
                if (player.isOnline()) player.kickPlayer("Replay restoration failed. Please reconnect and contact an administrator.");
            }
        } else if (reserved && player.isOnline()) {
            net.frozenorb.potpvp.util.VisibilityUtils.updateVisibility(player);
        }
        if (returnToLobby) {
            try {
                plugin.getFollowHandler().stopFollowing(player);
                if (player.isOnline()) plugin.getLobbyHandler().returnToLobby(player);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Cannot return replay viewer to the lobby: " + player.getUniqueId(), ex);
                if (player.isOnline()) player.kickPlayer("Unable to return to the lobby. Please reconnect.");
            }
        }
        if (message != null && player.isOnline()) player.sendMessage(ChatColor.YELLOW + message);
    }
    private void stopSession(ReplaySession session, String message) {
        if (!session.beginStop()) return;
        List<Runnable> cleanup = new ArrayList<>();
        for (Player player : session.viewers()) cleanup.add(() -> stopViewer(player, message, true));
        cleanup.add(session::closeEmpty);
        try { new ReplayCleanup().close(cleanup.toArray(new Runnable[0])); }
        catch (RuntimeException ex) { plugin.getLogger().log(Level.SEVERE, "Shared replay cleanup failed: " + session.replayId(), ex); }
    }
    public void shutdown() { for (ReplaySession session : sessions()) stopSession(session, null); busy.clear(); viewerEntities.clear(); changedChunks.clear(); scores.clear(); interactions.clear(); }
}
