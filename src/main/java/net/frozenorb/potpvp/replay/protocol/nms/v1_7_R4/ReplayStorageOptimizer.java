package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.replay.event.ReplayEvent;
import net.frozenorb.potpvp.replay.event.ReplayEventType;
import net.frozenorb.potpvp.replay.event.ReplayPayloads;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.model.ReplayEntitySnapshot;
import net.frozenorb.potpvp.replay.model.ReplayRecording;

/** IO-worker storage normalization for the verified 1.7 adapter, not a capture sampling filter. */
public final class ReplayStorageOptimizer {
    private static final double[] SPEEDS = {0.25, 0.5, 1, 2, 4};
    private final boolean positions, velocities;

    public ReplayStorageOptimizer(boolean positions, boolean velocities) {
        this.positions = positions;
        this.velocities = velocities;
    }

    public ReplayRecording optimize(ReplayRecording recording) throws IOException {
        List<ReplayEntitySnapshot> initial = new ArrayList<>();
        for (ReplayEntitySnapshot entity : recording.initialEntities) initial.add(entity(entity));
        List<ReplayEvent> events = new ArrayList<>(recording.events.size());
        for (ReplayEvent event : recording.events) {
            Blob payload = event.payload;
            switch (event.type.schema) {
                case ENTITY:
                    if (positions || velocities) payload = ReplayPayloads.entity(entity(ReplayPayloads.entity(payload)));
                    break;
                case POSITION:
                    if (positions) payload = ReplayPayloads.position(position(ReplayPayloads.position(payload)));
                    break;
                case VELOCITY:
                    if (velocities) payload = ReplayPayloads.velocity(velocity(ReplayPayloads.velocity(payload)));
                    break;
                default:
                    if (positions && event.type == ReplayEventType.PLAYER_HEAD_ROTATION)
                        payload = ReplayPayloads.number(angle((float) ReplayPayloads.number(payload)));
                    break;
            }
            events.add(payload.equals(event.payload) ? event
                : new ReplayEvent(event.type, event.tick, event.sequence, event.entityId, payload));
        }
        // Playback already reconstructs trusted keyframes; persisting them duplicates inventories and entity state.
        return new ReplayRecording(recording.metadata, initial, recording.initialBlocks, events, Collections.emptyList());
    }

    private ReplayEntitySnapshot entity(ReplayEntitySnapshot e) {
        if (!positions && !velocities) return e;
        return new ReplayEntitySnapshot(e.entityId, e.uuid, e.kind, e.ownerId, e.objectData,
            positions ? position(e.position) : e.position, velocities ? velocity(e.velocity) : e.velocity,
            positions ? angle(e.headYaw) : e.headYaw, e.vitals, e.inventory, e.effects, e.metadata, e.item);
    }

    public static Position position(Position p) {
        return new Position(coordinate(p.x), coordinate(p.y), coordinate(p.z), angle(p.yaw), angle(p.pitch), p.onGround);
    }

    private static double coordinate(double value) {
        double scaled = value * 32, floor = Math.floor(scaled), fraction = scaled - floor;
        // Preserve boundary-adjacent doubles: adding a large arena translation can round across that boundary.
        if (fraction != 0 && (fraction < 0.000001 || fraction > 0.999999)) return value;
        return floor / 32;
    }

    private static float angle(float value) {
        return (byte) Math.floor(value * 256.0F / 360.0F) * (360.0F / 256.0F);
    }

    public static Velocity velocity(Velocity value) {
        return new Velocity(component(value.x), component(value.y), component(value.z));
    }

    private static double component(double value) {
        // Dyadic numbers compress well. Accept only candidates producing identical native packet integers
        // at every supported playback speed (also covers unscaled projectile spawn velocity).
        for (int bits = 16; bits <= 24; bits += 2) {
            double scale = 1 << bits, candidate = Math.rint(value * scale) / scale;
            boolean same = true;
            for (double speed : SPEEDS) {
                if (motion(value * speed) != motion(candidate * speed)) { same = false; break; }
            }
            if (same) return candidate;
        }
        return value;
    }

    private static int motion(double value) {
        return (int) (Math.max(-3.9, Math.min(3.9, value)) * 8000);
    }
}
