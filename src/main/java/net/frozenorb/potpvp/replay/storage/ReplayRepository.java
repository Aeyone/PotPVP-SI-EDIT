package net.frozenorb.potpvp.replay.storage;

import java.io.IOException;
import java.util.*;
import net.frozenorb.potpvp.replay.model.*;

public interface ReplayRepository {
    void save(ReplayRecording recording) throws IOException;
    ReplayRecording load(String id) throws IOException;
    boolean exists(String id);
    void delete(String id) throws IOException;
    List<ReplayMetadata> findRecentForPlayer(UUID player,int limit);
}
