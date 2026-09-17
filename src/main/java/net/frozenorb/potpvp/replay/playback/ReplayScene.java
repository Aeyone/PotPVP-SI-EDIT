package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.integration.ReplayArenaLease;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import org.bukkit.entity.Player;

/** Rendering only: no damage, physics, kit handlers, or server-world mutations. */
public final class ReplayScene {
    private final UUID sessionId;
    private final ReplayRecording recording;
    private final Player viewer;
    private final ReplayProtocolAdapter protocol;
    private final ReplayArenaLease arena;
    private final ReplayEntityRegistry entities;
    private final BlockReplayState blocks;
    private final Map<Integer, Position> positions = new HashMap<>();
    private final Map<Integer, Velocity> velocities = new HashMap<>();
    private final Map<Integer, UUID> profiles = new HashMap<>();
    private final Map<Integer, ReplayParticipant> participants = new HashMap<>();
    private final Map<Integer, Double> health = new HashMap<>();
    private final Map<Integer, BlockPosition> breaking = new HashMap<>();
    private boolean preparing;
    private double speed = 1;
    private Blob tab = Blob.EMPTY;
    private Blob result = Blob.EMPTY;
    private ReplayKeyframe restoring;

    public ReplayScene(UUID sessionId, ReplayRecording recording, Player viewer, ReplayProtocolAdapter protocol, ReplayArenaLease arena) {
        this.sessionId = sessionId; this.recording = recording; this.viewer = viewer; this.protocol = protocol; this.arena = arena;
        entities = new ReplayEntityRegistry(protocol::allocateEntityId);
        blocks = new BlockReplayState(arena, protocol, viewer);
        for (ReplayParticipant p : recording.metadata.participants) participants.put(p.entityId, p);
    }

    public boolean initial() {
        if (!preparing) {
            clearEntities(); blocks.reset(recording.initialBlocks); preparing = true;
        }
        if (!blocks.flushBatch()) return false;
        // Players must exist before objects whose spawn data refers to their owners.
        for (ReplayEntitySnapshot e : recording.initialEntities) if (e.kind == ReplayEntitySnapshot.Kind.PLAYER) spawn(e);
        for (ReplayEntitySnapshot e : recording.initialEntities) if (e.kind != ReplayEntitySnapshot.Kind.PLAYER) spawn(e);
        preparing = false;
        return true;
    }

    private void spawn(ReplayEntitySnapshot state) {
        if (entities.contains(state.entityId)) throw new IllegalArgumentException("Replay entity spawned twice");
        int fake = entities.spawn(state.entityId);
        Position at = arena.translate(state.position); positions.put(state.entityId, at);
        if (state.kind == ReplayEntitySnapshot.Kind.PLAYER) {
            ReplayParticipant participant = participants.get(state.entityId);
            if (participant == null || !participant.uuid.equals(state.uuid)) throw new IllegalArgumentException("Unknown replay player");
            UUID profile = UUID.nameUUIDFromBytes((sessionId + ":" + fake + ":" + participant.uuid).getBytes(StandardCharsets.UTF_8));
            profiles.put(state.entityId, profile);
            protocol.spawnPlayer(viewer, fake, profile, participant, state, at);
            protocol.nameTag(viewer, fake, participant);
            inventory(fake, state.inventory);
            protocol.head(viewer, fake, state.headYaw);
            protocol.health(viewer, fake, state.vitals);
            if (state.vitals.health <= 0) protocol.status(viewer, fake, 3);
            health.put(state.entityId, state.vitals.health);
            for (Effect effect : state.effects) protocol.effect(viewer, fake, effect);
        } else {
            int owner = state.ownerId == 0 || !entities.contains(state.ownerId) ? 0 : entities.require(state.ownerId);
            protocol.spawnObject(viewer, fake, owner, state, at);
        }
        velocities.put(state.entityId, state.velocity);
        protocol.velocity(viewer, fake, scaled(state.velocity));
    }

    private void inventory(int fake, Inventory inventory) {
        protocol.equipment(viewer, fake, 0, inventory.hand());
        for (int i = 0; i < inventory.armor.size(); i++) protocol.equipment(viewer, fake, i + 1, inventory.armor.get(i));
    }

