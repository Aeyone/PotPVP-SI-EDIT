package net.frozenorb.potpvp.replay.playback;

import java.util.*;
import net.frozenorb.potpvp.replay.integration.ReplayArenaLease;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import net.frozenorb.potpvp.replay.recording.BukkitReplayState;
import org.bukkit.entity.Player;

public final class BlockReplayState {
    private final Map<BlockPosition, BlockState> blocks = new LinkedHashMap<>();
    private final Set<BlockPosition> touched = new HashSet<>();
    private final Set<BlockPosition> pending = new LinkedHashSet<>();
    private final Map<BlockPosition, org.bukkit.block.Block> corrections = new LinkedHashMap<>();
    private final ReplayArenaLease arena;
    private final ReplayProtocolAdapter protocol;
    private final Player viewer;

    public BlockReplayState(ReplayArenaLease arena, ReplayProtocolAdapter protocol, Player viewer) {
        this.arena = arena; this.protocol = protocol; this.viewer = viewer;
    }
    public void reset(Collection<BlockState> initial) {
        blocks.clear(); pending.clear();
        for (BlockState block : initial) { blocks.put(block.position, block); touched.add(block.position); pending.add(block.position); }
    }
    public void put(BlockState block) { blocks.put(block.position, block); touched.add(block.position); protocol.block(viewer, arena.translate(block)); }
    public void resend() { pending.addAll(blocks.keySet()); }
    public void correct(org.bukkit.block.Block block) {
        if (block.getY() >= 0 && block.getY() < 256 && corrections.size() < 256)
            corrections.put(new BlockPosition(block.getX(), block.getY(), block.getZ()), block);
    }
    public boolean flushBatch() {
        // Run after cancelled Bukkit events have rolled back temporary placements. Real block
        // correction packets are filtered during replay, so send the current replay state ourselves.
        if (!corrections.isEmpty()) {
            Position offset = arena.translate(new Position(0, 0, 0, 0, 0, false));
            for (Map.Entry<BlockPosition, org.bukkit.block.Block> correction : corrections.entrySet()) {
                BlockPosition p = correction.getKey();
                int recordedY = p.y - (int) offset.y;
                BlockState state = recordedY < 0 || recordedY > 255 ? null
                    : blocks.get(new BlockPosition(p.x - (int) offset.x, recordedY, p.z - (int) offset.z));
                protocol.block(viewer, state == null ? BukkitReplayState.block(correction.getValue()) : arena.translate(state));
            }
            corrections.clear();
        }
        Iterator<BlockPosition> iterator = pending.iterator(); int budget = 512;
        while (iterator.hasNext() && budget-- > 0) {
            BlockPosition p = iterator.next(); iterator.remove(); protocol.block(viewer, arena.translate(blocks.get(p)));
        }
        return pending.isEmpty();
    }
    public void restoreWorld() {
        for (BlockPosition original : touched) {
            BlockPosition p = arena.translate(original);
            if (arena.world().isChunkLoaded(p.x >> 4, p.z >> 4))
                protocol.block(viewer, BukkitReplayState.block(arena.world().getBlockAt(p.x, p.y, p.z)));
        }
        blocks.clear(); touched.clear(); pending.clear(); corrections.clear();
    }
}
