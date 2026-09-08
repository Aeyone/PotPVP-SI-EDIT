package net.frozenorb.potpvp.replay;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import java.util.zip.GZIPOutputStream;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import net.frozenorb.potpvp.replay.codec.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.playback.*;
import net.frozenorb.potpvp.replay.protocol.RelativeMovement;
import net.frozenorb.potpvp.replay.recording.ReplayRecordingBuilder;
import net.frozenorb.potpvp.replay.storage.*;

public class ReplayCoreTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();
    static final UUID ID=UUID.fromString("977eec52-4ed9-4258-a9db-a6eed68b317b");
    static Position position(double x) { return new Position(x,80,1200,90,15,true); }
    static ReplayEntitySnapshot player() {
        return new ReplayEntitySnapshot(1,ID,ReplayEntitySnapshot.Kind.PLAYER,0,0,position(1000),
            Velocity.ZERO,80,Vitals.DEFAULT,new Inventory(0,Arrays.asList(new Blob(new byte[]{1,2,3})),Collections.emptyList()),
            Arrays.asList(new Effect(1,1,200,false)),Blob.EMPTY,Blob.EMPTY);
    }
    static ReplayMetadata metadata(int ticks) {
        return new ReplayMetadata("977eec5","977eec5",5,System.currentTimeMillis(),ticks,"Arena","version","world",
            position(1000),position(1005),100,100,100,"NODEBUFF","NoDebuff",false,0,"WIN",false,
            Arrays.asList(new ReplayParticipant(1,0,ID,"Player",Arrays.asList(new Property("textures","texture","signature")))));
    }
    static ReplayRecording recording(List<ReplayEvent> events) {
        return new ReplayRecording(metadata(100),Arrays.asList(player()),Collections.emptyList(),events,Collections.emptyList());
    }
    static byte[] encode(ReplayRecording r) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream(); new ReplayCodecV3().write(r,out); return out.toByteArray();
    }
    static Blob sample(ReplayEventType t) {
        switch(t.schema) {
            case ENTITY: return ReplayPayloads.entity(player());
            case POSITION: return ReplayPayloads.position(position(1001));
            case NUMBER: return ReplayPayloads.number(1);
            case VELOCITY: return ReplayPayloads.velocity(new Velocity(1,0.4,0));
            case EQUIPMENT: return ReplayPayloads.equipment(0,new Blob(new byte[]{3}));
            case INVENTORY: return ReplayPayloads.inventory(player().inventory);
            case VITALS: return ReplayPayloads.vitals(Vitals.DEFAULT);
            case EFFECT: return ReplayPayloads.effect(new Effect(1,2,80,false));
            case BLOCK: return ReplayPayloads.block(new BlockState(new BlockPosition(1000,80,1200),1,0));
            case BREAK: return ReplayPayloads.breakProgress(new BlockPosition(1000,80,1200),5);
            case SOUND: return ReplayPayloads.sound(new ReplayPayloads.Sound("game.player.hurt",position(1000),1,1));
            case WORLD_EFFECT: return ReplayPayloads.worldEffect(new ReplayPayloads.WorldEffect(2002,new BlockPosition(1000,80,1200),16421,false));
            case PARTICLE: return ReplayPayloads.particle(new ReplayPayloads.Particle("crit",position(1000),0,0,0,1,10));
            default: return Blob.EMPTY;
        }
    }
    @Test public void everyRegisteredEventRoundTrips() throws Exception {
        List<ReplayEvent> events=new ArrayList<>(); int seq=0; Set<Integer> ids=new HashSet<>();
        for(ReplayEventType type:ReplayEventType.values()) {
            assertTrue(ids.add(type.id)); assertSame(type,ReplayEventRegistry.find(type.id));
            events.add(new ReplayEvent(type,1,seq++,1,sample(type)));
        }
        ReplayRecording result=new ReplayCodecV3().read(new ByteArrayInputStream(encode(recording(events))));
        assertEquals(events.size(),result.events.size());
        for(int i=0;i<events.size();i++) {
            assertEquals(events.get(i).type,result.events.get(i).type);
            assertEquals(events.get(i).payload,result.events.get(i).payload);
        }
        assertEquals("signature",result.metadata.participants.get(0).properties.get(0).signature);
        assertEquals(player().inventory,result.initialEntities.get(0).inventory);
    }
    @Test public void unknownEventIsSkippedByLength() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeInt(ReplayCodecV3.MAGIC); out.writeInt(ReplayCodecV3.VERSION); ReplayDataIO.metadata(out,metadata(10));
            out.writeInt(1); ReplayDataIO.entity(out,player()); out.writeInt(0); out.writeInt(2);
            out.writeInt(9999); out.writeInt(1); out.writeInt(0); out.writeInt(1); ReplayDataIO.blob(out,new Blob(new byte[]{5,6,7}));
            out.writeInt(ReplayEventType.PLAYER_HURT.id); out.writeInt(1); out.writeInt(1); out.writeInt(1); ReplayDataIO.blob(out,Blob.EMPTY);
            out.writeInt(0);
        }
        ReplayRecording result=new ReplayCodecV3().read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(1,result.events.size()); assertEquals(ReplayEventType.PLAYER_HURT,result.events.get(0).type);
    }
    @Test public void corruptAndTruncatedFilesFail() throws Exception {
        byte[] valid=encode(recording(Collections.emptyList()));
        for(byte[] broken:Arrays.asList(new byte[]{1,2,3},Arrays.copyOf(valid,valid.length-4))) {
            try { new ReplayCodecV3().read(new ByteArrayInputStream(broken)); fail("Accepted corrupt file"); }
            catch(IOException expected) { }
        }
    }
    @Test public void lengthsAreBoundedBeforeAllocation() throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(); new DataOutputStream(bytes).writeInt(Integer.MAX_VALUE);
        try { ReplayDataIO.blob(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))); fail(); }
        catch(IOException expected) { }
    }
    @Test public void clockPauseSpeedAndRestart() {
        ReplayClock c=new ReplayClock(); c.setSpeed(0.5); c.tick(); assertEquals(0.5,c.getPlayhead(),0);
        c.pause(); c.tick(); assertEquals(0.5,c.getPlayhead(),0); c.setSpeed(2); c.resume(); c.tick();
        assertEquals(2.5,c.getPlayhead(),0); c.finish(); c.tick(); assertEquals(2.5,c.getPlayhead(),0);
        c.restart(); assertEquals(0,c.getPlayhead(),0); c.stop(); c.tick(); assertEquals(0,c.getPlayhead(),0);
    }
    @Test public void invalidSpeedsAreRejected() {
        for(double value:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY,100000,0.3}) {
            try { new ReplayClock().setSpeed(value); fail("Accepted "+value); } catch(IllegalArgumentException expected) { }
        }
    }
    @Test public void sessionMappingsNeverShareIdsAndRequireSpawn() {
        AtomicInteger counter=new AtomicInteger(100);
        ReplayEntityRegistry a=new ReplayEntityRegistry(counter::getAndIncrement),b=new ReplayEntityRegistry(counter::getAndIncrement);
        assertNotEquals(a.spawn(1),b.spawn(1));
        int old=a.require(1); a.remove(1); assertNotEquals(old,a.spawn(1));
        a.clear(); assertEquals(101,b.require(1));
        try { a.require(1); fail(); } catch(IllegalStateException expected) { }
    }
    @Test public void movementRangeAndNegativeFloor() {
        assertTrue(RelativeMovement.fits(position(0),position(127.0/32)));
        assertTrue(RelativeMovement.fits(position(0),position(-4)));
        assertFalse(RelativeMovement.fits(position(0),position(4)));
        assertFalse(RelativeMovement.fits(position(0),position(-4.03125)));
        assertEquals(-1,RelativeMovement.fixed(-0.001));
        try { RelativeMovement.delta(0,100); fail(); } catch(IllegalArgumentException expected) { }
    }
    @Test public void recordingLimitTerminatesAdmission() {
        ReplayRecordingBuilder b=new ReplayRecordingBuilder(metadata(0),Arrays.asList(player()),1,100,10000);
        assertTrue(b.append(0,ReplayEventType.PLAYER_HURT,1,Blob.EMPTY));
        assertFalse(b.append(0,ReplayEventType.PLAYER_DEATH,1,Blob.EMPTY)); assertTrue(b.isTruncated());
        assertTrue(b.finish(10,-1,"LIMIT").metadata.truncated);
    }
    @Test public void perTickLimitProducesAFileTheReaderCanLoad() throws Exception {
        ReplayRecordingBuilder builder = new ReplayRecordingBuilder(metadata(0), Arrays.asList(player()), 10000, 100, 2000000);
        for (int i = 0; i < 8192; i++) assertTrue(builder.append(1, ReplayEventType.PLAYER_HURT, 1, Blob.EMPTY));
        assertFalse(builder.append(1, ReplayEventType.PLAYER_HURT, 1, Blob.EMPTY));
        ReplayRecording decoded = new ReplayCodecV3().read(new ByteArrayInputStream(encode(builder.finish(2, -1, "LIMIT"))));
        assertTrue(decoded.metadata.truncated); assertEquals(8192, decoded.events.size());
    }
    @Test public void repositoryRoundTripIndexAndDelete() throws Exception {
        Path dir=temp.newFolder().toPath();
        FileReplayRepository repo=new FileReplayRepository(dir,new ReplayCodecV3(),Logger.getAnonymousLogger());
        repo.save(recording(Collections.emptyList())); assertTrue(repo.exists("977eec5")); assertEquals("977eec5",repo.load("977eec5").metadata.replayId);
        assertEquals(1,repo.findRecentForPlayer(ID,10).size());
        assertTrue(repo.findRecentForPlayer(UUID.randomUUID(),10).isEmpty());
        FileReplayRepository reopened=new FileReplayRepository(dir,new ReplayCodecV3(),Logger.getAnonymousLogger());
        reopened.rebuildIndex(7); assertTrue(reopened.exists("977eec5"));
        repo.delete("977eec5"); assertFalse(repo.exists("977eec5")); assertFalse(Files.exists(dir.resolve("977eec5.replay")));
    }
    @Test public void traversalAndShortUuidRejected() {
        for(String id:Arrays.asList("../../secret","1-1-1-1-1","C:\\windows")) {
            try { FileReplayRepository.parseId(id); fail(); } catch(IllegalArgumentException expected) { }
        }
    }
    @Test public void immutableBlobAndInventory() {
        byte[] bytes={1}; Blob b=new Blob(bytes); bytes[0]=2; assertEquals(1,b.bytes()[0]); b.bytes()[0]=3; assertEquals(1,b.bytes()[0]);
        try { player().inventory.contents.clear(); fail(); } catch(UnsupportedOperationException expected) { }
    }
    @Test public void legacyUuidFileMigratesToItsOriginalShortMatchId() throws Exception {
        UUID oldFileId = UUID.randomUUID(); ByteArrayOutputStream metadata = new ByteArrayOutputStream();
        ReplayDataIO.metadata(new DataOutputStream(metadata), metadata(10));
        ByteArrayInputStream remaining = new ByteArrayInputStream(metadata.toByteArray());
        ReplayDataIO.string(new DataInputStream(remaining)); // replace V3 string ID with the legacy UUID field
        Path directory = temp.newFolder().toPath(); Path legacy = directory.resolve(oldFileId + ".replay");
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(legacy)))) {
            out.writeInt(ReplayCodecV3.MAGIC); out.writeInt(2); ReplayDataIO.uuid(out, oldFileId);
            byte[] rest = new byte[remaining.available()]; new DataInputStream(remaining).readFully(rest); out.write(rest);
            out.writeInt(1); ReplayDataIO.entity(out, player()); out.writeInt(0); out.writeInt(0); out.writeInt(0);
        }
        FileReplayRepository repository = new FileReplayRepository(directory, new ReplayCodecV3(), Logger.getAnonymousLogger());
        repository.rebuildIndex(0);
        assertFalse(Files.exists(legacy)); assertTrue(Files.exists(directory.resolve("977eec5.replay")));
        assertEquals("977eec5", repository.load("977eec5").metadata.replayId);
    }
}
