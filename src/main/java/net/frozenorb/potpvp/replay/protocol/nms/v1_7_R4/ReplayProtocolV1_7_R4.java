package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.PacketContainer;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
import net.frozenorb.potpvp.replay.event.ReplayPayloads;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.model.ReplayData.Position;
import net.frozenorb.potpvp.replay.protocol.*;
import net.minecraft.server.v1_7_R4.*;
import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.io.netty.buffer.ByteBuf;
import net.minecraft.util.io.netty.buffer.Unpooled;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

/** The only renderer that knows the Hylist 1.7.10 wire format. Never creates a world entity. */
public final class ReplayProtocolV1_7_R4 implements ReplayProtocolAdapter {
    private final NativeItemCodec items = new NativeItemCodec();
    private final Field entityCounter = PacketFields.field(Entity.class, "entityCount");

    public ReplayProtocolV1_7_R4() {
        // Fail at enable, before accepting viewers, when a server fork has different mappings.
        check(PacketPlayOutNamedEntitySpawn.class, "a", "b", "c", "d", "e", "f", "g", "h", "i");
        check(PacketPlayOutSpawnEntity.class, "a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k");
        check(PacketPlayOutPlayerInfo.class, "action", "player", "gamemode", "ping", "username");
        check(PacketPlayOutEntityStatus.class, "a", "b");
        check(PacketPlayOutAnimation.class, "a", "b");
        check(PacketPlayOutEntityHeadRotation.class, "a", "b");
        check(PacketPlayOutSpawnEntityWeather.class, "a", "b", "c", "d", "e");
    }

    private static void check(Class<?> type, String... fields) {
        for (String field : fields) PacketFields.field(type, field);
    }

