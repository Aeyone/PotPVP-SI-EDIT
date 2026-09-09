package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import java.util.*;
import java.util.zip.*;

import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.event.*;

public final class ReplayBinaryCodec implements ReplayCodec {

    public static final int MAGIC = 0x52504C59;
    public static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;

    private final int compressionLevel;

    public ReplayBinaryCodec() {
        this(6);
    }

    public ReplayBinaryCodec(int compressionLevel) {
        if (compressionLevel < 1 || compressionLevel > 9) {
            throw new IllegalArgumentException("Replay compression level must be 1-9");
        }

        this.compressionLevel = compressionLevel;
    }

    @Override
    public void write(ReplayRecording r, OutputStream output) throws IOException {
        ReplayGzipOutputStream gzip = new ReplayGzipOutputStream(output, compressionLevel);

        try {
            DataOutputStream out = new DataOutputStream(gzip);

            /*
             * Current replay format only.
             *
             * No version field:
             *
             * MAGIC
             * metadata
             * initial entities
             * initial blocks
             * events
             * keyframes
             */

            out.writeInt(MAGIC);

            ReplayDataIO.metadata(out, r.metadata);

            out.writeInt(r.initialEntities.size());

            for (ReplayEntitySnapshot entity : r.initialEntities) {
                ReplayCompactEntityIO.write(out, entity);
            }

            out.writeInt(r.initialBlocks.size());

            for (BlockState block : r.initialBlocks) {
                ReplayDataIO.block(out, block);
            }

            /*
             * Events:
             *
             * type          VarInt
             * tick delta    VarInt
             * entity id     VarInt
             * payload size  VarInt
             * payload       compact payload
             *
             * sequence is NOT stored.
             * It is reconstructed while reading.
             */

            out.writeInt(r.events.size());

            int previousTick = 0;
            int previousSequence = -1;

            for (ReplayEvent event : r.events) {
                int expectedSequence = event.tick == previousTick ? previousSequence + 1 : 0;
                if (event.type.id < 0 || event.tick < previousTick || event.sequence != expectedSequence || event.entityId < 0) {
                    throw new IOException("Invalid replay event");
                }

                ReplayDataIO.varInt(out, event.type.id);
                ReplayDataIO.varInt(out, event.tick - previousTick);
                ReplayDataIO.varInt(out, event.entityId);

                ReplayDataIO.compactBlob(
                        out,
                        ReplayCompactPayloads.compact(event.type, event.payload)
                );

                previousTick = event.tick;
                previousSequence = event.sequence;
            }

            /*
             * Disk keyframes currently normally empty,
             * but keep the structure for now.
             */

            out.writeInt(r.keyframes.size());

            for (ReplayKeyframe keyframe : r.keyframes) {
                out.writeInt(keyframe.tick);
                out.writeInt(keyframe.eventIndex);

                out.writeInt(keyframe.entities.size());

                for (ReplayEntitySnapshot entity : keyframe.entities) {
                    ReplayCompactEntityIO.write(out, entity);
                }

                out.writeInt(keyframe.blocks.size());

                for (BlockState block : keyframe.blocks) {
                    ReplayDataIO.block(out, block);
                }
            }

            out.flush();

            gzip.finish();
            gzip.flush();

            // caller owns output stream / fsync
        } finally {
            gzip.release();
        }
    }

    private static final class ReplayGzipOutputStream extends GZIPOutputStream {

        ReplayGzipOutputStream(OutputStream out, int level) throws IOException {
            super(out, 8192);
            def.setLevel(level);
        }

        void release() {
            def.end();
        }
    }

    private DataInputStream input(InputStream input) throws IOException {
        DataInputStream in = new DataInputStream(
                new LimitedInputStream(
                        new GZIPInputStream(input),
                        MAX_DECODED_BYTES
                )
        );

        if (in.readInt() != MAGIC) {
            throw new IOException("Unsupported replay format");
        }

        return in;
    }

    @Override
    public ReplayMetadata readMetadata(InputStream input) throws IOException {
        try (DataInputStream in = input(input)) {
            return ReplayDataIO.metadata(in);
        } catch (RuntimeException e) {
            throw new IOException("Corrupt replay metadata", e);
        }
    }

