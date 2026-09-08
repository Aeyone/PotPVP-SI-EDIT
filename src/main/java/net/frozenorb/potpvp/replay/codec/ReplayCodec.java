package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import net.frozenorb.potpvp.replay.model.*;

public interface ReplayCodec {
    void write(ReplayRecording recording,OutputStream out) throws IOException;
    ReplayRecording read(InputStream in) throws IOException;
    ReplayMetadata readMetadata(InputStream in) throws IOException;
}
