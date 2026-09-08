package net.frozenorb.potpvp.replay.storage;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.*;
import java.util.stream.Collectors;
import net.frozenorb.potpvp.replay.codec.*;
import net.frozenorb.potpvp.replay.model.*;

/** All methods touching disk are called by the bounded IO worker, never the server tick. */
public final class FileReplayRepository implements ReplayRepository {
    private final Path directory;
    private final ReplayCodec codec;
    private final Logger logger;
    private final Map<String,ReplayMetadata> index=new ConcurrentHashMap<>();
    public FileReplayRepository(Path directory,ReplayCodec codec,Logger logger) throws IOException {
        Files.createDirectories(directory); this.directory=directory.toRealPath(); this.codec=codec; this.logger=logger;
    }
    public static String parseId(String value) {
        if (value == null || !value.matches("[0-9a-fA-F]{7}")) throw new IllegalArgumentException("Use a 7-character Match ID.");
        return value.toLowerCase(Locale.ROOT);
    }
    private Path path(String id) { return directory.resolve(parseId(id)+".replay"); }
    public void rebuildIndex(int retentionDays) throws IOException {
        long cutoff=System.currentTimeMillis()-Math.max(1,retentionDays)*86400000L;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.replay")) {
            for(Path p:files) {
                try {
                    if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) continue;
                    String name=p.getFileName().toString(); String stem=name.substring(0,name.length()-7);
                    ReplayMetadata m;
                    try(InputStream in=Files.newInputStream(p)) { m=codec.readMetadata(in); }
                    String id = parseId(m.matchId);
                    if (!stem.equals(id)) {
                        // The previous format used a random UUID filename and already stored the original Match ID.
                        if (!UUID.fromString(stem).toString().equalsIgnoreCase(stem)) throw new IOException("Invalid legacy filename");
                        Path migrated = path(id);
                        if (Files.exists(migrated)) throw new IOException("Match ID collision during migration: " + id);
                        Files.move(p, migrated, StandardCopyOption.ATOMIC_MOVE);
                    }
                    if(!m.replayId.equals(id)) throw new IOException("Replay file ID mismatch");
                    if(retentionDays > 0 && m.createdAt<cutoff) { delete(id); } else index.put(id,m);
                } catch(Exception e) { logger.log(Level.WARNING,"Cannot index replay "+p.getFileName(),e); }
            }
        }
    }
    @Override public void save(ReplayRecording recording) throws IOException {
        Path destination=path(recording.metadata.replayId);
        if (Files.exists(destination)) throw new IOException("Replay already exists for Match ID " + recording.metadata.replayId);
        Path temp=Files.createTempFile(directory,recording.metadata.replayId+".",".tmp");
        try {
            try(FileOutputStream file=new FileOutputStream(temp.toFile())) {
                codec.write(recording,file); file.getFD().sync();
            }
            Files.move(temp,destination,StandardCopyOption.ATOMIC_MOVE);
            index.put(recording.metadata.replayId,recording.metadata);
        } finally { Files.deleteIfExists(temp); }
    }
    @Override public ReplayRecording load(String id) throws IOException {
        Path p=path(id);
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) || Files.size(p)>ReplayCodecV3.MAX_DECODED_BYTES)
            throw new IOException("Replay missing or too large");
        try(InputStream in=Files.newInputStream(p)) {
            ReplayRecording recording=codec.read(in);
            if(!recording.metadata.replayId.equals(id)) throw new IOException("Replay ID mismatch");
            return recording;
        }
    }
    @Override public boolean exists(String id) { return index.containsKey(id); }
    public ReplayMetadata metadata(String id) { return index.get(id); }
    public List<ReplayMetadata> allMetadata() { return new ArrayList<>(index.values()); }
    @Override public void delete(String id) throws IOException { Files.deleteIfExists(path(id)); index.remove(id); }
    @Override public List<ReplayMetadata> findRecentForPlayer(UUID player,int limit) {
        return index.values().stream().filter(m->m.canView(player,false))
            .sorted(Comparator.comparingLong((ReplayMetadata m)->m.createdAt).reversed())
            .limit(Math.max(0,Math.min(limit,100))).collect(Collectors.toList());
    }
}