    public void event(ReplayEvent event) throws IOException {
        int logical = event.entityId;
        switch (event.type) {
            case MATCH_CHAT: viewer.sendMessage(new String(event.payload.bytes(), StandardCharsets.UTF_8)); return;
            case MATCH_TAB: tab = event.payload; return;
            case MATCH_RESULT: result = event.payload; return;
            case LIGHTNING: {
                int fake = entities.spawn(logical);
                try { protocol.lightning(viewer, fake, arena.translate(ReplayPayloads.position(event.payload))); }
                finally { entities.remove(logical); } // Weather effects expire on the client; never reuse their allocated IDs.
                return;
            }
            case PLAYER_SPAWN: case ENTITY_SPAWN: case ITEM_SPAWN: case PROJECTILE_SPAWN:
                spawn(ReplayPayloads.entity(event.payload)); return;
            case PLAYER_DESPAWN: case ENTITY_DESTROY: case PROJECTILE_DESTROY:
                destroy(logical); return;
            case BLOCK_CHANGE: blocks.put(ReplayPayloads.block(event.payload)); return;
            case SOUND: {
                ReplayPayloads.Sound s = ReplayPayloads.sound(event.payload);
                protocol.sound(viewer, new ReplayPayloads.Sound(s.name, arena.translate(s.position), s.volume, s.pitch)); return;
            }
            case WORLD_EFFECT: {
                ReplayPayloads.WorldEffect e = ReplayPayloads.worldEffect(event.payload);
                protocol.worldEffect(viewer, new ReplayPayloads.WorldEffect(e.id, arena.translate(e.position), e.data, e.global)); return;
            }
            case PARTICLE: {
                ReplayPayloads.Particle p = ReplayPayloads.particle(event.payload);
                protocol.particle(viewer, new ReplayPayloads.Particle(p.name, arena.translate(p.position), p.dx, p.dy, p.dz, p.speed, p.count)); return;
            }
            default: break;
        }
        int fake = entities.require(logical);
        switch (event.type) {
            case PLAYER_MOVE: case PLAYER_TELEPORT: case PLAYER_LOOK: case ENTITY_MOVE: case ENTITY_TELEPORT: case PROJECTILE_MOVE: {
                Position next = arena.translate(ReplayPayloads.position(event.payload));
                protocol.move(viewer, fake, positions.get(logical), next,
                    event.type == ReplayEventType.PLAYER_TELEPORT || event.type == ReplayEventType.ENTITY_TELEPORT || event.type == ReplayEventType.PROJECTILE_MOVE);
                positions.put(logical, next); break;
            }
            case PLAYER_HEAD_ROTATION: protocol.head(viewer, fake, (float) ReplayPayloads.number(event.payload)); break;
            case PLAYER_ANIMATION: protocol.animation(viewer, fake, (int) ReplayPayloads.number(event.payload)); break;
            case PLAYER_VELOCITY: case ENTITY_VELOCITY: {
                Velocity velocity = ReplayPayloads.velocity(event.payload); velocities.put(logical, velocity);
                protocol.velocity(viewer, fake, scaled(velocity)); break;
            }
            case PLAYER_HURT: protocol.status(viewer, fake, 2); break;
            case PLAYER_DEATH: protocol.status(viewer, fake, 3); health.put(logical, 0.0); break;
            case PLAYER_EQUIPMENT: {
                ReplayPayloads.Equipment e = ReplayPayloads.equipment(event.payload); protocol.equipment(viewer, fake, e.slot, e.item); break;
            }
            case PLAYER_HELD_ITEM: case PLAYER_INVENTORY: inventory(fake, ReplayPayloads.inventory(event.payload)); break;
            case PLAYER_HEALTH: {
                Vitals v = ReplayPayloads.vitals(event.payload); protocol.health(viewer, fake, v); health.put(logical, v.health); break;
            }
            case PLAYER_POTION_ADD: protocol.effect(viewer, fake, ReplayPayloads.effect(event.payload)); break;
            case PLAYER_POTION_REMOVE: protocol.removeEffect(viewer, fake, (int) ReplayPayloads.number(event.payload)); break;
            case ENTITY_METADATA: protocol.metadata(viewer, fake, event.payload); break;
            case ITEM_PICKUP: protocol.collect(viewer, fake, entities.require((int) ReplayPayloads.number(event.payload))); break;
            case PROJECTILE_IMPACT: {
                Position next = arena.translate(ReplayPayloads.position(event.payload));
                protocol.move(viewer, fake, positions.get(logical), next, true); positions.put(logical, next); break;
            }
            case BLOCK_BREAK_PROGRESS: {
                ReplayPayloads.BreakProgress b = ReplayPayloads.breakProgress(event.payload);
                BlockPosition p = arena.translate(b.position);
                protocol.breakProgress(viewer, fake, p, b.stage);
                if (b.stage < 0 || b.stage > 9) breaking.remove(logical); else breaking.put(logical, p);
                break;
            }
            default: throw new IOException("No renderer for known replay event " + event.type);
        }
    }

