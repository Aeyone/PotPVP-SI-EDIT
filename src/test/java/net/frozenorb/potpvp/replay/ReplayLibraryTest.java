package net.frozenorb.potpvp.replay;

import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;
import net.frozenorb.potpvp.replay.codec.ReplayCodecV3;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.storage.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ReplayLibraryTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private static final UUID A = new UUID(1, 1), B = new UUID(2, 2), C = new UUID(3, 3);
    private static String id(int i) { return String.format(Locale.ROOT, "%07x", i); }
    private static ReplayLibrary.Saved bookmark(int i) { return new ReplayLibrary.Saved(id(i), "Fight " + i, 276, 0); }
    private FileReplayRepository repository(Path path) throws Exception { return new FileReplayRepository(path, new ReplayCodecV3(), Logger.getAnonymousLogger()); }
    private static ReplayRecording recording(int index, UUID... players) {
        List<ReplayParticipant> participants = new ArrayList<>(); List<ReplayEntitySnapshot> entities = new ArrayList<>(); int logical = 0;
        for (UUID player : players) {
            int entity = ++logical;
            participants.add(new ReplayParticipant(entity, entity - 1, player, "Player" + entity, Collections.emptyList()));
            entities.add(new ReplayEntitySnapshot(entity, player, ReplayEntitySnapshot.Kind.PLAYER, 0, 0, ReplayCoreTest.position(1000), Velocity.ZERO,
                0, Vitals.DEFAULT, Inventory.EMPTY, Collections.emptyList(), Blob.EMPTY, Blob.EMPTY));
        }
        ReplayMetadata m = new ReplayMetadata(id(index), id(index), 5, index, 10, "arena", "version", "world", ReplayCoreTest.position(1000),
            ReplayCoreTest.position(1000), 100, 100, 100, "sword", "Sword", false, 0, "WIN", false, participants);
        return new ReplayRecording(m, entities, Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
    }
    @Test public void keepsNinetyRecentPlusPermanentBookmarksAcrossRestart() throws Exception {
        Path directory = temporary.newFolder().toPath(); FileReplayRepository repo = repository(directory); ReplayLibrary library = new ReplayLibrary(directory);
        for (int i = 0; i < 100; i++) repo.save(recording(i, A));
        library.save(A, bookmark(0), false); library.prune(repo);
        assertTrue(repo.exists(id(0))); assertFalse(repo.exists(id(9))); assertTrue(repo.exists(id(10)));
        assertEquals(91, repo.allMetadata().size());
        ReplayLibrary reopened = new ReplayLibrary(directory); assertEquals("Fight 0", reopened.saved(A).get(0).name);
        reopened.delete(A, id(0)); reopened.prune(repo); assertFalse(repo.exists(id(0))); assertEquals(90, repo.allMetadata().size());
    }
    @Test public void anotherParticipantsRecentOrSavedReferencePreventsDeletion() throws Exception {
        Path directory = temporary.newFolder().toPath(); FileReplayRepository repo = repository(directory); ReplayLibrary library = new ReplayLibrary(directory);
        repo.save(recording(0, A, B));
        for (int i = 1; i <= 90; i++) repo.save(recording(i, A, C));
        library.prune(repo); assertTrue(repo.exists(id(0))); // B still owns its recent reference
        library.save(A, bookmark(0), false);
        for (int i = 91; i <= 180; i++) repo.save(recording(i, B, C));
        library.prune(repo); assertTrue(repo.exists(id(0))); // A's permanent bookmark survives both recent windows
        library.delete(A, id(0)); library.prune(repo); assertFalse(repo.exists(id(0)));
    }
    @Test public void twentySevenLimitIsPerOwnerAndOperatorsCanSaveMore() throws Exception {
        ReplayLibrary library = new ReplayLibrary(temporary.newFolder().toPath());
        for (int i = 0; i < 27; i++) library.save(A, bookmark(i), false);
        try { library.save(A, bookmark(27), false); fail(); } catch (IllegalStateException expected) { }
        library.save(B, bookmark(27), false); assertEquals(1, library.saved(B).size());
        library.save(A, new ReplayLibrary.Saved(id(0), "Edited", 35, 14), false);
        assertEquals(27, library.saved(A).size()); assertEquals("Edited", library.saved(A).get(0).name);
        library.save(A, bookmark(27), true); assertEquals(28, library.saved(A).size());
    }
    @Test public void shortIdsRejectTraversalAndExistingFilesAreNeverOverwritten() throws Exception {
        assertEquals("abc1234", FileReplayRepository.parseId("ABC1234"));
        for (String bad : Arrays.asList("../abcd", "abcdef", "abcdefgh", "abc/123", UUID.randomUUID().toString())) {
            try { FileReplayRepository.parseId(bad); fail(); } catch (IllegalArgumentException expected) { }
        }
        FileReplayRepository repo = repository(temporary.newFolder().toPath()); repo.save(recording(1, A));
        try { repo.save(recording(1, B)); fail(); } catch (java.io.IOException expected) { }
        assertEquals(A, repo.load(id(1)).metadata.participants.get(0).uuid);
    }
}
