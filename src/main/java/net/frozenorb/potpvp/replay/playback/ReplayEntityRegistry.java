package net.frozenorb.potpvp.replay.playback;

import java.util.*;
import java.util.function.IntSupplier;

/** Session-local mapping. Allocation comes from the server's own monotonic entity counter. */
public final class ReplayEntityRegistry {
    private final IntSupplier allocator;
    private final Map<Integer,Integer> ids=new LinkedHashMap<>();
    public ReplayEntityRegistry(IntSupplier allocator) { this.allocator=Objects.requireNonNull(allocator); }
    public int spawn(int logicalId) {
        if (logicalId<=0 || ids.containsKey(logicalId)) throw new IllegalStateException("Entity already spawned: "+logicalId);
        int id=allocator.getAsInt();
        if (id<0 || ids.containsValue(id)) throw new IllegalStateException("Invalid allocated entity ID");
        ids.put(logicalId,id); return id;
    }
    public int require(int logicalId) {
        Integer id=ids.get(logicalId);
        if (id==null) throw new IllegalStateException("Entity not spawned: "+logicalId);
        return id;
    }
    public boolean contains(int logicalId) { return ids.containsKey(logicalId); }
    public Integer remove(int logicalId) { return ids.remove(logicalId); }
    public Collection<Integer> values() { return new ArrayList<>(ids.values()); }
    public void clear() { ids.clear(); }
}
