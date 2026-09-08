package net.frozenorb.potpvp.replay.recording;

import java.util.*;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.match.*;
import net.frozenorb.potpvp.replay.ReplaySettings;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.integration.ReplayArenaLease;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.protocol.*;
import net.frozenorb.qlib.cuboid.Cuboid;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** One match's logical entity namespace and observation buffer, owned by the main tick. */
public final class MatchReplayRecorder {
    private final Match match;
    private final ReplayProtocolAdapter protocol;
    private final ReplayRecordingBuilder builder;
    private final Map<UUID, Tracked> entities = new LinkedHashMap<>();
    private final Map<Integer, Integer> realIds = new HashMap<>();
    private final Set<Object> packetsThisTick = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<UUID> dead = new HashSet<>();
    private final Map<BlockPosition, BlockState> lastBlocks = new HashMap<>();
    private final Map<Long, List<BlockPosition>> blocksByChunk = new HashMap<>();
    private final int startedTick;
    private int tick, nextId = 1;
    private boolean closed;
    private Blob lastTab = Blob.EMPTY;

    private static final class Tracked {
        final Entity entity;
        final int id;
        final BukkitReplayState inventoryCache = new BukkitReplayState();
        Position position;
        Velocity velocity;
        Inventory inventory;
        Vitals vitals;
        Blob metadata;
        float head;
        Map<Integer, Effect> effects = new HashMap<>();
        Tracked(Entity entity, ReplayEntitySnapshot state) {
            this.entity = entity; id = state.entityId; position = state.position; velocity = state.velocity;
            inventory = state.inventory; vitals = state.vitals; metadata = state.metadata; head = state.headYaw;
            for (Effect e : state.effects) effects.put(e.id, e);
        }
    }

    public MatchReplayRecorder(PotPvPSI plugin, Match match, ReplayProtocolAdapter protocol, ReplaySettings settings, int serverTick) {
        this.match = match; this.protocol = protocol; startedTick = serverTick;
        List<ReplayParticipant> participants = new ArrayList<>();
        List<ReplayEntitySnapshot> initial = new ArrayList<>();
        for (int teamIndex = 0; teamIndex < match.getTeams().size(); teamIndex++) {
            for (UUID uuid : match.getTeams().get(teamIndex).getAllMembers()) {
                Player p = Bukkit.getPlayer(uuid);
                if (p == null) throw new IllegalStateException("Participant left before initial snapshot: " + uuid);
                int id = nextId++;
                participants.add(new ReplayParticipant(id, teamIndex, uuid, p.getName(), protocol.properties(p)));
                ReplayEntitySnapshot snapshot = protocol.snapshot(p, id, 0);
                initial.add(snapshot); track(p, snapshot);
            }
        }
        Cuboid b = match.getArena().getBounds();
        Position origin = new Position(b.getLowerX(), b.getLowerY(), b.getLowerZ(), 0, 0, false);
        ReplayMetadata metadata = new ReplayMetadata(match.get_id(), match.get_id(), protocol.protocolVersion(), System.currentTimeMillis(), 0,
            match.getArena().getSchematic(), ReplayArenaLease.version(plugin.getArenaHandler(), match.getArena()),
            match.getArena().getSpectatorSpawn().getWorld().getName(), origin,
            BukkitReplayState.position(match.getArena().getSpectatorSpawn(), false), b.getUpperX() - b.getLowerX() + 1,
            b.getUpperY() - b.getLowerY() + 1, b.getUpperZ() - b.getLowerZ() + 1,
            match.getKitType().getId(), match.getKitType().getDisplayName(), match.isRanked(), -1, "", false, participants);
        builder = new ReplayRecordingBuilder(metadata, initial, settings.maxEvents, settings.maxTicks, settings.maxBytes);
        sampleTab();
    }

    private void track(Entity entity, ReplayEntitySnapshot snapshot) {
        entities.put(entity.getUniqueId(), new Tracked(entity, snapshot));
        realIds.put(entity.getEntityId(), snapshot.entityId);
    }

