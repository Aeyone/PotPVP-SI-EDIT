package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayEntitySnapshot;
import net.frozenorb.potpvp.replay.model.ReplayEntitySnapshot.Kind;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

/** Lossless disk representation; the entity and event domain schemas remain unchanged. */
public final class ReplayCompactEntityIO {
    // Explicit wire order, independent of future Kind enum reordering.
    private static final Kind[] KINDS = {Kind.PLAYER, Kind.ITEM, Kind.ARROW, Kind.FISHING_HOOK,
        Kind.SNOWBALL, Kind.EGG, Kind.ENDER_PEARL, Kind.SPLASH_POTION, Kind.EXPERIENCE_BOTTLE,
        Kind.FIREBALL, Kind.SMALL_FIREBALL};

    private ReplayCompactEntityIO() { }

    public static void write(DataOutput out, ReplayEntitySnapshot e) throws IOException {
        ReplayDataIO.varInt(out, e.entityId);
        ReplayDataIO.uuid(out, e.uuid);
        int kind = Arrays.asList(KINDS).indexOf(e.kind);
        if (kind < 0) throw new IOException("Unsupported entity kind: " + e.kind);
        out.writeByte(kind);
        ReplayDataIO.varInt(out, e.ownerId);
        ReplayDataIO.signedVarInt(out, e.objectData);
        ReplayCompactPayloads.writePosition(out, e.position);

        Velocity v = e.velocity;
        boolean compact = ReplayCompactPayloads.floatExact(v.x) && ReplayCompactPayloads.floatExact(v.y)
            && ReplayCompactPayloads.floatExact(v.z);
        out.writeByte(compact ? 1 : 0);
        if (compact) { out.writeFloat((float) v.x); out.writeFloat((float) v.y); out.writeFloat((float) v.z); }
        else ReplayDataIO.velocity(out, v);

        Byte head = ReplayCompactPayloads.angleByte(e.headYaw);
        out.writeByte(head == null ? 0 : 1);
        if (head == null) out.writeFloat(e.headYaw); else out.writeByte(head);

        Vitals vitals = e.vitals;
        compact = ReplayCompactPayloads.floatExact(vitals.health) && ReplayCompactPayloads.floatExact(vitals.maxHealth);
        out.writeByte(compact ? 1 : 0);
        if (compact) {
            out.writeFloat((float) vitals.health); out.writeFloat((float) vitals.maxHealth);
            ReplayDataIO.signedVarInt(out, vitals.food); out.writeFloat(vitals.saturation);
            ReplayDataIO.signedVarInt(out, vitals.fireTicks); ReplayDataIO.signedVarInt(out, vitals.flags);
        } else ReplayDataIO.vitals(out, vitals);

        ReplayDataIO.signedVarInt(out, e.inventory.heldSlot);
        items(out, e.inventory.contents, 54); items(out, e.inventory.armor, 4);
        if (e.effects.size() > 256) throw new IOException("Too many entity effects");
        ReplayDataIO.varInt(out, e.effects.size());
        for (Effect effect : e.effects) {
            ReplayDataIO.signedVarInt(out, effect.id); ReplayDataIO.signedVarInt(out, effect.amplifier);
            ReplayDataIO.signedVarInt(out, effect.duration); out.writeBoolean(effect.ambient);
        }
        ReplayDataIO.compactBlob(out, e.metadata); ReplayDataIO.compactBlob(out, e.item);
    }

    public static ReplayEntitySnapshot read(DataInputStream in) throws IOException {
        try {
            int id = ReplayDataIO.varInt(in, Integer.MAX_VALUE);
            UUID uuid = ReplayDataIO.uuid(in);
            int kind = in.readUnsignedByte();
            if (kind >= KINDS.length) throw new IOException("Invalid entity kind: " + kind);
            int owner = ReplayDataIO.varInt(in, Integer.MAX_VALUE), data = ReplayDataIO.signedVarInt(in);
            Position position = ReplayCompactPayloads.readPosition(in);
            Velocity velocity = compact(in) ? new Velocity(in.readFloat(), in.readFloat(), in.readFloat()) : ReplayDataIO.velocity(in);
            float head = compact(in) ? ReplayCompactPayloads.angle(in.readByte()) : in.readFloat();
            Vitals vitals = compact(in) ? new Vitals(in.readFloat(), in.readFloat(), ReplayDataIO.signedVarInt(in),
                in.readFloat(), ReplayDataIO.signedVarInt(in), ReplayDataIO.signedVarInt(in)) : ReplayDataIO.vitals(in);
            Inventory inventory = new Inventory(ReplayDataIO.signedVarInt(in), items(in, 54), items(in, 4));
            int count = ReplayDataIO.varInt(in, 256);
            List<Effect> effects = new ArrayList<>(count);
            for (int i = 0; i < count; i++) effects.add(new Effect(ReplayDataIO.signedVarInt(in),
                ReplayDataIO.signedVarInt(in), ReplayDataIO.signedVarInt(in), in.readBoolean()));
            return new ReplayEntitySnapshot(id, uuid, KINDS[kind], owner, data, position, velocity, head,
                vitals, inventory, effects, ReplayDataIO.compactBlob(in), ReplayDataIO.compactBlob(in));
        } catch (IllegalArgumentException ex) { throw new IOException("Invalid compact entity", ex); }
    }

    private static boolean compact(DataInput in) throws IOException {
        int mode = in.readUnsignedByte();
        if (mode > 1) throw new IOException("Invalid entity value mode: " + mode);
        return mode == 1;
    }

    private static void items(DataOutput out, List<Blob> items, int max) throws IOException {
        if (items.size() > max) throw new IOException("Too many entity items");
        ReplayDataIO.varInt(out, items.size());
        for (Blob item : items) ReplayDataIO.compactBlob(out, item);
    }

    private static List<Blob> items(DataInput in, int max) throws IOException {
        int count = ReplayDataIO.varInt(in, max);
        List<Blob> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++) items.add(ReplayDataIO.compactBlob(in));
        return items;
    }
}
