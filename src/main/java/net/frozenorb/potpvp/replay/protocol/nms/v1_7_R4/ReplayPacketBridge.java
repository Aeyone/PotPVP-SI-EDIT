package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.*;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.model.ReplayData.Position;
import net.frozenorb.potpvp.replay.recording.*;
import net.frozenorb.potpvp.replay.playback.ReplayPlaybackManager;

import net.minecraft.server.v1_7_R4.*;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import static com.comphenix.protocol.PacketType.Play.Server.*;

/**
 * Capture actual result packets;
 * block live-world packets from entering an isolated replay camera.
 */
public final class ReplayPacketBridge extends PacketAdapter implements AutoCloseable {

    private static final List<PacketType> TYPES = Arrays.asList(
            ENTITY_EQUIPMENT,
            BED,
            ANIMATION,
            NAMED_ENTITY_SPAWN,
            COLLECT,
            SPAWN_ENTITY,
            SPAWN_ENTITY_LIVING,
            SPAWN_ENTITY_PAINTING,
            SPAWN_ENTITY_EXPERIENCE_ORB,
            ENTITY_VELOCITY,
            ENTITY_DESTROY,
            ENTITY,
            REL_ENTITY_MOVE,
            ENTITY_LOOK,
            ENTITY_MOVE_LOOK,
            ENTITY_TELEPORT,
            ENTITY_HEAD_ROTATION,
            ENTITY_STATUS,
            ATTACH_ENTITY,
            ENTITY_METADATA,
            ENTITY_EFFECT,
            REMOVE_ENTITY_EFFECT,
            UPDATE_ATTRIBUTES,
            BLOCK_CHANGE,
            MULTI_BLOCK_CHANGE,
            BLOCK_ACTION,
            BLOCK_BREAK_ANIMATION,
            EXPLOSION,
            WORLD_EVENT,
            NAMED_SOUND_EFFECT,
            WORLD_PARTICLES,
            SPAWN_ENTITY_WEATHER,
            MAP_CHUNK,
            MAP_CHUNK_BULK,
            SCOREBOARD_TEAM,
            PacketType.Play.Client.BLOCK_DIG,
            PacketType.Play.Client.BLOCK_PLACE,
            PacketType.Play.Client.ARM_ANIMATION
    );

    private final ReplayRecordingManager recordings;
    private final ReplayPlaybackManager playback;
    private final Predicate<Player> isolated;
    private final Consumer<Player> chunks;
    private final java.util.function.Function<Player, Set<String>> ghostNames;
    private final java.util.function.BiPredicate<Player, Integer> peerEntity;

    private static final Set<PacketType> PEER_PACKETS = new HashSet<>(Arrays.asList(
            NAMED_ENTITY_SPAWN, ENTITY_EQUIPMENT, ANIMATION, ENTITY_VELOCITY, ENTITY,
            REL_ENTITY_MOVE, ENTITY_LOOK, ENTITY_MOVE_LOOK, ENTITY_TELEPORT, ENTITY_HEAD_ROTATION,
            ENTITY_STATUS, ENTITY_METADATA, ENTITY_EFFECT, REMOVE_ENTITY_EFFECT, UPDATE_ATTRIBUTES));

    public ReplayPacketBridge(
            Plugin plugin,
            ReplayRecordingManager recordings,
            Predicate<Player> isolated,
            Consumer<Player> chunks,
            java.util.function.Function<Player, Set<String>> ghostNames,
            java.util.function.BiPredicate<Player, Integer> peerEntity,
            ReplayPlaybackManager playback
    ) {
        super(plugin, ListenerPriority.HIGHEST, TYPES);

        this.recordings = recordings;
        this.playback = playback;
        this.isolated = isolated;
        this.chunks = chunks;
        this.ghostNames = ghostNames;
        this.peerEntity = peerEntity;
        PacketFields.field(PacketPlayOutScoreboardTeam.class, "e");

        PacketFields.field(PacketPlayOutMultiBlockChange.class, "b");
        PacketFields.field(PacketPlayOutMultiBlockChange.class, "ashort");

        PacketFields.field(PacketPlayOutMapChunk.class, "a");
        PacketFields.field(PacketPlayOutMapChunk.class, "b");

        PacketFields.field(PacketPlayOutMapChunkBulk.class, "a");
        PacketFields.field(PacketPlayOutMapChunkBulk.class, "b");

        ProtocolLibrary.getProtocolManager().addPacketListener(this);
    }

