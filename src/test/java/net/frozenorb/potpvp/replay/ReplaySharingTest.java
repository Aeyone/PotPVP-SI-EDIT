package net.frozenorb.potpvp.replay;

import java.lang.reflect.*;
import java.util.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.playback.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReplaySharingTest {
    @SuppressWarnings("unchecked")
    private <K, V> Map<K, V> map(Object object, String name) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); return (Map<K, V>) field.get(object);
    }
    @Test public void sharedViewersAreScheduledAndCountedOnceAndOtherReplaysStayIsolated() throws Exception {
        ReplayRecording recording = ReplayCoreTest.recording(Collections.emptyList());
        UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();
        ReplaySession shared = new ReplaySession(a, recording, null, null), other = new ReplaySession(c, recording, null, null);
        ReplayPlaybackManager manager = new ReplayPlaybackManager(null, null, 100, Long.MAX_VALUE);
        Map<UUID, ReplaySession> sessions = map(manager, "sessions"); sessions.put(a, shared); sessions.put(b, shared); sessions.put(c, other);
        Map<Integer, ReplaySession> entities = map(manager, "viewerEntities"); entities.put(10, shared); entities.put(20, other);
        assertEquals(2, manager.sessions().size()); assertEquals(recording.estimatedBytes * 2, manager.retainedBytes());
        assertSame(manager.session(a), manager.session(b)); assertNotSame(manager.session(a), manager.session(c));
        assertTrue(manager.peerEntity(b, 10)); assertFalse(manager.peerEntity(b, 20)); assertFalse(manager.peerEntity(c, 10));
        manager.session(b).clock().pause(); assertEquals(ReplayClock.State.PAUSED, manager.session(a).clock().getState());
        manager.session(b).clock().setSpeed(2); assertEquals(2, manager.session(a).clock().getSpeed(), 0);
        assertEquals(1, manager.session(c).clock().getSpeed(), 0);
        sessions.remove(b);
        assertSame(shared, manager.session(a)); assertEquals(2, manager.sessions().size());
        assertEquals(a, shared.owner());
    }

    @Test public void guestsControlSharedPlaybackWithoutChangingTheHost() throws Exception {
        UUID host = UUID.randomUUID(), guest = UUID.randomUUID();
        ReplaySession session = new ReplaySession(host, ReplayCoreTest.recording(Collections.emptyList()), null, null);
        ReplayPlaybackManager manager = new ReplayPlaybackManager(null, null, 100, Long.MAX_VALUE);
        Map<UUID, ReplaySession> sessions = map(manager, "sessions");
        sessions.put(host, session); sessions.put(guest, session);
        assertTrue(session.isOwner(host)); assertFalse(session.isOwner(guest));
        manager.session(guest).pause();
        assertEquals(ReplayClock.State.PAUSED, manager.session(host).clock().getState());
        manager.session(guest).speed(2);
        assertEquals(2, manager.session(host).clock().getSpeed(), 0);
        manager.session(guest).resume();
        assertEquals(ReplayClock.State.PLAYING, manager.session(host).clock().getState());
        session.clock().tick(); assertTrue(session.clock().getPlayhead() > 0);
        manager.session(guest).restart();
        assertEquals(0, manager.session(host).clock().getPlayhead(), 0);
        assertEquals(host, session.owner());
    }

    @Test public void stoppingSessionIsTerminalAndDoesNotAffectAnotherSession() {
        UUID host = UUID.randomUUID();
        ReplayRecording recording = ReplayCoreTest.recording(Collections.emptyList());
        ReplaySession session = new ReplaySession(host, recording, null, null);
        ReplaySession other = new ReplaySession(UUID.randomUUID(), recording, null, null);
        session.clock().beginSeek();
        assertTrue(session.beginStop()); assertFalse(session.beginStop());
        assertTrue(session.isClosed()); assertEquals(ReplayClock.State.STOPPED, session.clock().getState());
        try { session.resume(); fail("Stopped playback cannot resume"); }
        catch (IllegalStateException expected) { assertEquals("This replay has ended.", expected.getMessage()); }
        assertFalse(other.isClosed()); assertEquals(ReplayClock.State.PLAYING, other.clock().getState());
    }
    @Test public void joiningSnapshotPreservesPausedProgressAndDoesNotReplayEarlierTransientEffects() throws Exception {
        List<ReplayEvent> events = Arrays.asList(
            new ReplayEvent(ReplayEventType.PLAYER_MOVE, 1, 0, 1, ReplayPayloads.position(ReplayCoreTest.position(1004))),
            new ReplayEvent(ReplayEventType.PLAYER_ANIMATION, 1, 1, 1, ReplayPayloads.number(0)),
            new ReplayEvent(ReplayEventType.PLAYER_MOVE, 2, 0, 1, ReplayPayloads.position(ReplayCoreTest.position(1008))));
        ReplayRecording recording = ReplayCoreTest.recording(events);
        ReplayStateReducer state = new ReplayStateReducer(recording); ReplayClock clock = new ReplayClock();
        ReplayTimeline timeline = new ReplayTimeline(events, 5, clock);
        List<ReplayEvent> early = new ArrayList<>(), joining = new ArrayList<>();
        timeline.tick(e -> { state.apply(e); early.add(e); }); clock.pause();
        ReplayKeyframe snapshot = state.snapshot((int) clock.getPlayhead(), timeline.eventIndex());
        assertEquals(1004, snapshot.entities.get(0).position.x, 0); assertEquals(2, snapshot.eventIndex);
        assertEquals(ReplayClock.State.PAUSED, clock.getState());
        timeline.tick(e -> fail("Joining must not resume the paused clock"));
        clock.resume(); timeline.tick(e -> { state.apply(e); early.add(e); joining.add(e); });
        assertEquals(3, early.size()); assertEquals(Collections.singletonList(events.get(2)), joining);
        assertEquals(2, clock.getPlayhead(), 0);
    }
}