    public Match match() { return match; }
    public int logicalId(int realId) { return realIds.getOrDefault(realId, 0); }
    public int logicalId(UUID uuid) { Tracked t = entities.get(uuid); return t == null ? 0 : t.id; }
    public int tickOffset() { return tick; }
    public boolean full() { return builder.isTruncated(); }
    public void truncate() { builder.truncate(); }
    public long bytes() { return builder.estimatedBytes(); }
    public boolean owns(UUID uuid) { return entities.containsKey(uuid); }
    public boolean alive(UUID uuid) { return owns(uuid) && !dead.contains(uuid); }
    public boolean acceptPacket(Object packet) {
        if (full()) return false;
        if (packetsThisTick.size() >= 8192) { truncate(); return false; }
        return packetsThisTick.add(packet);
    }
    public boolean contains(Location location) {
        Cuboid b = match.getArena().getBounds();
        return location.getWorld().equals(match.getArena().getSpectatorSpawn().getWorld())
            && location.getX() >= b.getLowerX() && location.getX() <= b.getUpperX() + 1
            && location.getY() >= b.getLowerY() && location.getY() <= b.getUpperY() + 1
            && location.getZ() >= b.getLowerZ() && location.getZ() <= b.getUpperZ() + 1;
    }
    public boolean intersectsChunk(org.bukkit.World world, int x, int z) {
        Cuboid b = match.getArena().getBounds();
        return world.equals(match.getArena().getSpectatorSpawn().getWorld())
            && x >= (b.getLowerX() >> 4) && x <= (b.getUpperX() >> 4)
            && z >= (b.getLowerZ() >> 4) && z <= (b.getUpperZ() >> 4);
    }
    public void event(ReplayEventType type, int logicalId, Blob payload) {
        if (!closed) builder.append(tick, type, logicalId, payload);
    }
    public void original(BlockState state) {
        if (closed || lastBlocks.containsKey(state.position)) return;
        builder.original(state);
        if (!builder.isTruncated()) {
            lastBlocks.put(state.position, state);
            blocksByChunk.computeIfAbsent(chunk(state.position.x >> 4, state.position.z >> 4), key -> new ArrayList<>()).add(state.position);
        }
    }
    public void block(BlockState state) {
        if (closed || full()) return;
        BlockState before = lastBlocks.get(state.position);
        if (before == null) {
            // Fluid decay and native physics can update blocks without a Bukkit place/break event.
            before = protocol.initialBlock(match.getArena(), state.position);
            if (before == null) return;
            original(before);
        }
        if (before.type != state.type || before.data != state.data) {
            event(ReplayEventType.BLOCK_CHANGE, 0, ReplayPayloads.block(state)); lastBlocks.put(state.position, state);
        }
    }
    public void captureBlock(org.bukkit.World world, BlockPosition position) {
        if (contains(new Location(world, position.x, position.y, position.z))) block(BukkitReplayState.block(world.getBlockAt(position.x, position.y, position.z)));
    }
    public void captureKnownChunk(org.bukkit.World world, int x, int z) {
        if (!world.equals(match.getArena().getSpectatorSpawn().getWorld()) || !world.isChunkLoaded(x, z)) return;
        List<BlockPosition> known = blocksByChunk.get(chunk(x, z));
        if (known != null) for (BlockPosition p : known) block(BukkitReplayState.block(world.getBlockAt(p.x, p.y, p.z)));
    }
    private static long chunk(int x, int z) { return ((long) x << 32) | (z & 0xffffffffL); }

    public void advance(int serverTick) {
        tick = Math.max(tick, serverTick - startedTick);
        packetsThisTick.clear();
        sampleTab();
        for (Tracked t : new ArrayList<>(entities.values())) {
            if (t.entity instanceof Player) {
                Player player = (Player) t.entity;
                boolean participating = match.getTeams().stream().anyMatch(team -> team.isAlive(player.getUniqueId()));
                if (dead.contains(player.getUniqueId())) {
                    if (participating && (match.getState() == MatchState.IN_PROGRESS || match.getState() == MatchState.COUNTDOWN) && player.isOnline()) {
                        event(ReplayEventType.PLAYER_DESPAWN, t.id, Blob.EMPTY);
                        ReplayEntitySnapshot spawn = protocol.snapshot(player, t.id, 0);
                        event(ReplayEventType.PLAYER_SPAWN, t.id, ReplayPayloads.entity(spawn));
                        track(player, spawn); dead.remove(player.getUniqueId());
                    }
                    continue;
                }
                if (!player.isOnline()) { despawn(t); continue; }
                samplePlayer(t, player, player.getInventory().getHeldItemSlot());
            } else {
                if (!t.entity.isValid() || t.entity.isDead()) { despawn(t); continue; }
                samplePosition(t, false);
                Blob metadata = protocol.metadata(t.entity);
                if (!metadata.equals(t.metadata)) { event(ReplayEventType.ENTITY_METADATA, t.id, metadata); t.metadata = metadata; }
            }
        }
    }

