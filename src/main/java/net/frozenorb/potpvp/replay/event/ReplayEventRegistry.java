package net.frozenorb.potpvp.replay.event;

import java.io.IOException;
import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayEntitySnapshot;

public final class ReplayEventRegistry {
    private static final Map<Integer,ReplayEventType> TYPES=new HashMap<>();
    static { for(ReplayEventType t:ReplayEventType.values()) if(TYPES.put(t.id,t)!=null) throw new ExceptionInInitializerError("Duplicate replay event ID"); }
    private ReplayEventRegistry() {}
    public static ReplayEventType find(int id) { return TYPES.get(id); }
    public static void validate(ReplayEvent e) throws IOException {
        if (e.type == ReplayEventType.LIGHTNING && e.entityId <= 0) throw new IOException("Invalid lightning logical ID");
        switch(e.type.schema) {
            case NONE: if(e.payload.size()!=0) throw new IOException("Unexpected payload"); break;
            case ENTITY:
                ReplayEntitySnapshot snapshot=ReplayPayloads.entity(e.payload);
                if(snapshot.entityId!=e.entityId) throw new IOException("Spawn ID mismatch"); break;
            case POSITION: ReplayPayloads.position(e.payload); break;
            case NUMBER: ReplayPayloads.number(e.payload); break;
            case VELOCITY: ReplayPayloads.velocity(e.payload); break;
            case EQUIPMENT: ReplayPayloads.equipment(e.payload); break;
            case INVENTORY: ReplayPayloads.inventory(e.payload); break;
            case VITALS: ReplayPayloads.vitals(e.payload); break;
            case EFFECT: ReplayPayloads.effect(e.payload); break;
            case BLOB: break; // Versioned entity metadata; adapter validates before viewer admission.
            case BLOCK: ReplayPayloads.block(e.payload); break;
            case BREAK: ReplayPayloads.breakProgress(e.payload); break;
            case SOUND: ReplayPayloads.sound(e.payload); break;
            case WORLD_EFFECT: ReplayPayloads.worldEffect(e.payload); break;
            case PARTICLE: ReplayPayloads.particle(e.payload); break;
            default: throw new IOException("Unsupported event schema");
        }
    }
}
