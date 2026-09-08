package net.frozenorb.potpvp.replay.storage;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.frozenorb.potpvp.replay.model.*;

/** Per-owner bookmarks; shared replay files are deleted only after their last retention reference expires. */
public final class ReplayLibrary {
    public static final int RECENT_LIMIT = 90, SAVED_LIMIT = 27;
    public static final class Saved {
        public final String replayId;
        public final String name;
        public final int icon, data;
        public Saved(String replayId, String name, int icon, int data) {
            if (name == null || name.trim().isEmpty() || name.length() > 48 || icon < 1 || icon > 2267 || data < 0 || data > 32767) {
                throw new IllegalArgumentException("Invalid saved replay details");
            }
            this.replayId = FileReplayRepository.parseId(replayId);
            this.name = name;
            this.icon = icon;
            this.data = data;
        }
    }
    private final Path file;
    private final Map<UUID, LinkedHashMap<String, Saved>> owners = new HashMap<>();
    private volatile Map<UUID, List<Saved>> view = Collections.emptyMap();
    public ReplayLibrary(Path directory) throws IOException {
        Files.createDirectories(directory); file = directory.resolve("library.dat");
        if (Files.exists(file)) try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
            if (in.readInt() != 0x524C4231) throw new IOException("Invalid replay library header");
            int count = count(in);
            for (int i = 0; i < count; i++) {
                UUID owner = uuid(in); int n = count(in); LinkedHashMap<String, Saved> saved = new LinkedHashMap<>();
                for (int j = 0; j < n; j++) {
                    Saved entry = new Saved(in.readUTF(), in.readUTF(), in.readInt(), in.readInt()); saved.put(entry.replayId, entry);
                }
                owners.put(owner, saved);
            }
            if (in.read() != -1) throw new IOException("Trailing replay library data");
        } catch (RuntimeException ex) { throw new IOException("Invalid replay library", ex); }
        publish();
    }
    private static int count(DataInput in) throws IOException { int n = in.readInt(); if (n < 0 || n > 1000000) throw new IOException("Invalid library count"); return n; }
    private static UUID uuid(DataInput in) throws IOException { return new UUID(in.readLong(), in.readLong()); }
    private static void uuid(DataOutput out, UUID id) throws IOException { out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits()); }
    public List<Saved> saved(UUID owner) { return view.getOrDefault(owner, Collections.emptyList()); }
    public synchronized boolean has(UUID owner, String replay) { return owners.containsKey(owner) && owners.get(owner).containsKey(replay); }
    public synchronized void save(UUID owner, Saved entry, boolean unlimited) throws IOException {
        LinkedHashMap<String, Saved> entries = owners.computeIfAbsent(owner, k -> new LinkedHashMap<>());
        if (!entries.containsKey(entry.replayId) && entries.size() >= SAVED_LIMIT && !unlimited)
            throw new IllegalStateException("Your saved replay folder is full (27/27).");
        Saved previous = entries.put(entry.replayId, entry);
        try { persist(); } catch (IOException ex) { if (previous == null) entries.remove(entry.replayId); else entries.put(entry.replayId, previous); throw ex; }
    }
    public synchronized void delete(UUID owner, String replay) throws IOException {
        LinkedHashMap<String, Saved> entries = owners.get(owner); if (entries == null) return;
        Saved previous = entries.remove(replay);
        try { persist(); } catch (IOException ex) { if (previous != null) entries.put(replay, previous); throw ex; }
    }
    /** Called on the same IO executor as repository saves and bookmark mutations. */
    public synchronized void prune(FileReplayRepository repository) throws IOException {
        List<ReplayMetadata> all = repository.allMetadata();
        all.sort(Comparator.comparingLong((ReplayMetadata m) -> m.createdAt).reversed().thenComparing(m -> m.replayId));
        Map<UUID, Integer> counts = new HashMap<>(); Set<String> keep = new HashSet<>();
        for (Map<String, Saved> saved : owners.values()) keep.addAll(saved.keySet());
        for (ReplayMetadata replay : all) for (ReplayParticipant p : replay.participants) {
            if (has(p.uuid, replay.replayId)) continue;
            int count = counts.getOrDefault(p.uuid, 0);
            if (count < RECENT_LIMIT) { keep.add(replay.replayId); counts.put(p.uuid, count + 1); }
        }
        for (ReplayMetadata replay : all) if (!keep.contains(replay.replayId)) repository.delete(replay.replayId);
    }
    private void persist() throws IOException {
        Path temporary = Files.createTempFile(file.getParent(), "library-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(temporary.toFile())) {
                DataOutputStream out = new DataOutputStream(stream); out.writeInt(0x524C4231); out.writeInt(owners.size());
                for (Map.Entry<UUID, LinkedHashMap<String, Saved>> owner : owners.entrySet()) {
                    uuid(out, owner.getKey()); out.writeInt(owner.getValue().size());
                    for (Saved entry : owner.getValue().values()) { out.writeUTF(entry.replayId); out.writeUTF(entry.name); out.writeInt(entry.icon); out.writeInt(entry.data); }
                }
                out.flush(); stream.getFD().sync();
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            publish();
        } finally { Files.deleteIfExists(temporary); }
    }
    private void publish() {
        Map<UUID, List<Saved>> next = new HashMap<>();
        owners.forEach((owner, entries) -> next.put(owner, Collections.unmodifiableList(new ArrayList<>(entries.values()))));
        view = Collections.unmodifiableMap(next);
    }
}
