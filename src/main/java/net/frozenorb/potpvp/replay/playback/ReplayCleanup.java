package net.frozenorb.potpvp.replay.playback;

/** Attempts every teardown step once and preserves all failures for the plugin logger. */
public final class ReplayCleanup {
    private boolean closed;
    public void close(Runnable... steps) {
        if (closed) return;
        closed = true;
        RuntimeException failure = null;
        for (Runnable step : steps) {
            try { step.run(); }
            catch (RuntimeException ex) { if (failure == null) failure = ex; else failure.addSuppressed(ex); }
        }
        if (failure != null) throw failure;
    }
}