    @Override
    public void onPacketReceiving(PacketEvent event) {
        Player player = event.getPlayer();
        if (!isolated.test(player)) return;
        // Stop the request before NMS can edit a block, including paths without a Bukkit event.
        // Only immutable packet coordinates are queued here; world/player state is read on tick.
        event.setCancelled(true);
        Object packet = event.getPacket().getHandle();
        if (packet instanceof PacketPlayInBlockDig) {
            PacketPlayInBlockDig dig = (PacketPlayInBlockDig) packet;
            int action = dig.g(); // Verified in the supplied server jar: 0/1/2 = start/cancel/finish.
            BlockPosition position = action >= 0 && action <= 2 ? interactionPosition(dig.c(), dig.d(), dig.e()) : null;
            playback.queueInteraction(player, position, action == 0, action == 3 || action == 4);
        } else if (packet instanceof PacketPlayInBlockPlace) {
            PacketPlayInBlockPlace place = (PacketPlayInBlockPlace) packet;
            BlockPosition position = place.getFace() >= 0 && place.getFace() <= 5
                ? interactionPosition(place.c(), place.d(), place.e()) : null;
            playback.queueInteraction(player, position, true, true);
        } else if (packet instanceof PacketPlayInArmAnimation) {
            playback.queueInteraction(player, null, true, false);
        }
    }

    private static BlockPosition interactionPosition(int x, int y, int z) {
        return y < 0 || y > 255 || Math.abs((long) x) > 30000000 || Math.abs((long) z) > 30000000
            ? null : new BlockPosition(x, y, z);
    }

