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
    public boolean flushBatch() {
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
        blocks.clear(); touched.clear(); pending.clear();
    }
}