    private void destroy(int logical) {
        int fake = entities.require(logical);
        protocol.destroy(viewer, fake);
        BlockPosition progress = breaking.remove(logical);
        if (progress != null) protocol.breakProgress(viewer, fake, progress, -1);
        UUID profile = profiles.remove(logical);
        if (profile != null) { protocol.removeNameTag(viewer, fake); protocol.removeProfile(viewer, profile, participants.get(logical)); }
        entities.remove(logical); positions.remove(logical); health.remove(logical); velocities.remove(logical);
    }
    public void clearEntities() {
        preparing = false;
        // Keep mappings until every removal was attempted; a failed send must not orphan later ghosts.
        RuntimeException failure = null;
        for (Integer id : new ArrayList<>(positions.keySet())) {
            try { destroy(id); }
            catch (RuntimeException ex) { if (failure == null) failure = ex; else failure.addSuppressed(ex); }
        }
        entities.clear(); positions.clear(); profiles.clear(); breaking.clear(); health.clear(); velocities.clear();
        if (failure != null) throw failure;
    }
    public void resendBlocks() { blocks.resend(); }
    public void correctBlock(org.bukkit.block.Block block) { blocks.correct(block); }
    public void hideWorldEntities() { protocol.hideWorldEntities(viewer); }
    public void refreshWorldEntities() { protocol.refreshWorldEntities(viewer); }
    public void flushBlocks() { blocks.flushBatch(); }
    private Velocity scaled(Velocity velocity) {
        return new Velocity(Math.max(-1024, Math.min(1024, velocity.x * speed)),
            Math.max(-1024, Math.min(1024, velocity.y * speed)), Math.max(-1024, Math.min(1024, velocity.z * speed)));
    }
    public void speed(double value, boolean paused) {
        speed = value;
        for (Map.Entry<Integer, Velocity> entry : velocities.entrySet())
            protocol.velocity(viewer, entities.require(entry.getKey()), paused ? Velocity.ZERO : scaled(entry.getValue()));
    }
    public void freeze() {
        // The 1.7 client predicts projectile motion itself. Correct it every paused server tick.
        for (Map.Entry<Integer, Position> entry : positions.entrySet()) {
            int fake = entities.require(entry.getKey());
            protocol.velocity(viewer, fake, Velocity.ZERO);
            protocol.move(viewer, fake, null, entry.getValue(), true);
        }
    }
    public double health(int logical) { return health.getOrDefault(logical, 0.0); }
    public Blob tab() { return tab; }
    public Blob result() { return result; }
    public boolean restore(ReplayKeyframe frame) {
        if (restoring != frame) { clearEntities(); blocks.reset(frame.blocks); restoring = frame; }
        if (!blocks.flushBatch()) return false;
        for (ReplayEntitySnapshot e : frame.entities) if (e.kind == ReplayEntitySnapshot.Kind.PLAYER) spawn(e);
        for (ReplayEntitySnapshot e : frame.entities) if (e.kind != ReplayEntitySnapshot.Kind.PLAYER) spawn(e);
        tab = Blob.EMPTY; result = Blob.EMPTY;
        for (ReplayEvent e : recording.events) {
            if (e.tick > frame.tick) break;
            if (e.type == ReplayEventType.MATCH_TAB) tab = e.payload;
            else if (e.type == ReplayEventType.MATCH_RESULT) result = e.payload;
        }
        restoring = null; return true;
    }
    public void close() {
        try { clearEntities(); } finally { blocks.restoreWorld(); }
    }
}