    @Override
    public void onPacketSending(PacketEvent event) {

        boolean chunk =
                event.getPacketType().equals(MAP_CHUNK)
                        || event.getPacketType().equals(MAP_CHUNK_BULK);

        if (isolated.test(event.getPlayer())) {
            // Keep actual cameras in this same replay visible. Ghost packets bypass this listener.
            if (event.getPacketType().equals(ENTITY_DESTROY)) return;
            if (PEER_PACKETS.contains(event.getPacketType())
                    && peerEntity.test(event.getPlayer(), event.getPacket().getIntegers().read(0))) return;
            if (event.getPacketType().equals(SCOREBOARD_TEAM)) {
                Set<String> names = ghostNames.apply(event.getPlayer());
                Collection<?> original = (Collection<?>) PacketFields.get(event.getPacket().getHandle(), "e");
                if (original != null && original.stream().anyMatch(names::contains)) {
                    PacketContainer copy = event.getPacket().shallowClone();
                    List<Object> filtered = new ArrayList<>(original); filtered.removeIf(names::contains);
                    PacketFields.set(copy.getHandle(), "e", filtered); event.setPacket(copy);
                }
                return;
            }
            if (chunk) {
                chunks.accept(event.getPlayer());
            } else {
                event.setCancelled(true);
            }
            return;
        }

        if (event.isCancelled() || !Bukkit.isPrimaryThread()) {
            return;
        }

        Object packet = event.getPacket().getHandle();
        // Native consumption sounds are recorded once even when no nearby recipient exists.
        if (packet instanceof PacketPlayOutNamedSoundEffect
                && ReplayConsumptionSounds.captures((String) PacketFields.get(packet, "a"))) return;

        if (chunk
                || packet instanceof PacketPlayOutBlockChange
                || packet instanceof PacketPlayOutMultiBlockChange) {

            captureBlocks(event.getPlayer().getWorld(), packet);
            return;
        }

        if (packet instanceof PacketPlayOutAnimation
                || packet instanceof PacketPlayOutEntityStatus
                || packet instanceof PacketPlayOutEntityVelocity) {

            int realId;

            if (packet instanceof PacketPlayOutEntityVelocity) {
                realId = ((PacketPlayOutEntityVelocity) packet).a;
            } else {
                realId = number(packet, "a").intValue();
            }

            for (MatchReplayRecorder r : recordings.active()) {

                int logical = r.logicalId(realId);

                if (logical == 0 || !r.acceptPacket(packet)) {
                    continue;
                }

                recordings.observe(r, recorder -> {

                    if (packet instanceof PacketPlayOutAnimation) {

                        recorder.event(
                                ReplayEventType.PLAYER_ANIMATION,
                                logical,
                                ReplayPayloads.number(
                                        number(packet, "b").intValue()
                                )
                        );

                    } else if (packet instanceof PacketPlayOutEntityStatus) {

                        int status = number(packet, "b").intValue();

                        if (status == 2) {
                            recorder.event(
                                    ReplayEventType.PLAYER_HURT,
                                    logical,
                                    Blob.EMPTY
                            );
                        }

                    } else {

                        PacketPlayOutEntityVelocity velocity =
                                (PacketPlayOutEntityVelocity) packet;

                        recorder.event(
                                ReplayEventType.ENTITY_VELOCITY,
                                logical,
                                ReplayPayloads.velocity(
                                        new Velocity(
                                                velocity.b / 8000.0,
                                                velocity.c / 8000.0,
                                                velocity.d / 8000.0
                                        )
                                )
                        );
                    }
                });
            }

            return;
        }

        if (!(packet instanceof PacketPlayOutNamedSoundEffect
                || packet instanceof PacketPlayOutWorldEvent
                || packet instanceof PacketPlayOutWorldParticles
                || packet instanceof PacketPlayOutBlockBreakAnimation)) {
            return;
        }

        /*
         * IMPORTANT:
         *
         * PacketPlayOutWorldEvent field layout in 1.7.10:
         *
         * a = effect id
         * b = effect data
         * c = x
         * d = y
         * e = z
         * f = global
         *
         * Other packets below use b/c/d as their position.
         */
        Position position = packetPosition(packet);

        MatchReplayRecorder r = recordings.at(
                new Location(
                        event.getPlayer().getWorld(),
                        position.x,
                        position.y,
                        position.z
                )
        );

        if (r == null || !r.acceptPacket(packet)) {
            return;
        }

        recordings.observe(r, recorder -> {

            if (packet instanceof PacketPlayOutNamedSoundEffect) {

                recorder.event(
                        ReplayEventType.SOUND,
                        0,
                        ReplayPayloads.sound(
                                new ReplayPayloads.Sound(
                                        (String) PacketFields.get(packet, "a"),
                                        position,
                                        number(packet, "e").floatValue(),
                                        number(packet, "f").floatValue() / 63.0F
                                )
                        )
                );

            } else if (packet instanceof PacketPlayOutWorldParticles) {

                recorder.event(
                        ReplayEventType.PARTICLE,
                        0,
                        ReplayPayloads.particle(
                                new ReplayPayloads.Particle(
                                        (String) PacketFields.get(packet, "a"),
                                        position,
                                        number(packet, "e").floatValue(),
                                        number(packet, "f").floatValue(),
                                        number(packet, "g").floatValue(),
                                        number(packet, "h").floatValue(),
                                        number(packet, "i").intValue()
                                )
                        )
                );

            } else if (packet instanceof PacketPlayOutWorldEvent) {

                /*
                 * WorldEvent:
                 *
                 * a = effectId
                 * b = data
                 * c = x
                 * d = y
                 * e = z
                 * f = global
                 */
                recorder.event(
                        ReplayEventType.WORLD_EFFECT,
                        0,
                        ReplayPayloads.worldEffect(
                                new ReplayPayloads.WorldEffect(
                                        number(packet, "a").intValue(),
                                        block(position),

                                        // FIX:
                                        // data is field "b", NOT field "e"
                                        number(packet, "b").intValue(),

                                        (Boolean) PacketFields.get(packet, "f")
                                )
                        )
                );

            } else {

                int id = recorder.logicalId(
                        number(packet, "a").intValue()
                );

                if (id != 0) {
                    recorder.event(
                            ReplayEventType.BLOCK_BREAK_PROGRESS,
                            id,
                            ReplayPayloads.breakProgress(
                                    block(position),
                                    // NMS writes this int as one byte; capture what the client receives.
                                    number(packet, "e").intValue() & 0xFF
                            )
                    );
                }
            }
        });
    }