    private void samplePosition(Tracked t, boolean player) {
        Position next = BukkitReplayState.position(t.entity);
        boolean correction = tick % 40 == 0 || !RelativeMovement.fits(t.position, next);
        if (!next.equals(t.position) || correction) {
            ReplayEventType type;
            if (player) type = correction ? ReplayEventType.PLAYER_TELEPORT
                : (next.x == t.position.x && next.y == t.position.y && next.z == t.position.z ? ReplayEventType.PLAYER_LOOK : ReplayEventType.PLAYER_MOVE);
            else type = t.entity instanceof org.bukkit.entity.Item ? (correction ? ReplayEventType.ENTITY_TELEPORT : ReplayEventType.ENTITY_MOVE) : ReplayEventType.PROJECTILE_MOVE;
            event(type, t.id, ReplayPayloads.position(next)); t.position = next;
        }
        Velocity velocity = BukkitReplayState.velocity(t.entity);
        if (!velocity.equals(t.velocity)) {
            event(player ? ReplayEventType.PLAYER_VELOCITY : ReplayEventType.ENTITY_VELOCITY, t.id, ReplayPayloads.velocity(velocity)); t.velocity = velocity;
        }
    }

    private void samplePlayer(Tracked t, Player player, int heldSlot) {
        samplePosition(t, true);
        float head = protocol.headYaw(player);
        if (head != t.head) { event(ReplayEventType.PLAYER_HEAD_ROTATION, t.id, ReplayPayloads.number(head)); t.head = head; }
        Inventory inventory = t.inventoryCache.inventory(player, protocol, heldSlot);
        if (!inventory.equals(t.inventory)) {
            if (!inventory.hand().equals(t.inventory.hand())) event(ReplayEventType.PLAYER_EQUIPMENT, t.id, ReplayPayloads.equipment(0, inventory.hand()));
            for (int slot = 0; slot < inventory.armor.size(); slot++) if (slot >= t.inventory.armor.size() || !inventory.armor.get(slot).equals(t.inventory.armor.get(slot)))
                event(ReplayEventType.PLAYER_EQUIPMENT, t.id, ReplayPayloads.equipment(slot + 1, inventory.armor.get(slot)));
            event(inventory.heldSlot != t.inventory.heldSlot ? ReplayEventType.PLAYER_HELD_ITEM : ReplayEventType.PLAYER_INVENTORY, t.id, ReplayPayloads.inventory(inventory));
            t.inventory = inventory;
        }
        Vitals vitals = protocol.vitals(player);
        if (!vitals.equals(t.vitals)) { event(ReplayEventType.PLAYER_HEALTH, t.id, ReplayPayloads.vitals(vitals)); t.vitals = vitals; }
        Blob metadata = protocol.metadata(player);
        if (!metadata.equals(t.metadata)) { event(ReplayEventType.ENTITY_METADATA, t.id, metadata); t.metadata = metadata; }
        Map<Integer, Effect> effects = new HashMap<>();
        for (Effect e : BukkitReplayState.effects(player)) {
            effects.put(e.id, e); Effect before = t.effects.get(e.id);
            if (before == null || before.amplifier != e.amplifier || before.ambient != e.ambient || e.duration > before.duration)
                event(ReplayEventType.PLAYER_POTION_ADD, t.id, ReplayPayloads.effect(e));
        }
        for (Integer id : t.effects.keySet()) if (!effects.containsKey(id)) event(ReplayEventType.PLAYER_POTION_REMOVE, t.id, ReplayPayloads.number(id));
        t.effects = effects;
    }

    public void held(Player player, int newSlot) {
        Tracked t = entities.get(player.getUniqueId());
        if (t != null && !dead.contains(player.getUniqueId())) samplePlayer(t, player, newSlot);
    }
    public void teleport(Player player, Location target) {
        Tracked t = entities.get(player.getUniqueId());
        if (t == null || dead.contains(player.getUniqueId())) return;
        Position next = BukkitReplayState.position(target, false);
        event(ReplayEventType.PLAYER_TELEPORT, t.id, ReplayPayloads.position(next)); t.position = next;
    }

