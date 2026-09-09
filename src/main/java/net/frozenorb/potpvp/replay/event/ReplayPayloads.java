package net.frozenorb.potpvp.replay.event;

import java.io.*;
import net.frozenorb.potpvp.replay.codec.ReplayDataIO;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

/** Stable replay domain payload schemas. The same readers validate files and feed playback. */
public final class ReplayPayloads {
    private ReplayPayloads() {}
    public interface Writer { void write(DataOutputStream out) throws IOException; }
    public interface Reader<T> { T read(DataInputStream in) throws IOException; }
    public static Blob encode(Writer writer) {
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            writer.write(new DataOutputStream(bytes));
            if(bytes.size()>ReplayDataIO.MAX_BLOB) throw new IllegalArgumentException("Replay payload exceeds limit");
            return new Blob(bytes.toByteArray());
        } catch(IOException e) { throw new IllegalArgumentException("Could not encode replay payload",e); }
    }
    public static <T> T decode(Blob b,Reader<T> reader) throws IOException {
        try {
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(b.bytes()));
            T value=reader.read(in); if(in.available()!=0) throw new IOException("Trailing payload bytes"); return value;
        } catch(IllegalArgumentException e) { throw new IOException("Invalid replay payload",e); }
    }
    public static Blob entity(ReplayEntitySnapshot v) { return encode(o->ReplayDataIO.entity(o,v)); }
    public static ReplayEntitySnapshot entity(Blob b) throws IOException { return decode(b,ReplayDataIO::entity); }
    public static Blob position(Position v) { return encode(o->ReplayDataIO.position(o,v)); }
    public static Position position(Blob b) throws IOException { return decode(b,ReplayDataIO::position); }
    public static Blob velocity(Velocity v) { return encode(o->ReplayDataIO.velocity(o,v)); }
    public static Velocity velocity(Blob b) throws IOException { return decode(b,ReplayDataIO::velocity); }
    public static Blob inventory(Inventory v) { return encode(o->ReplayDataIO.inventory(o,v)); }
    public static Inventory inventory(Blob b) throws IOException { return decode(b,ReplayDataIO::inventory); }
    public static Blob vitals(Vitals v) { return encode(o->ReplayDataIO.vitals(o,v)); }
    public static Vitals vitals(Blob b) throws IOException { return decode(b,ReplayDataIO::vitals); }
    public static Blob effect(Effect v) { return encode(o->ReplayDataIO.effect(o,v)); }
    public static Effect effect(Blob b) throws IOException { return decode(b,ReplayDataIO::effect); }
    public static Blob block(BlockState v) { return encode(o->ReplayDataIO.block(o,v)); }
    public static BlockState block(Blob b) throws IOException { return decode(b,ReplayDataIO::block); }
    public static Blob number(double v) { if(!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite value"); return encode(o->o.writeDouble(v)); }
    public static double number(Blob b) throws IOException {
        double v=decode(b,DataInputStream::readDouble);
        if(!Double.isFinite(v) || Math.abs(v)>Integer.MAX_VALUE) throw new IOException("Invalid numeric payload"); return v;
    }
    public static final class Equipment {
        public final int slot; public final Blob item;
        public Equipment(int slot,Blob item) {
            if(slot<0 || slot>4) throw new IllegalArgumentException("Invalid equipment slot");
            this.slot=slot; this.item=item;
        }
    }
    public static Blob equipment(int slot,Blob item) { return encode(o->{ o.writeInt(slot); ReplayDataIO.blob(o,item); }); }
    public static Equipment equipment(Blob b) throws IOException { return decode(b,i->new Equipment(i.readInt(),ReplayDataIO.blob(i))); }

    public static final class BreakProgress {
        public final BlockPosition position; public final int stage;
        public BreakProgress(BlockPosition position,int stage) {
            if (stage < -1 || stage > 255) throw new IllegalArgumentException("Invalid block break progress");
            this.position=position; this.stage=stage;
        }
    }
    public static Blob breakProgress(BlockPosition p,int stage) { return encode(o->{ ReplayDataIO.blockPosition(o,p); o.writeInt(stage); }); }
    public static BreakProgress breakProgress(Blob b) throws IOException { return decode(b,i->new BreakProgress(ReplayDataIO.blockPosition(i),i.readInt())); }

    public static final class Sound {
        public final String name;
        public final Position position;
        public final float volume, pitch;

        public Sound(String name, Position position, float volume, float pitch) {
            if (name == null
                    || name.length() > 256
                    || position == null
                    || !Float.isFinite(volume)
                    || !Float.isFinite(pitch)
                    || volume < 0.0F
                    || pitch < 0.0F) {
                throw new IllegalArgumentException(
                        "Invalid sound: name=" + name
                                + ", volume=" + volume
                                + ", pitch=" + pitch
                );
            }

            this.name = name;
            this.position = position;
            this.volume = volume;
            this.pitch = pitch;
        }
    }

    public static Blob sound(Sound v) { return encode(o->{ ReplayDataIO.string(o,v.name); ReplayDataIO.position(o,v.position); o.writeFloat(v.volume); o.writeFloat(v.pitch); }); }
    public static Sound sound(Blob b) throws IOException { return decode(b,i->new Sound(ReplayDataIO.string(i),ReplayDataIO.position(i),i.readFloat(),i.readFloat())); }

    public static final class WorldEffect {
        public final int id,data; public final BlockPosition position; public final boolean global;
        public WorldEffect(int id,BlockPosition position,int data,boolean global) { this.id=id; this.position=position; this.data=data; this.global=global; }
    }
    public static Blob worldEffect(WorldEffect v) { return encode(o->{ o.writeInt(v.id); ReplayDataIO.blockPosition(o,v.position); o.writeInt(v.data); o.writeBoolean(v.global); }); }
    public static WorldEffect worldEffect(Blob b) throws IOException { return decode(b,i->new WorldEffect(i.readInt(),ReplayDataIO.blockPosition(i),i.readInt(),i.readBoolean())); }

    public static final class Particle {
        public final String name; public final Position position; public final float dx,dy,dz,speed; public final int count;
        public Particle(String name,Position position,float dx,float dy,float dz,float speed,int count) {
            if(name.length()>256 || !Float.isFinite(dx) || !Float.isFinite(dy) || !Float.isFinite(dz)
                    || !Float.isFinite(speed) || count<0 || count>10000) throw new IllegalArgumentException("Invalid particle");
            this.name=name; this.position=position; this.dx=dx; this.dy=dy; this.dz=dz; this.speed=speed; this.count=count;
        }
    }
    public static Blob particle(Particle v) { return encode(o->{ ReplayDataIO.string(o,v.name); ReplayDataIO.position(o,v.position);
        o.writeFloat(v.dx); o.writeFloat(v.dy); o.writeFloat(v.dz); o.writeFloat(v.speed); o.writeInt(v.count); }); }
    public static Particle particle(Blob b) throws IOException { return decode(b,i->new Particle(ReplayDataIO.string(i),ReplayDataIO.position(i),i.readFloat(),i.readFloat(),i.readFloat(),i.readFloat(),i.readInt())); }
}
