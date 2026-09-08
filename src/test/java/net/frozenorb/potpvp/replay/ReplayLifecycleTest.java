package net.frozenorb.potpvp.replay;

import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.frozenorb.potpvp.replay.codec.ReplayCodecV3;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.playback.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReplayLifecycleTest {
    @Test public void allDueEventsAreDeliveredOnceInSequenceAndFinishStopsDelivery() throws Exception {
        List<ReplayEvent> events = Arrays.asList(event(0, 0), event(1, 0), event(1, 1), event(2, 0), event(3, 0));
        ReplayClock clock = new ReplayClock(); clock.setSpeed(4);
        ReplayTimeline timeline = new ReplayTimeline(events, 3, clock);
        List<ReplayEvent> delivered = new ArrayList<>();
        timeline.dispatch(delivered::add); assertEquals(1, delivered.size());
        timeline.tick(delivered::add); assertEquals(events, delivered);
        assertEquals(ReplayClock.State.FINISHED, clock.getState());
        timeline.tick(delivered::add); assertEquals(5, delivered.size());
        timeline.restart(); timeline.dispatch(delivered::add); assertEquals(6, delivered.size());
    }
    @Test public void pauseResumeAndSpeedChangeTakeEffectOnTheNextTick() throws Exception {
        ReplayClock clock = new ReplayClock();
        ReplayTimeline timeline = new ReplayTimeline(Arrays.asList(event(1, 0), event(2, 0), event(3, 0)), 4, clock);
        AtomicInteger rendered = new AtomicInteger();
        clock.pause(); timeline.tick(e -> rendered.incrementAndGet()); assertEquals(0, rendered.get());
        clock.setSpeed(0.5); clock.resume(); timeline.tick(e -> rendered.incrementAndGet()); assertEquals(0, rendered.get());
        timeline.tick(e -> rendered.incrementAndGet()); assertEquals(1, rendered.get());
        clock.setSpeed(2); timeline.tick(e -> rendered.incrementAndGet()); assertEquals(3, rendered.get());
    }
    @Test public void cleanupAttemptsAllResourcesExactlyOnceEvenWhenOneFails() {
        ReplayCleanup cleanup = new ReplayCleanup(); AtomicInteger ghost = new AtomicInteger(), viewer = new AtomicInteger(), arena = new AtomicInteger();
        Runnable broken = () -> { ghost.incrementAndGet(); throw new IllegalStateException("send failed"); };
        try { cleanup.close(broken, viewer::incrementAndGet, arena::incrementAndGet); fail(); }
        catch (IllegalStateException expected) { assertEquals("send failed", expected.getMessage()); }
        cleanup.close(broken, viewer::incrementAndGet, arena::incrementAndGet);
        assertEquals(1, ghost.get()); assertEquals(1, viewer.get()); assertEquals(1, arena.get());
    }
    @Test public void independentTimelinesDoNotShareCursorOrPause() throws Exception {
        ReplayClock a = new ReplayClock(), b = new ReplayClock();
        ReplayTimeline one = new ReplayTimeline(Arrays.asList(event(1, 0)), 2, a), two = new ReplayTimeline(Arrays.asList(event(1, 0)), 2, b);
        a.pause(); one.tick(e -> fail()); two.tick(e -> {});
        assertEquals(0, one.eventIndex()); assertEquals(1, two.eventIndex());
    }
    @Test public void keyframesContainStateAtBoundaryWithCorrectNextEventIndex() throws Exception {
        BlockState original = new BlockState(new BlockPosition(1000, 80, 1200), 1, 0);
        List<ReplayEvent> events = Arrays.asList(
            new ReplayEvent(ReplayEventType.PLAYER_TELEPORT, 20, 0, 1, ReplayPayloads.position(ReplayCoreTest.position(1004))),
            new ReplayEvent(ReplayEventType.PLAYER_HEALTH, 39, 0, 1, ReplayPayloads.vitals(new Vitals(8, 20, 18, 3, 0, 0))),
            new ReplayEvent(ReplayEventType.BLOCK_CHANGE, 40, 0, 0, ReplayPayloads.block(new BlockState(original.position, 0, 0))),
            new ReplayEvent(ReplayEventType.PLAYER_POTION_REMOVE, 41, 0, 1, ReplayPayloads.number(1)));
        ReplayRecording recording = new ReplayRecording(ReplayCoreTest.metadata(100), Arrays.asList(ReplayCoreTest.player()), Arrays.asList(original), events, Collections.emptyList());
        ReplayRecording indexed = ReplayKeyframeIndex.build(recording, 40);
        ReplayKeyframe frame = indexed.keyframes.get(1);
        assertEquals(40, frame.tick); assertEquals(3, frame.eventIndex);
        assertEquals(1004, frame.entities.get(0).position.x, 0); assertEquals(8, frame.entities.get(0).vitals.health, 0);
        assertEquals(160, frame.entities.get(0).effects.get(0).duration); assertEquals(0, frame.blocks.get(0).type);
        assertTrue(indexed.keyframes.get(2).entities.get(0).effects.isEmpty());
        ReplayRecording decoded = new ReplayCodecV3().read(new ByteArrayInputStream(ReplayCoreTest.encode(indexed)));
        assertEquals(frame.eventIndex, decoded.keyframes.get(1).eventIndex);
    }
    @Test public void moveBeforeSpawnAndBlockWithoutBaselineAreRejectedBeforeViewerAdmission() throws Exception {
        for (ReplayEvent invalid : Arrays.asList(
            new ReplayEvent(ReplayEventType.PLAYER_MOVE, 1, 0, 55, ReplayPayloads.position(ReplayCoreTest.position(1005))),
            new ReplayEvent(ReplayEventType.BLOCK_CHANGE, 1, 0, 0, ReplayPayloads.block(new BlockState(new BlockPosition(1, 1, 1), 1, 0))))) {
            try { ReplayKeyframeIndex.validate(ReplayCoreTest.recording(Arrays.asList(invalid))); fail(); }
            catch (IOException expected) { }
        }
    }
    @Test public void zeroKeyframeIntervalFailsInsteadOfLoopingForever() throws Exception {
        try { ReplayKeyframeIndex.build(ReplayCoreTest.recording(Collections.emptyList()), 0); fail(); }
        catch (IllegalArgumentException expected) { }
    }
    @Test public void seekingBackwardsRebuildsBlocksHealthAndEffectsAndResumesPausedClock() throws Exception {
        BlockState original = new BlockState(new BlockPosition(1000, 80, 1200), 1, 0);
        List<ReplayEvent> events = Arrays.asList(
            new ReplayEvent(ReplayEventType.PLAYER_MOVE, 10, 0, 1, ReplayPayloads.position(ReplayCoreTest.position(1003))),
            new ReplayEvent(ReplayEventType.BLOCK_CHANGE, 30, 0, 0, ReplayPayloads.block(new BlockState(original.position, 0, 0))),
            new ReplayEvent(ReplayEventType.PLAYER_HEALTH, 60, 0, 1, ReplayPayloads.vitals(new Vitals(5, 20, 20, 4, 0, 0))));
        ReplayRecording recording = ReplayKeyframeIndex.build(new ReplayRecording(ReplayCoreTest.metadata(100), Arrays.asList(ReplayCoreTest.player()),
            Arrays.asList(original), events, Collections.emptyList()), 40);
        ReplayKeyframe later = ReplaySeek.stateAt(recording, 80), earlier = ReplaySeek.stateAt(recording, 20);
        assertEquals(5, later.entities.get(0).vitals.health, 0); assertEquals(0, later.blocks.get(0).type);
        assertEquals(20, earlier.entities.get(0).vitals.health, 0); assertEquals(1, earlier.blocks.get(0).type);
        assertEquals(180, earlier.entities.get(0).effects.get(0).duration);
        assertEquals(1, earlier.eventIndex); assertEquals(1003, earlier.entities.get(0).position.x, 0);
        ReplayClock clock = new ReplayClock(); clock.pause(); ReplayTimeline timeline = new ReplayTimeline(events, 100, clock);
        timeline.restore(earlier.eventIndex, earlier.tick); assertEquals(ReplayClock.State.PLAYING, clock.getState());
        List<ReplayEvent> rendered = new ArrayList<>(); for (int i = 0; i < 10; i++) timeline.tick(rendered::add);
        assertEquals(Collections.singletonList(events.get(1)), rendered);
        assertEquals(0, ReplaySeek.stateAt(recording, -100).tick); assertEquals(100, ReplaySeek.stateAt(recording, 1000).tick);
    }
    @Test public void deathDropsFollowTheirRecordedLifetimeAcrossRepeatedSeeks() throws Exception {
        ReplayEntitySnapshot drop = new ReplayEntitySnapshot(2, UUID.randomUUID(), ReplayEntitySnapshot.Kind.ITEM, 0, 1,
            ReplayCoreTest.position(1001), Velocity.ZERO, 0, Vitals.DEFAULT, Inventory.EMPTY, Collections.emptyList(), Blob.EMPTY, new Blob(new byte[]{1}));
        List<ReplayEvent> events = Arrays.asList(
            new ReplayEvent(ReplayEventType.PLAYER_DEATH, 20, 0, 1, Blob.EMPTY),
            new ReplayEvent(ReplayEventType.ITEM_SPAWN, 20, 1, 2, ReplayPayloads.entity(drop)),
            new ReplayEvent(ReplayEventType.LIGHTNING, 20, 2, 3, ReplayPayloads.position(drop.position)),
            new ReplayEvent(ReplayEventType.ITEM_PICKUP, 60, 0, 2, ReplayPayloads.number(1)),
            new ReplayEvent(ReplayEventType.ENTITY_DESTROY, 60, 1, 2, Blob.EMPTY));
        ReplayRecording recording = new ReplayCodecV3().read(new ByteArrayInputStream(ReplayCoreTest.encode(ReplayCoreTest.recording(events))));
        recording = ReplayKeyframeIndex.build(recording, 40);
        for (int repeat = 0; repeat < 3; repeat++) {
            ReplayKeyframe afterDeath = ReplaySeek.stateAt(recording, 40);
            assertEquals(2, afterDeath.entities.size()); // only the recorded item, never ghost equipment drops
            assertEquals(2, afterDeath.entities.get(1).entityId);
            assertEquals(drop.item, afterDeath.entities.get(1).item);
            assertEquals(0.0, afterDeath.entities.get(0).vitals.health, 0.0);
            assertEquals(1, ReplaySeek.stateAt(recording, 80).entities.size());
            ReplayKeyframe beforeDeath = ReplaySeek.stateAt(recording, 10);
            assertEquals(1, beforeDeath.entities.size());
            assertEquals(20.0, beforeDeath.entities.get(0).vitals.health, 0.0);
        }
        assertTrue(ReplayEventType.LIGHTNING.transientEffect());
    }
    private static ReplayEvent event(int tick, int sequence) { return new ReplayEvent(ReplayEventType.PLAYER_HURT, tick, sequence, 1, Blob.EMPTY); }
}