    public void death(Player player) {
        Tracked t = entities.get(player.getUniqueId());
        if (t == null || dead.contains(player.getUniqueId())) return;
        samplePlayer(t, player, player.getInventory().getHeldItemSlot());
        Vitals v = t.vitals;
        event(ReplayEventType.PLAYER_HEALTH, t.id, ReplayPayloads.vitals(new Vitals(0, v.maxHealth, v.food, v.saturation, v.fireTicks, v.flags)));
        event(ReplayEventType.PLAYER_DEATH, t.id, Blob.EMPTY);
        dead.add(player.getUniqueId());
    }

    public void health(Player player, double health) {
        Tracked t = entities.get(player.getUniqueId());
        if (t == null || dead.contains(player.getUniqueId())) return;
        Vitals before = protocol.vitals(player);
        Vitals after = new Vitals(Math.max(0, Math.min(health, before.maxHealth)), before.maxHealth, before.food, before.saturation, before.fireTicks, before.flags);
        event(ReplayEventType.PLAYER_HEALTH, t.id, ReplayPayloads.vitals(after)); t.vitals = after;
    }

    public void potion(Player player, org.bukkit.potion.PotionEffect effect, boolean add) {
        Tracked t = entities.get(player.getUniqueId());
        if (t == null || dead.contains(player.getUniqueId())) return;
        int id = effect.getType().getId();
        if (add) {
            Effect value = new Effect(id, effect.getAmplifier(), effect.getDuration(), effect.isAmbient());
            event(ReplayEventType.PLAYER_POTION_ADD, t.id, ReplayPayloads.effect(value)); t.effects.put(id, value);
        } else { event(ReplayEventType.PLAYER_POTION_REMOVE, t.id, ReplayPayloads.number(id)); t.effects.remove(id); }
    }

    public void spawn(Entity entity, int owner) {
        if (closed || owns(entity.getUniqueId())) return;
        if (entities.size() >= 8192) { truncate(); return; }
        ReplayEntitySnapshot snapshot = protocol.snapshot(entity, nextId++, owner);
        event(snapshot.kind == ReplayEntitySnapshot.Kind.ITEM ? ReplayEventType.ITEM_SPAWN
            : snapshot.kind == ReplayEntitySnapshot.Kind.FIREBALL || snapshot.kind == ReplayEntitySnapshot.Kind.SMALL_FIREBALL
                ? ReplayEventType.ENTITY_SPAWN : ReplayEventType.PROJECTILE_SPAWN,
            snapshot.entityId, ReplayPayloads.entity(snapshot));
        track(entity, snapshot);
    }

    private void despawn(Tracked t) {
        event(t.entity instanceof Player ? ReplayEventType.PLAYER_DESPAWN : t.entity instanceof org.bukkit.entity.Item
            ? ReplayEventType.ENTITY_DESTROY : ReplayEventType.PROJECTILE_DESTROY, t.id, Blob.EMPTY);
        entities.remove(t.entity.getUniqueId()); realIds.remove(t.entity.getEntityId());
    }

    public ReplayRecording finish(String reason) {
        if (closed) throw new IllegalStateException("Match recording already closed");
        // Snapshot the surviving results while inventories still belong to the fight.
        for (Tracked t : entities.values()) if (t.entity instanceof Player && ((Player) t.entity).isOnline() && !dead.contains(t.entity.getUniqueId()))
            samplePlayer(t, (Player) t.entity, ((Player) t.entity).getInventory().getHeldItemSlot());
        closed = true;
        return builder.finish(tick, match.getWinner() == null ? -1 : match.getTeams().indexOf(match.getWinner()), reason);
    }
    public void message(String text) { event(ReplayEventType.MATCH_CHAT, 0, new Blob(text.getBytes(java.nio.charset.StandardCharsets.UTF_8))); }
    public void lightning(Position position) { event(ReplayEventType.LIGHTNING, nextId++, ReplayPayloads.position(position)); }
    public void result() {
        String json = PotPvPSI.getGson().toJson(match.getPostMatchPlayers().values());
        event(ReplayEventType.MATCH_RESULT, 0, new Blob(json.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    private void sampleTab() {
        StringBuilder text = new StringBuilder();
        for (net.frozenorb.potpvp.match.MatchTeam team : match.getTeams()) for (UUID id : team.getAllMembers()) {
            Player p = Bukkit.getPlayer(id);
            text.append(id).append(',').append(match.getAccuracy(id)).append(',')
                .append(p == null ? 0 : net.frozenorb.qlib.util.PlayerUtils.getPing(p)).append('\n');
        }
        Blob next = new Blob(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!next.equals(lastTab)) { event(ReplayEventType.MATCH_TAB, 0, next); lastTab = next; }
    }
}
