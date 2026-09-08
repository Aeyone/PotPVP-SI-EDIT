package net.frozenorb.potpvp.replay.protocol;

import java.util.List;
import java.util.UUID;
import net.frozenorb.potpvp.replay.event.ReplayPayloads;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** All methods run on the server thread. No packet or live entity is persisted. */
public interface ReplayProtocolAdapter {
    int protocolVersion();
    int allocateEntityId();
    void hideWorldEntities(Player viewer);
    void refreshWorldEntities(Player viewer);
    BlockState initialBlock(net.frozenorb.potpvp.arena.Arena arena, BlockPosition position);
    List<Property> properties(Player player);
    Blob item(ItemStack item);
    Blob metadata(Entity entity);
    float headYaw(Player player);
    Vitals vitals(Player player);
    ReplayEntitySnapshot snapshot(Entity entity, int logicalId, int ownerId);
    void spawnPlayer(Player viewer, int fakeId, UUID profileId, ReplayParticipant participant, ReplayEntitySnapshot snapshot, Position position);
    void removeProfile(Player viewer, UUID profileId, ReplayParticipant participant);
    void nameTag(Player viewer, int fakeId, ReplayParticipant participant);
    void removeNameTag(Player viewer, int fakeId);
    void spawnObject(Player viewer, int fakeId, int ownerFakeId, ReplayEntitySnapshot snapshot, Position position);
    void destroy(Player viewer, int... ids);
    void move(Player viewer, int fakeId, Position previous, Position next, boolean teleport);
    void head(Player viewer, int fakeId, float yaw);
    void equipment(Player viewer, int fakeId, int slot, Blob item);
    void metadata(Player viewer, int fakeId, Blob metadata);
    void health(Player viewer, int fakeId, Vitals vitals);
    void animation(Player viewer, int fakeId, int animation);
    void status(Player viewer, int fakeId, int status);
    void lightning(Player viewer, int fakeId, Position position);
    void velocity(Player viewer, int fakeId, Velocity velocity);
    void effect(Player viewer, int fakeId, Effect effect);
    void removeEffect(Player viewer, int fakeId, int effect);
    void collect(Player viewer, int collectedFakeId, int collectorFakeId);
    void block(Player viewer, BlockState block);
    void breakProgress(Player viewer, int fakeId, BlockPosition position, int stage);
    void sound(Player viewer, ReplayPayloads.Sound sound);
    void worldEffect(Player viewer, ReplayPayloads.WorldEffect effect);
    void particle(Player viewer, ReplayPayloads.Particle particle);
}
