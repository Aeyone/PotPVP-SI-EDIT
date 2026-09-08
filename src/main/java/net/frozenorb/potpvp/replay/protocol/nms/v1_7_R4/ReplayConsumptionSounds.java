package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import java.util.*;
import java.util.function.Consumer;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.ReplayData.Position;
import net.frozenorb.potpvp.replay.recording.*;
import net.minecraft.server.v1_7_R4.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.event.*;
import org.bukkit.event.world.*;
import org.bukkit.plugin.Plugin;

/** Observe the native sound before recipient filtering: drinking players do not receive their own packet. */
public final class ReplayConsumptionSounds implements Listener, AutoCloseable {
    private final ReplayRecordingManager recordings;
    private final Map<World, Observer> observers = new HashMap<>();
    private final java.lang.reflect.Field accesses = PacketFields.field(World.class, "u");

    public ReplayConsumptionSounds(Plugin plugin, ReplayRecordingManager recordings) {
        this.recordings = recordings;
        try { for (org.bukkit.World world : Bukkit.getWorlds()) attach(world); }
        catch (RuntimeException ex) { close(); throw ex; }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }
    private void attach(org.bukkit.World world) {
        World nativeWorld = ((CraftWorld) world).getHandle();
        if (observers.containsKey(nativeWorld)) return;
        Observer observer = new Observer(sound -> {
            if (!Bukkit.isPrimaryThread()) return;
            MatchReplayRecorder recorder = recordings.at(new Location(world, sound.position.x, sound.position.y, sound.position.z));
            recordings.observe(recorder, r -> r.event(ReplayEventType.SOUND, 0, ReplayPayloads.sound(sound)));
        });
        nativeWorld.addIWorldAccess(observer); observers.put(nativeWorld, observer);
    }
    @EventHandler public void load(WorldLoadEvent event) { attach(event.getWorld()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void unload(WorldUnloadEvent event) { detach(((CraftWorld) event.getWorld()).getHandle()); }
    private void detach(World world) {
        Observer observer = observers.remove(world);
        if (observer == null) return;
        try { ((List<?>) accesses.get(world)).remove(observer); }
        catch (IllegalAccessException ex) { throw new IllegalStateException("Cannot detach replay sound observer", ex); }
    }
    @Override public void close() {
        HandlerList.unregisterAll(this);
        for (World world : new ArrayList<>(observers.keySet())) detach(world);
    }
    public static boolean captures(String name) { return "random.drink".equals(name) || "random.eat".equals(name); }

    /** Exact IWorldAccess signatures verified against lib/server.jar; never changes the live sound. */
    public static final class Observer implements IWorldAccess {
        private final Consumer<ReplayPayloads.Sound> sink;
        public Observer(Consumer<ReplayPayloads.Sound> sink) { this.sink = sink; }
        @Override public void a(String name, double x, double y, double z, float volume, float pitch) {
            if (captures(name)) sink.accept(new ReplayPayloads.Sound(name, new Position(x, y, z, 0, 0, false), volume, pitch));
        }
        @Override public void a(EntityHuman source, String name, double x, double y, double z, float volume, float pitch) { a(name, x, y, z, volume, pitch); }
        @Override public void a(int x, int y, int z) { }
        @Override public void b(int x, int y, int z) { }
        @Override public void a(int a, int b, int c, int d, int e, int f) { }
        @Override public void a(String name, double x, double y, double z, double dx, double dy, double dz) { }
        @Override public void a(Entity entity) { }
        @Override public void b(Entity entity) { }
        @Override public void a(String name, int x, int y, int z) { }
        @Override public void a(int a, int b, int c, int d, int e) { }
        @Override public void a(EntityHuman source, int a, int b, int c, int d, int e) { }
        @Override public void b(int a, int b, int c, int d, int e) { }
        @Override public void b() { }
    }
}
