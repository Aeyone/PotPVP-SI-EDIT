package net.frozenorb.potpvp.replay.playback;

import java.io.IOException;
import java.util.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

/** Pure recorded-state reduction for keyframes and semantic validation. Never simulates combat. */
public final class ReplayStateReducer {
    private final Map<Integer, State> entities = new LinkedHashMap<>();
    private final Map<BlockPosition, BlockState> blocks = new LinkedHashMap<>();
    private final Map<Integer, ReplayParticipant> participants = new HashMap<>();

    private static final class State {
        final ReplayEntitySnapshot base;
        Position position;
        Velocity velocity;
        float head;
        Vitals vitals;
        Inventory inventory;
        Blob metadata;
        final Map<Integer, Effect> effects = new HashMap<>();
        final Map<Integer, Integer> effectTicks = new HashMap<>();
        State(ReplayEntitySnapshot e, int tick) {
            base = e; position = e.position; velocity = e.velocity; head = e.headYaw; vitals = e.vitals;
            inventory = e.inventory; metadata = e.metadata;
            for (Effect effect : e.effects) { effects.put(effect.id, effect); effectTicks.put(effect.id, tick); }
        }
        ReplayEntitySnapshot snapshot(int tick) {
            List<Effect> active = new ArrayList<>();
            for (Effect e : effects.values()) {
                int remaining = Math.max(0, e.duration - (tick - effectTicks.get(e.id)));
                if (remaining > 0) active.add(new Effect(e.id, e.amplifier, remaining, e.ambient));
            }
            return new ReplayEntitySnapshot(base.entityId, base.uuid, base.kind, base.ownerId, base.objectData,
                position, velocity, head, vitals, inventory, active, metadata, base.item);
        }
    }

    public ReplayStateReducer(ReplayRecording recording) throws IOException {
        this(recording, new ReplayKeyframe(0, 0, recording.initialEntities, recording.initialBlocks));
    }
    public ReplayStateReducer(ReplayRecording recording, ReplayKeyframe frame) throws IOException {
        for (ReplayParticipant p : recording.metadata.participants) {
            if (participants.put(p.entityId, p) != null) throw new IOException("Duplicate participant ID");
        }
        for (ReplayEntitySnapshot e : frame.entities) if (e.kind == ReplayEntitySnapshot.Kind.PLAYER) spawn(e, frame.tick);
        for (ReplayEntitySnapshot e : frame.entities) if (e.kind != ReplayEntitySnapshot.Kind.PLAYER) {
            // An arrow can outlive its owner; restoration maps that case to an ownerless object.
            entities.put(e.entityId, new State(e, frame.tick));
        }
        for (BlockState b : frame.blocks) blocks.put(b.position, b);
    }
    private void spawn(ReplayEntitySnapshot e, int tick) throws IOException {
        if (entities.containsKey(e.entityId) || entities.size() >= 8192) throw new IOException("Duplicate/excessive entity spawn");
        if (e.kind == ReplayEntitySnapshot.Kind.PLAYER) {
            ReplayParticipant p = participants.get(e.entityId);
            if (p == null || !p.uuid.equals(e.uuid)) throw new IOException("Spawned player is not a replay participant");
        }
        if (e.ownerId != 0 && !entities.containsKey(e.ownerId)) throw new IOException("Projectile owner has not spawned");
        entities.put(e.entityId, new State(e, tick));
    }
    private State require(int id) throws IOException {
        State state = entities.get(id);
        if (state == null) throw new IOException("Replay refers to entity before spawn/after destroy: " + id);
        return state;
    }
    public void apply(ReplayEvent e) throws IOException {
        ReplayEventRegistry.validate(e);
        switch (e.type) {
            case PLAYER_SPAWN: case ENTITY_SPAWN: case ITEM_SPAWN: case PROJECTILE_SPAWN:
                spawn(ReplayPayloads.entity(e.payload), e.tick); return;
            case BLOCK_CHANGE: {
                BlockState b = ReplayPayloads.block(e.payload);
                if (!blocks.containsKey(b.position)) throw new IOException("Block change has no initial block snapshot");
                blocks.put(b.position, b); return;
            }
            case SOUND: case WORLD_EFFECT: case PARTICLE: case LIGHTNING: case MATCH_CHAT: case MATCH_TAB: case MATCH_RESULT: return;
            default: break;
        }
        State state = require(e.entityId);
        switch (e.type) {
            case PLAYER_DESPAWN: case ENTITY_DESTROY: case PROJECTILE_DESTROY: entities.remove(e.entityId); break;
            case PLAYER_MOVE: case PLAYER_TELEPORT: case PLAYER_LOOK: case ENTITY_MOVE: case ENTITY_TELEPORT: case PROJECTILE_MOVE: case PROJECTILE_IMPACT:
                state.position = ReplayPayloads.position(e.payload); break;
            case PLAYER_HEAD_ROTATION: state.head = (float) ReplayPayloads.number(e.payload); break;
            case PLAYER_VELOCITY: case ENTITY_VELOCITY: state.velocity = ReplayPayloads.velocity(e.payload); break;
            case PLAYER_EQUIPMENT: {
                ReplayPayloads.Equipment equipment = ReplayPayloads.equipment(e.payload);
                List<Blob> inventory = new ArrayList<>(state.inventory.contents), armor = new ArrayList<>(state.inventory.armor);
                if (equipment.slot == 0) { while (inventory.size() <= state.inventory.heldSlot) inventory.add(Blob.EMPTY); inventory.set(state.inventory.heldSlot, equipment.item); }
                else { while (armor.size() < equipment.slot) armor.add(Blob.EMPTY); armor.set(equipment.slot - 1, equipment.item); }
                state.inventory = new Inventory(state.inventory.heldSlot, inventory, armor); break;
            }
            case PLAYER_HELD_ITEM: case PLAYER_INVENTORY: state.inventory = ReplayPayloads.inventory(e.payload); break;
            case PLAYER_HEALTH: state.vitals = ReplayPayloads.vitals(e.payload); break;
            case PLAYER_DEATH: {
                Vitals v = state.vitals; state.vitals = new Vitals(0, v.maxHealth, v.food, v.saturation, v.fireTicks, v.flags); break;
            }
            case PLAYER_POTION_ADD: {
                Effect effect = ReplayPayloads.effect(e.payload); state.effects.put(effect.id, effect); state.effectTicks.put(effect.id, e.tick); break;
            }
            case PLAYER_POTION_REMOVE: {
                int id = integer(e, 1, 255); state.effects.remove(id); state.effectTicks.remove(id); break;
            }
            case ENTITY_METADATA: state.metadata = e.payload; break;
            case ITEM_PICKUP: require(integer(e, 1, Integer.MAX_VALUE)); break;
            case PLAYER_ANIMATION: integer(e, 0, 5); break;
            case PLAYER_HURT: case BLOCK_BREAK_PROGRESS: break;
            default: throw new IOException("Missing state reducer for " + e.type);
        }
    }
    private int integer(ReplayEvent event, int min, int max) throws IOException {
        double n = ReplayPayloads.number(event.payload);
        if (n < min || n > max || n != Math.floor(n)) throw new IOException("Invalid integer replay event value");
        return (int) n;
    }
    public ReplayKeyframe snapshot(int tick, int eventIndex) {
        List<ReplayEntitySnapshot> snapshots = new ArrayList<>();
        for (State state : entities.values()) snapshots.add(state.snapshot(tick));
        return new ReplayKeyframe(tick, eventIndex, snapshots, blocks.values());
    }
}