    @Override
    public ReplayRecording read(InputStream input) throws IOException {
        try (DataInputStream in = input(input)) {
            ReplayMetadata metadata = ReplayDataIO.metadata(in);

            /*
             * Initial entities
             */

            int count = ReplayDataIO.count(in, ReplayDataIO.MAX_ENTITIES);

            List<ReplayEntitySnapshot> entities = new ArrayList<>(count);

            for (int i = 0; i < count; i++) {
                entities.add(ReplayCompactEntityIO.read(in));
            }

            /*
             * Initial blocks
             */

            count = ReplayDataIO.count(in, ReplayDataIO.MAX_BLOCKS);

            List<BlockState> blocks = new ArrayList<>(count);

            for (int i = 0; i < count; i++) {
                blocks.add(ReplayDataIO.block(in));
            }

            /*
             * Events
             */

            count = ReplayDataIO.count(in, ReplayDataIO.MAX_EVENTS);

            int streamEventCount = count;

            List<ReplayEvent> events = new ArrayList<>(Math.min(count, 10000));

            int lastTick = -1;
            int lastSequence = -1;
            int encodedTick = 0;
            int eventsInTick = 0;

            for (int i = 0; i < count; i++) {

                /*
                 * Compact event header
                 */

                int type = ReplayDataIO.varInt(in, Integer.MAX_VALUE);
                int tickDelta = ReplayDataIO.varInt(in, metadata.durationTicks);

                long decodedTick = (long) encodedTick + tickDelta;

                if (decodedTick > Integer.MAX_VALUE) {
                    throw new IOException("Invalid replay tick");
                }

                int tick = (int) decodedTick;

                encodedTick = tick;

                /*
                 * sequence is deterministic:
                 *
                 * new tick:
                 * 0
                 *
                 * same tick:
                 * previous + 1
                 */

                int sequence;

                if (tick == lastTick) {
                    sequence = lastSequence + 1;
                } else {
                    sequence = 0;
                }

                int entityId = ReplayDataIO.varInt(in, Integer.MAX_VALUE);
                Blob payload = ReplayDataIO.compactBlob(in);
                ReplayEventType known = ReplayEventRegistry.find(type);

                if (known != null) {
                    payload = ReplayCompactPayloads.expand(known, payload);
                }

                /*
                 * Validate ordering
                 */

                if (tick < 0 || tick < lastTick || tick > metadata.durationTicks || sequence < 0 || entityId < 0 || (tick == lastTick && sequence <= lastSequence)) {
                    throw new IOException("Invalid event ordering");
                }

                eventsInTick = tick == lastTick ? eventsInTick + 1 : 1;

                if (eventsInTick > 8192) {
                    throw new IOException("Too many replay events in one tick");
                }

                lastTick = tick;
                lastSequence = sequence;

                /*
                 * Unknown event IDs are skipped.
                 */

                if (known != null) {
                    ReplayEvent event = new ReplayEvent(
                            known,
                            tick,
                            sequence,
                            entityId,
                            payload
                    );

                    ReplayEventRegistry.validate(event);

                    events.add(event);
                }
            }

            /*
             * Keyframes
             */

            count = ReplayDataIO.count(in, 100000);

            List<ReplayKeyframe> keyframes = new ArrayList<>();

            /*
             * Unknown events could make disk keyframe indices
             * impossible to trust.
             */

            boolean skipped = events.size() != streamEventCount;

            int previousTick = -1;

            for (int i = 0; i < count; i++) {
                int tick = in.readInt();
                int eventIndex = in.readInt();

                if (tick < previousTick || tick > metadata.durationTicks || eventIndex < 0 || eventIndex > streamEventCount) {
                    throw new IOException("Invalid keyframe index");
                }

                previousTick = tick;

                int size = ReplayDataIO.count(in, ReplayDataIO.MAX_ENTITIES);

                List<ReplayEntitySnapshot> frameEntities = new ArrayList<>(size);

                for (int j = 0; j < size; j++) {
                    frameEntities.add(ReplayCompactEntityIO.read(in));
                }

                size = ReplayDataIO.count(in, ReplayDataIO.MAX_BLOCKS);

                List<BlockState> frameBlocks = new ArrayList<>(size);

                for (int j = 0; j < size; j++) {
                    frameBlocks.add(ReplayDataIO.block(in));
                }

                if (!skipped) {
                    if (eventIndex > 0 && events.get(eventIndex - 1).tick > tick) {
                        throw new IOException("Keyframe includes future events");
                    }

                    if (eventIndex < events.size() && events.get(eventIndex).tick <= tick) {
                        throw new IOException("Incomplete keyframe");
                    }

                    keyframes.add(
                            new ReplayKeyframe(
                                    tick,
                                    eventIndex,
                                    frameEntities,
                                    frameBlocks
                            )
                    );
                }
            }

            if (in.read() != -1) {
                throw new IOException("Trailing replay data");
            }

            return new ReplayRecording(
                    metadata,
                    entities,
                    blocks,
                    events,
                    keyframes
            );
        } catch (RuntimeException e) {
            throw new IOException("Corrupt replay data", e);
        }
    }

    private static final class LimitedInputStream extends FilterInputStream {

        private long remaining;

        LimitedInputStream(InputStream in, long remaining) {
            super(in);
            this.remaining = remaining;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                throw new IOException("Replay exceeds decoded size limit");
            }

            int value = in.read();

            if (value >= 0) {
                remaining--;
            }

            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (remaining <= 0) {
                throw new IOException("Replay exceeds decoded size limit");
            }
            int read = in.read(
                    buffer,
                    offset,
                    (int) Math.min(length, remaining)
            );
            if (read > 0) {
                remaining -= read;
            }
            return read;
        }
    }
}
