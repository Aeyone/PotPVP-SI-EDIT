package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.event.*;

public final class ReplayCodecV3 implements ReplayCodec {
    public static final int MAGIC=0x52504C59, VERSION=3;
    public static final long MAX_DECODED_BYTES=256L*1024*1024;
    @Override public void write(ReplayRecording r,OutputStream output) throws IOException {
        GZIPOutputStream gzip=new GZIPOutputStream(output);
        DataOutputStream out=new DataOutputStream(gzip);
        out.writeInt(MAGIC); out.writeInt(VERSION); ReplayDataIO.metadata(out,r.metadata);
        out.writeInt(r.initialEntities.size()); for(ReplayEntitySnapshot e:r.initialEntities) ReplayDataIO.entity(out,e);
        out.writeInt(r.initialBlocks.size()); for(BlockState b:r.initialBlocks) ReplayDataIO.block(out,b);
        out.writeInt(r.events.size());
        for(ReplayEvent e:r.events) {
            out.writeInt(e.type.id); out.writeInt(e.tick); out.writeInt(e.sequence); out.writeInt(e.entityId); ReplayDataIO.blob(out,e.payload);
        }
        out.writeInt(r.keyframes.size());
        for(ReplayKeyframe k:r.keyframes) {
            out.writeInt(k.tick); out.writeInt(k.eventIndex);
            out.writeInt(k.entities.size()); for(ReplayEntitySnapshot e:k.entities) ReplayDataIO.entity(out,e);
            out.writeInt(k.blocks.size()); for(BlockState b:k.blocks) ReplayDataIO.block(out,b);
        }
        out.flush(); gzip.finish(); gzip.flush(); // caller owns stream and fsync
    }
    private DataInputStream input(InputStream input) throws IOException {
        DataInputStream in=new DataInputStream(new LimitedInputStream(new GZIPInputStream(input),MAX_DECODED_BYTES));
        if(in.readInt()!=MAGIC) throw new IOException("Unsupported replay format (legacy .ccr is not supported)");
        return in;
    }
    @Override public ReplayMetadata readMetadata(InputStream input) throws IOException {
        try(DataInputStream in=input(input)) { return readHeaderMetadata(in); }
        catch(RuntimeException e) { throw new IOException("Corrupt replay metadata",e); }
    }
    @Override public ReplayRecording read(InputStream input) throws IOException {
        try(DataInputStream in=input(input)) {
            ReplayMetadata m=readHeaderMetadata(in);
            int n=ReplayDataIO.count(in,ReplayDataIO.MAX_ENTITIES); List<ReplayEntitySnapshot> entities=new ArrayList<>(n);
            for(int i=0;i<n;i++) entities.add(ReplayDataIO.entity(in));
            n=ReplayDataIO.count(in,ReplayDataIO.MAX_BLOCKS); List<BlockState> blocks=new ArrayList<>(n);
            for(int i=0;i<n;i++) blocks.add(ReplayDataIO.block(in));
            n=ReplayDataIO.count(in,ReplayDataIO.MAX_EVENTS); List<ReplayEvent> events=new ArrayList<>(Math.min(n,10000));
            int lastTick=-1,lastSequence=-1,streamEventCount=n,eventsInTick=0;
            for(int i=0;i<n;i++) {
                int type=in.readInt(),tick=in.readInt(),sequence=in.readInt(),id=in.readInt();
                if(tick<0 || tick<lastTick || tick>m.durationTicks || sequence<0 || id<0 || (tick==lastTick && sequence<=lastSequence))
                    throw new IOException("Invalid event ordering");
                eventsInTick = tick == lastTick ? eventsInTick + 1 : 1;
                if (eventsInTick > 8192) throw new IOException("Too many replay events in one tick");
                lastTick=tick; lastSequence=sequence;
                Blob payload=ReplayDataIO.blob(in); ReplayEventType known=ReplayEventRegistry.find(type);
                if(known!=null) {
                    ReplayEvent e=new ReplayEvent(known,tick,sequence,id,payload); ReplayEventRegistry.validate(e); events.add(e);
                }
            }
            n=ReplayDataIO.count(in,100000); List<ReplayKeyframe> keyframes=new ArrayList<>();
            // Unknown events may change state and indices; ignore their optional keyframes.
            boolean skipped=events.size()!=streamEventCount;
            int previous=-1;
            for(int i=0;i<n;i++) {
                int tick=in.readInt(),index=in.readInt();
                if(tick<previous || tick>m.durationTicks || index<0 || index>streamEventCount) throw new IOException("Invalid keyframe index");
                previous=tick;
                int size=ReplayDataIO.count(in,ReplayDataIO.MAX_ENTITIES); List<ReplayEntitySnapshot> es=new ArrayList<>(size);
                for(int j=0;j<size;j++) es.add(ReplayDataIO.entity(in));
                size=ReplayDataIO.count(in,ReplayDataIO.MAX_BLOCKS); List<BlockState> bs=new ArrayList<>(size);
                for(int j=0;j<size;j++) bs.add(ReplayDataIO.block(in));
                if(!skipped) {
                    if(index>0 && events.get(index-1).tick>tick) throw new IOException("Keyframe includes future events");
                    if(index<events.size() && events.get(index).tick<=tick) throw new IOException("Incomplete keyframe");
                    keyframes.add(new ReplayKeyframe(tick,index,es,bs));
                }
            }
            if(in.read()!=-1) throw new IOException("Trailing replay data");
            return new ReplayRecording(m,entities,blocks,events,keyframes);
        } catch(RuntimeException e) { throw new IOException("Corrupt replay data",e); }
    }
    private ReplayMetadata readHeaderMetadata(DataInputStream in) throws IOException {
        int version = in.readInt();
        if (version != 2 && version != VERSION) throw new IOException("Unsupported replay version: " + version);
        return ReplayDataIO.metadata(in, version == 2);
    }
    private static final class LimitedInputStream extends FilterInputStream {
        private long remaining;
        LimitedInputStream(InputStream in,long remaining) { super(in); this.remaining=remaining; }
        @Override public int read() throws IOException {
            if(remaining<=0) throw new IOException("Replay exceeds decoded size limit");
            int v=in.read(); if(v>=0) remaining--; return v;
        }
        @Override public int read(byte[] b,int off,int len) throws IOException {
            if(remaining<=0) throw new IOException("Replay exceeds decoded size limit");
            int n=in.read(b,off,(int)Math.min(len,remaining)); if(n>0) remaining-=n; return n;
        }
    }
}
