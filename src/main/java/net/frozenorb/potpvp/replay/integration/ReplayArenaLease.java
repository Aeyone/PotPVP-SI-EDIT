package net.frozenorb.potpvp.replay.integration;

import java.io.File;
import net.frozenorb.potpvp.arena.*;
import net.frozenorb.potpvp.replay.model.ReplayMetadata;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.qlib.cuboid.Cuboid;
import org.bukkit.Location;
import org.bukkit.World;

/** Exclusive existing arena allocation. Playback never changes its server blocks. */
public final class ReplayArenaLease implements AutoCloseable {
    private final ArenaHandler handler;
    private final Arena arena;
    private final int dx, dy, dz;
    private boolean closed;

    public static String version(ArenaHandler handler, Arena arena) {
        ArenaSchematic schematic = handler.getSchematic(arena.getSchematic());
        if (schematic == null) throw new IllegalArgumentException("Arena template is unavailable");
        File file = schematic.getSchematicFile();
        if (!file.isFile()) throw new IllegalArgumentException("Arena schematic file is unavailable");
        Cuboid b = arena.getBounds();
        return "template-v1:" + file.length() + ":" + file.lastModified() + ":" + (b.getUpperX() - b.getLowerX())
            + ":" + (b.getUpperY() - b.getLowerY()) + ":" + (b.getUpperZ() - b.getLowerZ());
    }

    public ReplayArenaLease(ArenaHandler handler, ReplayMetadata metadata) {
        this.handler = handler;
        arena = handler.allocateUnusedArena(s -> s.getName().equals(metadata.arenaId))
            .orElseThrow(() -> new IllegalStateException("No replay arena is available. Please try again shortly."));
        try {
            if (!version(handler, arena).equals(metadata.arenaVersion)) throw new IllegalStateException("The arena template has changed. This replay cannot be played.");
            Cuboid b = arena.getBounds();
            dx = b.getLowerX() - (int) metadata.origin.x;
            dy = b.getLowerY() - (int) metadata.origin.y;
            dz = b.getLowerZ() - (int) metadata.origin.z;
        } catch (RuntimeException ex) { handler.releaseArena(arena); throw ex; }
    }

    public World world() { return handler.getArenaWorld(); }
    public Arena arena() { return arena; }
    public Position translate(Position position) { return position.translate(dx, dy, dz); }
    public BlockPosition translate(BlockPosition p) { return new BlockPosition(p.x + dx, p.y + dy, p.z + dz); }
    public BlockState translate(BlockState state) { return new BlockState(translate(state.position), state.type, state.data); }
    public Location location(Position p) { Position at = translate(p); return new Location(world(), at.x, at.y, at.z, at.yaw, at.pitch); }
    public boolean contains(Location p) {
        Cuboid b = arena.getBounds();
        return p.getWorld().equals(world()) && p.getX() >= b.getLowerX() - 8 && p.getX() <= b.getUpperX() + 8
            && p.getZ() >= b.getLowerZ() - 8 && p.getZ() <= b.getUpperZ() + 8
            && p.getY() >= Math.max(1, b.getLowerY() - 8) && p.getY() <= Math.min(255, b.getUpperY() + 32);
    }
    @Override public void close() { if (!closed) { closed = true; handler.releaseArena(arena); } }
}
