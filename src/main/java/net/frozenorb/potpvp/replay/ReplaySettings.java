package net.frozenorb.potpvp.replay;

import java.nio.file.Path;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Product settings. Remaining constants are heap/decoder safeguards, not duration or age policies. */
public final class ReplaySettings {
    public final boolean enabled, ranked = true, unranked = true;
    public final int retentionDays = 0, maxTicks = Integer.MAX_VALUE, maxEvents = Integer.MAX_VALUE;
    public final int maxRecordings = Integer.MAX_VALUE, maxSessions = Integer.MAX_VALUE, pendingWrites = 72;
    public final int compressionLevel;
    public final boolean compactPositions, compactVelocities;
    public final long maxBytes = 128L * 1024 * 1024;
    public final long totalBytes = Math.max(128L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 4);
    public final Path storage;
    public ReplaySettings(JavaPlugin plugin) {
        FileConfiguration c = plugin.getConfig();
        enabled = c.getBoolean("replay.enabled", true);
        compressionLevel = c.getInt("replay.compression-level", 6);
        compactPositions = c.getBoolean("replay.compact-positions", true);
        compactVelocities = c.getBoolean("replay.compact-velocities", true);
        if (compressionLevel < 1 || compressionLevel > 9) throw new IllegalArgumentException("replay.compression-level must be 1-9");
        c.set("replay.compression-level", compressionLevel);
        c.set("replay.compact-positions", compactPositions);
        c.set("replay.compact-velocities", compactVelocities);
        Path data = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        storage = data.resolve(c.getString("replay.storage", "replays")).normalize();
        if (!storage.startsWith(data) || storage.equals(data)) throw new IllegalArgumentException("replay.storage must be inside the plugin data folder");
        for (String key : new String[]{"retention-days", "max-duration", "record-ranked", "record-unranked", "max-events", "max-recording-mb", "max-total-recording-mb", "max-recordings", "max-sessions", "max-pending-io", "keyframe-ticks"})
            c.set("replay." + key, null);
        plugin.saveConfig();
    }
}
