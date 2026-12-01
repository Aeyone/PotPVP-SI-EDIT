package net.frozenorb.potpvp.replay;

import com.qrakn.morpheus.game.GameQueue;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.follow.FollowHandler;
import net.frozenorb.potpvp.replay.codec.ReplayBinaryCodec;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.playback.*;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.*;
import net.frozenorb.potpvp.replay.recording.*;
import net.frozenorb.potpvp.replay.storage.FileReplayRepository;
import net.frozenorb.potpvp.replay.viewer.ReplayViewerListener;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.scheduler.BukkitTask;

/** Wiring, bounded IO, permissions, and lifecycle; capture and rendering have separate owners. */
public final class ReplayService implements AutoCloseable {
    private static final int SEEK_KEYFRAME_INTERVAL = 40;
    private final PotPvPSI plugin;
    private final ReplaySettings settings;
    private final FileReplayRepository repository;
    private final ReplayRecordingManager recordings;
    private final ReplayPlaybackManager playback;
    private final ReplayInviteHandler invites;
    private final ReplayBlockCaptureListener blockListener;
    private final ReplayCaptureListener captureListener;
    private final ReplayViewerListener viewerListener;
    private final ReplayPacketBridge packets;
    private final ReplayConsumptionSounds consumptionSounds;
    private final ThreadPoolExecutor io;
    private final Queue<Runnable> completions = new ConcurrentLinkedQueue<>();
    private final Map<UUID, UUID> loading = new HashMap<>();
    private final AtomicLong pendingBytes = new AtomicLong();
    private final BukkitTask task;
    private volatile boolean closed;
    private boolean ready;
    private volatile net.frozenorb.potpvp.replay.storage.ReplayLibrary library;
    private final Set<String> writing = ConcurrentHashMap.newKeySet();
    private final net.frozenorb.potpvp.replay.integration.ReplayMenus menus;
    private int ticks;

    public ReplayService(PotPvPSI plugin) throws IOException {
        this.plugin = plugin; settings = new ReplaySettings(plugin);
        if (!Bukkit.getServer().getClass().getPackage().getName().endsWith(".v1_7_R4"))
            throw new IllegalStateException("Replay requires the verified Hylist v1_7_R4 adapter");
        ReplayProtocolAdapter protocol = new ReplayProtocolV1_7_R4();
        repository = new FileReplayRepository(settings.storage, new ReplayBinaryCodec(settings.compressionLevel), plugin.getLogger());
        io = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(settings.pendingWrites), runnable -> {
                Thread thread = new Thread(runnable, "Practice-Replay-IO");
                thread.setDaemon(false); // allow accepted fsync/rename jobs to finish on graceful shutdown
                return thread;
            }, new ThreadPoolExecutor.AbortPolicy());
        recordings = new ReplayRecordingManager(plugin, settings, protocol, this::save, pendingBytes::get);
        playback = new ReplayPlaybackManager(plugin, protocol, settings.maxSessions, settings.totalBytes);
        invites = new ReplayInviteHandler(playback);
        blockListener = new ReplayBlockCaptureListener(recordings);
        captureListener = new ReplayCaptureListener(recordings, blockListener::flush);
        viewerListener = new ReplayViewerListener(this);
        menus = new net.frozenorb.potpvp.replay.integration.ReplayMenus(this);
        packets = new ReplayPacketBridge(plugin, recordings, playback::isolated, playback::chunksChanged, player -> {
            ReplaySession session = playback.session(player);
            return session == null ? Collections.emptySet() : session.ghostNames();
        }, playback::peerEntity, playback);
        consumptionSounds = new ReplayConsumptionSounds(plugin, recordings);
        Bukkit.getPluginManager().registerEvents(captureListener, plugin);
        Bukkit.getPluginManager().registerEvents(blockListener, plugin);
        Bukkit.getPluginManager().registerEvents(viewerListener, plugin);
        Bukkit.getPluginManager().registerEvents(menus, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        io.execute(() -> {
            try { repository.rebuildIndex(0); library = new net.frozenorb.potpvp.replay.storage.ReplayLibrary(settings.storage); library.prune(repository); complete(() -> ready = true); }
            catch (IOException ex) { plugin.getLogger().log(Level.SEVERE, "Cannot index replay storage", ex); }
        });
    }