    public static void mainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Replay Bukkit/NMS access off server thread");
    }

    @Override public int protocolVersion() { return 5; }

    @Override public BlockState initialBlock(net.frozenorb.potpvp.arena.Arena arena, BlockPosition p) {
        mainThread();
        net.frozenorb.chunksnapshot.ChunkSnapshot baseline = arena.getResetSnapshot(p.x >> 4, p.z >> 4);
        if (!(baseline instanceof net.frozenorb.chunksnapshot.CraftChunkSnapshot)) return null;
        net.frozenorb.chunksnapshot.ChunkSectionSnapshot section =
            ((net.frozenorb.chunksnapshot.CraftChunkSnapshot) baseline).getSections()[p.y >> 4];
        return snapshotBlock(section, p);
    }

    public static BlockState snapshotBlock(net.frozenorb.chunksnapshot.ChunkSectionSnapshot section, BlockPosition p) {
        if (section == null) return new BlockState(p, 0, 0);
        byte[] ids = section.getBlockIds();
        int type = ids == null ? section.getCompactId() : ids[((p.y & 15) << 8) | ((p.z & 15) << 4) | (p.x & 15)] & 255;
        int data = section.getBlockData() == null ? section.getCompactData() & 15 : section.getBlockData().a(p.x & 15, p.y & 15, p.z & 15);
        return new BlockState(p, type, data);
    }

    @Override public void hideWorldEntities(Player viewer) {
        mainThread();
        List<Integer> ids = new ArrayList<>();
        for (org.bukkit.entity.Entity entity : viewer.getWorld().getEntities()) if (!entity.equals(viewer)) ids.add(entity.getEntityId());
        // Protocol 5 encodes destroy count as one byte.
        for (int start = 0; start < ids.size(); start += 128) {
            int[] batch = new int[Math.min(128, ids.size() - start)];
            for (int i = 0; i < batch.length; i++) batch[i] = ids.get(start + i);
            destroy(viewer, batch);
        }
    }

    @Override public void refreshWorldEntities(Player viewer) {
        mainThread();
        EntityPlayer player = ((CraftPlayer) viewer).getHandle();
        ((WorldServer) player.world).getTracker().untrackPlayer(player);
        // The normal tracker rebuilds this viewer's real entities on the next server tick.
    }

    @Override public int allocateEntityId() {
        mainThread();
        try {
            int next = entityCounter.getInt(null);
            if (next < 0 || next == Integer.MAX_VALUE) throw new IllegalStateException("Server entity IDs exhausted");
            entityCounter.setInt(null, next + 1);
            return next;
        } catch (IllegalAccessException ex) { throw new IllegalStateException("Cannot reserve entity ID", ex); }
    }

    @Override public List<Property> properties(Player player) {
        mainThread();
        List<Property> result = new ArrayList<>();
        for (net.minecraft.util.com.mojang.authlib.properties.Property p : ((CraftPlayer) player).getProfile().getProperties().values())
            result.add(new Property(p.getName(), p.getValue(), p.getSignature()));
        return result;
    }

    @Override public Blob item(org.bukkit.inventory.ItemStack item) { mainThread(); return items.encode(item); }

    @Override public Blob metadata(org.bukkit.entity.Entity entity) {
        mainThread();
        ByteBuf buffer = Unpooled.buffer();
        try {
            DataWatcher.a(((CraftEntity) entity).getHandle().getDataWatcher().c(), new PacketDataSerializer(buffer, 5), 5);
            byte[] bytes = new byte[buffer.readableBytes()];
            buffer.readBytes(bytes);
            return new Blob(bytes);
        } finally { buffer.release(); }
    }

    @SuppressWarnings("unchecked")
    private List<WatchableObject> watchers(Blob blob) {
        if (blob.size() == 0) return Collections.emptyList();
        ByteBuf buffer = Unpooled.wrappedBuffer(blob.bytes());
        try {
            List<WatchableObject> result = DataWatcher.b(new PacketDataSerializer(buffer, 5));
            if (buffer.isReadable()) throw new IllegalArgumentException("Trailing entity metadata");
            return result == null ? Collections.emptyList() : result;
        } finally { buffer.release(); }
    }

    @Override public float headYaw(Player player) { mainThread(); return ((CraftPlayer) player).getHandle().getHeadRotation(); }
    @Override public Vitals vitals(Player p) {
        mainThread();
        return new Vitals(p.getHealth(), p.getMaxHealth(), p.getFoodLevel(), p.getSaturation(), p.getFireTicks(),
            ((CraftPlayer) p).getHandle().getDataWatcher().getByte(0) & 255);
    }

    public static Position position(org.bukkit.entity.Entity entity) {
        Location l = entity.getLocation();
        return new Position(l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), entity.isOnGround());
    }

    public static Velocity velocity(org.bukkit.entity.Entity entity) {
        Vector v = entity.getVelocity();
        return new Velocity(v.getX(), v.getY(), v.getZ());
    }

    public static ReplayEntitySnapshot.Kind kind(org.bukkit.entity.Entity entity) {
        if (entity instanceof Player) return ReplayEntitySnapshot.Kind.PLAYER;
        if (entity instanceof org.bukkit.entity.Item) return ReplayEntitySnapshot.Kind.ITEM;
        if (entity instanceof org.bukkit.entity.Arrow) return ReplayEntitySnapshot.Kind.ARROW;
        if (entity instanceof org.bukkit.entity.FishHook) return ReplayEntitySnapshot.Kind.FISHING_HOOK;
        if (entity instanceof org.bukkit.entity.Snowball) return ReplayEntitySnapshot.Kind.SNOWBALL;
        if (entity instanceof org.bukkit.entity.Egg) return ReplayEntitySnapshot.Kind.EGG;
        if (entity instanceof org.bukkit.entity.EnderPearl) return ReplayEntitySnapshot.Kind.ENDER_PEARL;
        if (entity instanceof org.bukkit.entity.ThrownPotion) return ReplayEntitySnapshot.Kind.SPLASH_POTION;
        if (entity instanceof org.bukkit.entity.ThrownExpBottle) return ReplayEntitySnapshot.Kind.EXPERIENCE_BOTTLE;
        if (entity instanceof org.bukkit.entity.SmallFireball) return ReplayEntitySnapshot.Kind.SMALL_FIREBALL;
        if (entity instanceof org.bukkit.entity.Fireball) return ReplayEntitySnapshot.Kind.FIREBALL;
        return null;
    }

    @Override public ReplayEntitySnapshot snapshot(org.bukkit.entity.Entity entity, int logicalId, int ownerId) {
        mainThread();
        ReplayEntitySnapshot.Kind kind = kind(entity);
        if (kind == null) throw new IllegalArgumentException("Unsupported replay entity " + entity.getType());
        Inventory inventory = Inventory.EMPTY;
        Vitals vitals = Vitals.DEFAULT;
        List<Effect> effects = new ArrayList<>();
        float head = entity.getLocation().getYaw();
        if (entity instanceof Player) {
            Player p = (Player) entity;
            List<Blob> contents = new ArrayList<>(), armor = new ArrayList<>();
            for (org.bukkit.inventory.ItemStack stack : p.getInventory().getContents()) contents.add(item(stack));
            for (org.bukkit.inventory.ItemStack stack : p.getInventory().getArmorContents()) armor.add(item(stack));
            inventory = new Inventory(p.getInventory().getHeldItemSlot(), contents, armor);
            int flags = ((CraftPlayer) p).getHandle().getDataWatcher().getByte(0) & 255;
            vitals = new Vitals(p.getHealth(), p.getMaxHealth(), p.getFoodLevel(), p.getSaturation(), p.getFireTicks(), flags);
            head = headYaw(p);
            for (PotionEffect e : p.getActivePotionEffects()) effects.add(new Effect(e.getType().getId(), e.getAmplifier(), e.getDuration(), e.isAmbient()));
        }
        Blob objectItem = Blob.EMPTY;
        int data = 0;
        if (entity instanceof org.bukkit.entity.Item) objectItem = item(((org.bukkit.entity.Item) entity).getItemStack());
        if (entity instanceof org.bukkit.entity.ThrownPotion) {
            org.bukkit.inventory.ItemStack potion = ((org.bukkit.entity.ThrownPotion) entity).getItem();
            objectItem = item(potion);
            data = potion.getDurability() & 65535;
        }
        return new ReplayEntitySnapshot(logicalId, entity.getUniqueId(), kind, ownerId, data, position(entity), velocity(entity),
            head, vitals, inventory, effects, metadata(entity), objectItem);
    }

    private GameProfile profile(UUID id, ReplayParticipant participant) {
        GameProfile profile = new GameProfile(id, participant.name);
        for (Property p : participant.properties) profile.getProperties().put(p.name,
            new net.minecraft.util.com.mojang.authlib.properties.Property(p.name, p.value, p.signature == null ? "" : p.signature));
        return profile;
    }

    private void playerInfo(Player viewer, GameProfile profile, int action) {
        PacketPlayOutPlayerInfo packet = new PacketPlayOutPlayerInfo();
        PacketFields.set(packet, "action", action);
        PacketFields.set(packet, "player", profile);
        PacketFields.set(packet, "username", profile.getName());
        PacketFields.set(packet, "gamemode", 0);
        PacketFields.set(packet, "ping", 0);
        send(viewer, packet);
    }

    @Override public void spawnPlayer(Player viewer, int id, UUID profileId, ReplayParticipant participant, ReplayEntitySnapshot state, Position position) {
        GameProfile profile = profile(profileId, participant);
        playerInfo(viewer, profile, 0);
        PacketPlayOutNamedEntitySpawn packet = new PacketPlayOutNamedEntitySpawn();
        PacketFields.set(packet, "a", id);
        PacketFields.set(packet, "b", profile);
        PacketFields.set(packet, "c", RelativeMovement.fixed(position.x));
        PacketFields.set(packet, "d", RelativeMovement.fixed(position.y));
        PacketFields.set(packet, "e", RelativeMovement.fixed(position.z));
        PacketFields.set(packet, "f", angle(position.yaw));
        PacketFields.set(packet, "g", angle(position.pitch));
        ItemStack hand = items.decodeNative(state.inventory.hand());
        PacketFields.set(packet, "h", hand == null ? 0 : Item.getId(hand.getItem()));
        DataWatcher watcher = new DataWatcher((Entity) null);
        for (WatchableObject value : watchers(state.metadata)) watcher.a(value.a(), value.b());
        PacketFields.set(packet, "i", watcher);
        send(viewer, packet);
    }

    @Override public void removeProfile(Player viewer, UUID id, ReplayParticipant participant) { playerInfo(viewer, profile(id, participant), 4); }
    @Override public void nameTag(Player viewer, int id, ReplayParticipant participant) {
        ScoreboardTeam team = new ScoreboardTeam(new Scoreboard(), "rp" + Integer.toHexString(id));
        team.setPrefix(participant.team % 2 == 0 ? "\u00a7d" : "\u00a7b");
        team.getPlayerNameSet().add(participant.name);
        send(viewer, new PacketPlayOutScoreboardTeam(team, 0));
    }
    @Override public void removeNameTag(Player viewer, int id) {
        send(viewer, new PacketPlayOutScoreboardTeam(new ScoreboardTeam(new Scoreboard(), "rp" + Integer.toHexString(id)), 1));
    }

    @Override public void spawnObject(Player viewer, int id, int owner, ReplayEntitySnapshot state, Position position) {
        int type, data = state.objectData;
        switch (state.kind) {
            case ITEM: type = 2; data = 1; break;
            case ARROW: type = 60; data = owner == 0 ? id : owner; break;
            case FISHING_HOOK: type = 90; data = owner == 0 ? id : owner; break;
            case SNOWBALL: type = 61; break;
            case EGG: type = 62; break;
            case ENDER_PEARL: type = 65; break;
            case SPLASH_POTION: type = 73; break;
            case EXPERIENCE_BOTTLE: type = 75; break;
            case FIREBALL: type = 63; break;
            case SMALL_FIREBALL: type = 64; break;
            default: throw new IllegalArgumentException("Not a replay object: " + state.kind);
        }
        PacketPlayOutSpawnEntity packet = new PacketPlayOutSpawnEntity();
        PacketFields.set(packet, "a", id);
        PacketFields.set(packet, "b", RelativeMovement.fixed(position.x));
        PacketFields.set(packet, "c", RelativeMovement.fixed(position.y));
        PacketFields.set(packet, "d", RelativeMovement.fixed(position.z));
        PacketFields.set(packet, "e", motion(state.velocity.x));
        PacketFields.set(packet, "f", motion(state.velocity.y));
        PacketFields.set(packet, "g", motion(state.velocity.z));
        PacketFields.set(packet, "h", (int) angle(position.pitch));
        PacketFields.set(packet, "i", (int) angle(position.yaw));
        PacketFields.set(packet, "j", type);
        PacketFields.set(packet, "k", data);
        send(viewer, packet);
        metadata(viewer, id, state.metadata);
        if (state.kind == ReplayEntitySnapshot.Kind.ITEM && state.item.size() > 0)
            send(viewer, new PacketPlayOutEntityMetadata(id, Collections.singletonList(new WatchableObject(5, 10, items.decodeNative(state.item))), true));
    }

    @Override public void destroy(Player viewer, int... ids) { if (ids.length > 0) send(viewer, new PacketPlayOutEntityDestroy(ids)); }
    @Override public void move(Player viewer, int id, Position previous, Position next, boolean teleport) {
        if (teleport || previous == null || !RelativeMovement.fits(previous, next)) {
            send(viewer, new PacketPlayOutEntityTeleport(id, RelativeMovement.fixed(next.x), RelativeMovement.fixed(next.y),
                RelativeMovement.fixed(next.z), angle(next.yaw), angle(next.pitch), next.onGround, false));
        } else {
            send(viewer, new PacketPlayOutRelEntityMoveLook(id, RelativeMovement.delta(previous.x, next.x),
                RelativeMovement.delta(previous.y, next.y), RelativeMovement.delta(previous.z, next.z), angle(next.yaw), angle(next.pitch), next.onGround));
        }
    }
    @Override public void head(Player viewer, int id, float yaw) {
        PacketPlayOutEntityHeadRotation packet = new PacketPlayOutEntityHeadRotation();
        PacketFields.set(packet, "a", id); PacketFields.set(packet, "b", angle(yaw)); send(viewer, packet);
    }
    @Override public void equipment(Player viewer, int id, int slot, Blob item) { send(viewer, new PacketPlayOutEntityEquipment(id, slot, items.decodeNative(item))); }
    @Override public void metadata(Player viewer, int id, Blob metadata) { send(viewer, new PacketPlayOutEntityMetadata(id, watchers(metadata), true)); }
    @Override public void health(Player viewer, int id, Vitals vitals) {
        // Flags belong to recorded metadata; Vitals may predate the latest burning/sneaking change.
        send(viewer, new PacketPlayOutEntityMetadata(id, Collections.singletonList(new WatchableObject(3, 6, (float) vitals.health)), true));
    }
    @Override public void animation(Player viewer, int id, int animation) {
        PacketPlayOutAnimation packet = new PacketPlayOutAnimation();
        PacketFields.set(packet, "a", id); PacketFields.set(packet, "b", animation); send(viewer, packet);
    }
    @Override public void status(Player viewer, int id, int status) {
        if (status == 3) {
            // 1.7's status 3 invokes EntityPlayer.onDeath client-side and drops its equipped items locally.
            // Health zero drives the same deathTime/rotation without creating untracked client entities.
            send(viewer, deathPacket(id));
            return;
        }
        PacketPlayOutEntityStatus packet = new PacketPlayOutEntityStatus();
        PacketFields.set(packet, "a", id); PacketFields.set(packet, "b", (byte) status); send(viewer, packet);
    }
    public static PacketPlayOutEntityMetadata deathPacket(int id) {
        return new PacketPlayOutEntityMetadata(id, Collections.singletonList(new WatchableObject(3, 6, 0.0F)), true);
    }
    @Override public void lightning(Player viewer, int id, Position position) { send(viewer, lightningPacket(id, position)); }
    public static PacketPlayOutSpawnEntityWeather lightningPacket(int id, Position position) {
        PacketPlayOutSpawnEntityWeather packet = new PacketPlayOutSpawnEntityWeather();
        PacketFields.set(packet, "a", id);
        PacketFields.set(packet, "b", RelativeMovement.fixed(position.x));
        PacketFields.set(packet, "c", RelativeMovement.fixed(position.y));
        PacketFields.set(packet, "d", RelativeMovement.fixed(position.z));
        PacketFields.set(packet, "e", 1);
        return packet;
    }
    @Override public void velocity(Player viewer, int id, Velocity v) { send(viewer, new PacketPlayOutEntityVelocity(id, v.x, v.y, v.z)); }
    @Override public void effect(Player viewer, int id, Effect e) { send(viewer, new PacketPlayOutEntityEffect(id, new MobEffect(e.id, e.duration, e.amplifier, e.ambient))); }
    @Override public void removeEffect(Player viewer, int id, int effect) { send(viewer, new PacketPlayOutRemoveEntityEffect(id, new MobEffect(effect, 0, 0))); }
    @Override public void collect(Player viewer, int collected, int collector) { send(viewer, new PacketPlayOutCollect(collected, collector)); }
    @Override public void block(Player viewer, BlockState state) {
        PacketPlayOutBlockChange packet = new PacketPlayOutBlockChange();
        packet.a = state.position.x; packet.b = state.position.y; packet.c = state.position.z;
        packet.block = Block.getById(state.type); packet.data = state.data; packet.fake = true;
        if (packet.block == null) throw new IllegalArgumentException("Unknown replay block " + state.type);
        send(viewer, packet);
    }
    @Override public void breakProgress(Player viewer, int id, BlockPosition p, int stage) { send(viewer, new PacketPlayOutBlockBreakAnimation(id, p.x, p.y, p.z, stage)); }
    @Override public void sound(Player viewer, ReplayPayloads.Sound s) { send(viewer, new PacketPlayOutNamedSoundEffect(s.name, s.position.x, s.position.y, s.position.z, s.volume, s.pitch)); }
    @Override public void worldEffect(Player viewer, ReplayPayloads.WorldEffect e) { send(viewer, new PacketPlayOutWorldEvent(e.id, e.position.x, e.position.y, e.position.z, e.data, e.global)); }
    @Override public void particle(Player viewer, ReplayPayloads.Particle p) { send(viewer, new PacketPlayOutWorldParticles(p.name, (float) p.position.x, (float) p.position.y, (float) p.position.z, p.dx, p.dy, p.dz, p.speed, p.count)); }

    private static byte angle(float value) { return (byte) Math.floor(value * 256.0F / 360.0F); }
    private static int motion(double value) { return (int) (Math.max(-3.9, Math.min(3.9, value)) * 8000); }
    static void send(Player viewer, Packet packet) {
        mainThread();
        try { ProtocolLibrary.getProtocolManager().sendServerPacket(viewer, PacketContainer.fromPacket(packet), false); }
        catch (InvocationTargetException ex) { throw new IllegalStateException("Replay packet send failed", ex); }
    }
}