    /**
     * Extract position according to the actual NMS field layout
     * of each packet.
     */
    private static Position packetPosition(Object packet) {

        if (packet instanceof PacketPlayOutNamedSoundEffect) {

            return new Position(
                    number(packet, "b").doubleValue() / 8.0,
                    number(packet, "c").doubleValue() / 8.0,
                    number(packet, "d").doubleValue() / 8.0,
                    0,
                    0,
                    false
            );
        }

        /*
         * PacketPlayOutWorldEvent is SPECIAL:
         *
         * a = effect id
         * b = effect data
         * c = x
         * d = y
         * e = z
         */
        if (packet instanceof PacketPlayOutWorldEvent) {

            return new Position(
                    number(packet, "c").doubleValue(),
                    number(packet, "d").doubleValue(),
                    number(packet, "e").doubleValue(),
                    0,
                    0,
                    false
            );
        }

        if (packet instanceof PacketPlayOutWorldParticles
                || packet instanceof PacketPlayOutBlockBreakAnimation) {

            return new Position(
                    number(packet, "b").doubleValue(),
                    number(packet, "c").doubleValue(),
                    number(packet, "d").doubleValue(),
                    0,
                    0,
                    false
            );
        }

        throw new IllegalArgumentException(
                "Unsupported spatial packet: "
                        + packet.getClass().getName()
        );
    }

    private static Number number(Object packet, String field) {
        return (Number) PacketFields.get(packet, field);
    }

    private void captureBlocks(org.bukkit.World world, Object packet) {

        int[] xs;
        int[] zs;

        if (packet instanceof PacketPlayOutBlockChange) {

            PacketPlayOutBlockChange change =
                    (PacketPlayOutBlockChange) packet;

            xs = new int[]{change.a >> 4};
            zs = new int[]{change.c >> 4};

        } else if (packet instanceof PacketPlayOutMultiBlockChange) {

            ChunkCoordIntPair at =
                    (ChunkCoordIntPair) PacketFields.get(packet, "b");

            xs = new int[]{at.x};
            zs = new int[]{at.z};

        } else if (packet instanceof PacketPlayOutMapChunk) {

            xs = new int[]{
                    number(packet, "a").intValue()
            };

            zs = new int[]{
                    number(packet, "b").intValue()
            };

        } else {

            xs = (int[]) PacketFields.get(packet, "a");
            zs = (int[]) PacketFields.get(packet, "b");
        }

        if (xs == null || zs == null) {
            return;
        }

        for (MatchReplayRecorder recorder : recordings.active()) {

            boolean relevant = false;

            for (int i = 0; i < Math.min(xs.length, zs.length); i++) {
                if (recorder.intersectsChunk(world, xs[i], zs[i])) {
                    relevant = true;
                    break;
                }
            }

            if (!relevant) {
                continue;
            }

            if (!recorder.acceptPacket(packet)) {
                continue;
            }

            recordings.observe(recorder, r -> {

                if (packet instanceof PacketPlayOutBlockChange) {

                    PacketPlayOutBlockChange change =
                            (PacketPlayOutBlockChange) packet;

                    if (change.b >= 0 && change.b < 256) {
                        r.captureBlock(
                                world,
                                new BlockPosition(
                                        change.a,
                                        change.b,
                                        change.c
                                )
                        );
                    }

                } else if (packet instanceof PacketPlayOutMultiBlockChange) {

                    ChunkCoordIntPair at =
                            (ChunkCoordIntPair) PacketFields.get(packet, "b");

                    short[] positions =
                            (short[]) PacketFields.get(packet, "ashort");

                    if (positions != null) {
                        for (short position : positions) {

                            r.captureBlock(
                                    world,
                                    new BlockPosition(
                                            (at.x << 4)
                                                    + ((position >>> 12) & 15),

                                            position & 255,

                                            (at.z << 4)
                                                    + ((position >>> 8) & 15)
                                    )
                            );
                        }
                    }

                } else if (packet instanceof PacketPlayOutMapChunk) {

                    r.captureKnownChunk(
                            world,
                            number(packet, "a").intValue(),
                            number(packet, "b").intValue()
                    );

                } else if (packet instanceof PacketPlayOutMapChunkBulk) {

                    for (int i = 0; i < Math.min(xs.length, zs.length); i++) {
                        r.captureKnownChunk(
                                world,
                                xs[i],
                                zs[i]
                        );
                    }
                }
            });
        }
    }

    private static BlockPosition block(Position p) {
        return new BlockPosition(
                (int) Math.floor(p.x),
                (int) Math.floor(p.y),
                (int) Math.floor(p.z)
        );
    }

    @Override
    public void close() {
        ProtocolLibrary
                .getProtocolManager()
                .removePacketListener(this);
    }
}