    public static boolean isBusy(UUID uuid) {
        PotPvPSI plugin = PotPvPSI.getInstance();
        return plugin != null && plugin.getReplayService() != null && plugin.getReplayService().busy(uuid);
    }
    public boolean busy(UUID uuid) { return playback.busy(uuid); }
    public ReplayPlaybackManager playback() { return playback; }
    public ReplayRecordingManager recordings() { return recordings; }
    public net.frozenorb.potpvp.replay.integration.ReplayMenus menus() { return menus; }
    public net.frozenorb.potpvp.replay.storage.ReplayLibrary library() {
        if (!ready) throw new IllegalStateException("Replay storage is still loading. Please try again shortly.");
        return library;
    }
    public ReplayMetadata metadata(String id) { return repository.metadata(id); }
    /** Main-thread UI query: post-match chat precedes the final lobby teleport and file save. */
    public boolean hasReplay(String id) {
        return !closed && ready && (recordings.hasRecording(id) || writing.contains(id) || repository.exists(id));
    }
    public void prepareSeek(ReplayRecording recording, int tick, java.util.function.BiConsumer<ReplayKeyframe, Exception> result) {
        try { io.execute(() -> {
            try {
                ReplayKeyframe frame = ReplaySeek.stateAt(recording, tick);
                complete(() -> result.accept(frame, null));
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Cannot seek replay " + recording.metadata.replayId, ex);
                complete(() -> result.accept(null, ex));
            }
        }); } catch (RejectedExecutionException ex) { result.accept(null, ex); }
    }
    public void finishRecording(net.frozenorb.potpvp.match.Match match) {
        blockListener.flush(); recordings.finish(match, String.valueOf(match.getEndReason()));
    }
    public void bookmark(Player player, net.frozenorb.potpvp.replay.storage.ReplayLibrary.Saved entry, boolean delete, Runnable done) {
        library();
        if (!delete && !hasReplay(entry.replayId))
            throw new IllegalStateException("This replay is no longer available.");
        if (!delete && !repository.exists(entry.replayId)) {
            player.sendMessage(ChatColor.YELLOW + "This replay is being finalized. Your save will complete when it is ready.");
            waitForSave(player, entry, done); return;
        }
        UUID owner = player.getUniqueId(); boolean unlimited = player.isOp();
        try { io.execute(() -> {
            try {
                if (!delete && !repository.exists(entry.replayId)) throw new IllegalStateException("This replay is no longer available.");
                if (delete) library.delete(owner, entry.replayId); else library.save(owner, entry, unlimited);
                library.prune(repository);
                complete(() -> { if (player.isOnline()) { player.sendMessage(ChatColor.GREEN + (delete ? "Saved replay deleted." : "Replay saved.")); done.run(); } });
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING, "Cannot update replay library for " + owner, ex);
                complete(() -> { if (player.isOnline()) player.sendMessage(ChatColor.RED + "Could not update saved replays: " + ex.getMessage()); });
            }
        }); } catch (RejectedExecutionException ex) { throw new IllegalStateException("Replay storage is busy. Please try again."); }
    }
    private void waitForSave(Player player, net.frozenorb.potpvp.replay.storage.ReplayLibrary.Saved entry, Runnable done) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (closed || !player.isOnline()) return;
            if (!repository.exists(entry.replayId) && hasReplay(entry.replayId)) waitForSave(player, entry, done);
            else net.frozenorb.potpvp.replay.integration.ReplayMenus.safe(player, () -> bookmark(player, entry, false, done));
        }, 10);
    }
    private void complete(Runnable callback) { if (!closed) completions.add(callback); }
    private void tick() {
        if (closed) return;
        Runnable completion;
        while ((completion = completions.poll()) != null) {
            try { completion.run(); } catch (RuntimeException ex) { plugin.getLogger().log(Level.SEVERE, "Replay completion failed", ex); }
        }
        blockListener.flush(); recordings.tick(); playback.handleInteractions(menus::control); playback.tick();
        if (ticks % 20 == 0) invites.prune();
        if (++ticks % (20 * 60 * 60 * 24) == 0) {
            try { io.execute(() -> {
                try { library.prune(repository); }
                catch (IOException ex) { plugin.getLogger().log(Level.WARNING, "Replay retention cleanup failed", ex); }
            }); } catch (RejectedExecutionException ex) { plugin.getLogger().warning("Replay retention postponed: IO queue is full"); }
        }
    }

    private void save(ReplayRecording recording) {
        writing.add(recording.metadata.replayId);
        pendingBytes.addAndGet(recording.estimatedBytes);
        try {
            io.execute(() -> {
                try {
                    ReplayKeyframeIndex.validate(recording);
                    repository.save(new ReplayStorageOptimizer(settings.compactPositions, settings.compactVelocities).optimize(recording));
                    library.prune(repository);
                } catch (Exception ex) { plugin.getLogger().log(Level.SEVERE, "Cannot save replay " + recording.metadata.replayId, ex); }
                finally { pendingBytes.addAndGet(-recording.estimatedBytes); writing.remove(recording.metadata.replayId); }
            });
        } catch (RejectedExecutionException ex) {
            pendingBytes.addAndGet(-recording.estimatedBytes);
            writing.remove(recording.metadata.replayId);
            plugin.getLogger().log(Level.SEVERE, "Replay IO capacity exhausted; not saved: " + recording.metadata.replayId, ex);
        }
    }

    private void admission(Player player, boolean reserved) {
        if (!player.isOnline() || player.isDead() || player.getHealth() <= 0) throw new IllegalStateException("You cannot enter a replay in your current state.");
        if ((!reserved && busy(player.getUniqueId())) || plugin.getMatchHandler().isPlayingOrSpectatingMatch(player)
            || GameQueue.INSTANCE.getCurrentGame(player) != null || plugin.getQueueHandler().isQueued(player.getUniqueId()))
            throw new IllegalStateException("Return to the lobby and leave your queue before watching.");
        net.frozenorb.potpvp.party.Party party = plugin.getPartyHandler().getParty(player);
        if (party != null && plugin.getQueueHandler().isQueued(party))
            throw new IllegalStateException("Leave the party queue before watching.");
        if (player.hasMetadata("Build") || player.hasMetadata("ModMode") || player.getGameMode() == GameMode.CREATIVE
            || player.isInsideVehicle() || player.getPassenger() != null || player.isSleeping()
            || player.getOpenInventory().getType() != InventoryType.CRAFTING
            || player.getItemOnCursor() != null && player.getItemOnCursor().getType() != Material.AIR)
            throw new IllegalStateException("Close your menu and leave edit or staff mode before watching.");
        if (System.currentTimeMillis() - plugin.getLobbyHandler().getLastLobbyTime(player) < 1000)
            throw new IllegalStateException("Your lobby state is being restored. Please try again in one second.");
    }

    public void watch(Player player, String text) {
        if (closed || !ready) throw new IllegalStateException("Replay storage is loading. Please try again shortly.");
        String id = FileReplayRepository.parseId(text);
        net.frozenorb.potpvp.party.Party party = plugin.getPartyHandler().getParty(player);
        if (party != null && !party.isLeader(player.getUniqueId())) {
            Player leader = Bukkit.getPlayer(party.getLeader());
            ReplaySession shared = leader == null ? null : playback.session(leader);
            if (shared != null && shared.replayId().equals(id)) { join(player, shared); return; }
            throw new IllegalStateException("Your party leader must open the replay first.");
        }
        if (!repository.exists(id) && hasReplay(id)) {
            player.sendMessage(ChatColor.YELLOW + "This replay is being finalized. Please try again shortly.");
            return;
        }
        admission(player, false); playback.reserve(player);
        UUID request = UUID.randomUUID(), playerId = player.getUniqueId();
        loading.put(playerId, request);
        player.sendMessage(ChatColor.YELLOW + "Loading replay...");
        try {
            io.execute(() -> {
                try {
                    ReplayRecording recording = ReplayKeyframeIndex.build(repository.load(id), SEEK_KEYFRAME_INTERVAL);

                    complete(() -> {
                        if (!request.equals(loading.get(playerId))) return;
                        loading.remove(playerId);
                        try {
                            admission(player, true);

                            playback.start(player, recording);
                            joinGroup(player);
                        } catch (RuntimeException ex) {
                            plugin.getLogger().log(Level.WARNING, "Cannot start replay " + id + " for " + playerId, ex);
                            playback.stop(player, "Unable to start replay: " + ex.getMessage());
                        }
                    });
                } catch (Exception ex) {
                    plugin.getLogger().log(Level.WARNING, "Cannot load/access replay " + id + " for " + playerId, ex);
                    complete(() -> { if (request.equals(loading.get(playerId))) leave(player, "This replay is unavailable or damaged."); });
                }
            });
        } catch (RejectedExecutionException ex) { leave(player, "Replay storage is busy. Please try again."); }
    }

    public void leave(Player player, String message) {
        invites.remove(player.getUniqueId());
        loading.remove(player.getUniqueId());
        playback.stop(player, message);

        FollowHandler followHandler = plugin.getFollowHandler();

        if (followHandler.getFollowing(player).isPresent()) {
            followHandler.stopFollowing(player);
        }
    }

    public void join(Player player, ReplaySession session) {
        if (closed || !ready) throw new IllegalStateException("Replay storage is loading. Please try again shortly.");
        if (playback.session(player) == session) return;
        admission(player, false);
        playback.join(player, session);
    }

    public void invite(Player sender, Player target) {
        if (closed || !ready) throw new IllegalStateException("Replays are currently unavailable.");
        if (!target.isOnline()) throw new IllegalStateException("That player is offline.");
        invites.invite(sender.getUniqueId(), target.getUniqueId());
        ReplaySession session = playback.session(sender);
        ReplayMetadata metadata = session.metadata();
        try {
            io.execute(() -> {
                org.bson.Document history = null;
                try {
                    history = net.frozenorb.potpvp.util.MongoUtils.getCollection(net.frozenorb.potpvp.match.MatchHandler.MONGO_COLLECTION_NAME)
                        .find(com.mongodb.client.model.Filters.eq("_id", metadata.matchId))
                        .projection(new org.bson.Document("_id", 1).append("kitType", 1).append("ranked", 1)
                            .append("arena", 1).append("startedAt", 1).append("endedAt", 1)
                            .append("winningPlayers", 1).append("losingPlayers", 1)).first();
                } catch (RuntimeException ex) {
                    plugin.getLogger().log(Level.WARNING, "Cannot load replay invite details for " + metadata.matchId, ex);
                }
                org.bson.Document details = history;
                complete(() -> {
                    if (!sender.isOnline() || !target.isOnline()) return;
                    try {
                        if (invites.invitedSession(target.getUniqueId(), sender.getUniqueId()) != session) return;
                    } catch (IllegalStateException expired) { return; }
                    net.frozenorb.potpvp.replay.integration.ReplayInviteMessage.send(sender, target, metadata, details);
                });
            });
        } catch (RejectedExecutionException ex) {
            invites.remove(target.getUniqueId());
            throw new IllegalStateException("Replay storage is busy. Please try again.");
        }
        sender.sendMessage(
                ChatColor.AQUA  +ChatColor.BOLD.toString() + "Replay > " +
                ChatColor.YELLOW + "Invited " +
                ChatColor.DARK_AQUA + target.getName() +
                ChatColor.YELLOW + " to watch this replay."
        );
    }

    public void acceptInvite(Player player, Player sender) {
        ReplaySession session = invites.invitedSession(player.getUniqueId(), sender.getUniqueId());
        join(player, session);
        invites.remove(player.getUniqueId());
    }

    /** Snapshot membership after the leader's async load, so players who left the party are not moved. */
    private void joinGroup(Player leader) {
        ReplaySession session = playback.session(leader);
        Queue<Player> targets = new ArrayDeque<>(); Set<UUID> visited = new HashSet<>();
        targets.add(leader);
        net.frozenorb.potpvp.party.Party party = plugin.getPartyHandler().getParty(leader);
        if (party != null && party.isLeader(leader.getUniqueId())) for (UUID id : party.getMembers()) {
            Player member = Bukkit.getPlayer(id); if (member != null) targets.add(member);
        }
        while (!targets.isEmpty()) {
            Player target = targets.remove();
            if (!visited.add(target.getUniqueId())) continue;
            if (playback.session(target) != session) {
                try {
                    target.closeInventory();
                    join(target, session);
                } catch (RuntimeException ex) {
                    continue;
                }
            }
            for (UUID id : plugin.getFollowHandler().getFollowers(target)) {
                Player follower = Bukkit.getPlayer(id); if (follower != null) targets.add(follower);
            }
        }
    }

    @Override public void close() {
        if (closed) return;
        // Freeze live state before Practice restores arenas or removes match players.
        blockListener.flush(); recordings.shutdown();
        closed = true; task.cancel(); packets.close(); consumptionSounds.close(); playback.shutdown(); invites.clear(); loading.clear(); completions.clear();
        HandlerList.unregisterAll(captureListener); HandlerList.unregisterAll(blockListener); HandlerList.unregisterAll(viewerListener);
        HandlerList.unregisterAll(menus);
        io.shutdown(); // accepted jobs contain immutable data only, never Bukkit callbacks on this worker
    }
}
