package net.frozenorb.potpvp.replay;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import net.frozenorb.potpvp.replay.playback.ReplayPlaybackManager;
import net.frozenorb.potpvp.replay.playback.ReplaySession;

/** Main-thread invitations, bound to the sender's exact playback session. */
public final class ReplayInviteHandler {
    private final ReplayPlaybackManager playback;
    private final LongSupplier clock;
    private final Map<UUID, Invite> invites = new HashMap<>();

    private static final class Invite {
        final UUID sender, session;
        final long expires;

        Invite(UUID sender, UUID session, long now) {
            this.sender = sender;
            this.session = session;
            this.expires = now + TimeUnit.SECONDS.toNanos(60);
        }
    }

    public ReplayInviteHandler(ReplayPlaybackManager playback) {
        this(playback, System::nanoTime);
    }

    ReplayInviteHandler(ReplayPlaybackManager playback, LongSupplier clock) {
        this.playback = playback;
        this.clock = clock;
    }

    public void invite(UUID sender, UUID target) {
        if (sender.equals(target)) throw new IllegalArgumentException("You cannot invite yourself.");
        ReplaySession session = playback.session(sender);
        if (session == null || session.isClosed()) throw new IllegalStateException("You must be watching a replay to invite someone.");
        if (playback.session(target) == session) throw new IllegalStateException("That player is already watching this replay.");
        if (playback.busy(target)) throw new IllegalStateException("That player is already watching or loading a replay.");
        prune();
        Invite previous = invites.get(target);
        if (previous != null && previous.sender.equals(sender)) throw new IllegalStateException("That player already has a pending replay invite from you.");
        invites.put(target, new Invite(sender, session.sessionId(), clock.getAsLong()));
    }

    public ReplaySession invitedSession(UUID target, UUID sender) {
        prune();
        Invite invite = invites.get(target);
        if (invite == null || !invite.sender.equals(sender)) throw new IllegalStateException("You do not have an active replay invite from that player.");
        return playback.session(sender);
    }

    public void remove(UUID player) {
        invites.remove(player);
        invites.values().removeIf(invite -> invite.sender.equals(player));
    }

    public void prune() {
        long now = clock.getAsLong();
        invites.values().removeIf(invite -> {
            ReplaySession session = playback.session(invite.sender);
            return now - invite.expires >= 0 || session == null || session.isClosed() || !session.sessionId().equals(invite.session);
        });
    }

    public void clear() { invites.clear(); }
}
