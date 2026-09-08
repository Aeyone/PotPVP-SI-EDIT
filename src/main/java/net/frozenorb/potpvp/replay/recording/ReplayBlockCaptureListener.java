package net.frozenorb.potpvp.replay.recording;

import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import org.bukkit.block.Block;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.player.*;

/** Capture original blocks before vanilla commits; coalesce final block states on the next server tick. */
public final class ReplayBlockCaptureListener implements Listener {
    private final ReplayRecordingManager recordings;
    private final Map<MatchReplayRecorder, Map<BlockPosition, Block>> pending = new HashMap<>();
    public ReplayBlockCaptureListener(ReplayRecordingManager recordings) { this.recordings = recordings; }
    private void change(Block block, org.bukkit.block.BlockState original) {
        MatchReplayRecorder r = recordings.at(block.getLocation());
        recordings.observe(r, recorder -> {
            BlockPosition p = new BlockPosition(block.getX(), block.getY(), block.getZ());
            recorder.original(new BlockState(p, original.getTypeId(), original.getRawData() & 15));
            pending.computeIfAbsent(recorder, ignored -> new LinkedHashMap<>()).put(p, block);
        });
    }
    private void change(Block block) { change(block, block.getState()); }
    public void flush() {
        Map<MatchReplayRecorder, Map<BlockPosition, Block>> batch = new HashMap<>(pending); pending.clear();
        for (Map.Entry<MatchReplayRecorder, Map<BlockPosition, Block>> entry : batch.entrySet())
            recordings.observe(entry.getKey(), r -> { for (Block b : entry.getValue().values()) r.block(BukkitReplayState.block(b)); });
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void place(BlockPlaceEvent e) { change(e.getBlock(), e.getBlockReplacedState()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void breaking(BlockBreakEvent e) { change(e.getBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void empty(PlayerBucketEmptyEvent e) { change(e.getBlockClicked().getRelative(e.getBlockFace())); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fill(PlayerBucketFillEvent e) { change(e.getBlockClicked()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void flow(BlockFromToEvent e) { change(e.getToBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void ignite(BlockIgniteEvent e) { change(e.getBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void burn(BlockBurnEvent e) { change(e.getBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fade(BlockFadeEvent e) { change(e.getBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void form(BlockFormEvent e) { change(e.getBlock()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void spread(BlockSpreadEvent e) { change(e.getBlock()); }
}
