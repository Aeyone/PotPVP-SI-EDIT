package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.frozenorb.potpvp.replay.model.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

public final class ReplayDataIO {
    public static final int MAX_BLOB=1048576, MAX_ENTITIES=8192, MAX_BLOCKS=131072, MAX_EVENTS=Integer.MAX_VALUE;
    private ReplayDataIO() {}
    public static int count(DataInput in,int max) throws IOException {
        int n=in.readInt(); if(n<0 || n>max) throw new IOException("Invalid count/length: "+n); return n;
    }
    public static void varInt(DataOutput out,int value) throws IOException {
        if(value<0) throw new IOException("Negative VarInt");
        while((value & ~0x7F)!=0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }
    public static int varInt(DataInput in,int max) throws IOException {
        return (int) unsignedVarInt(in, max);
    }
    private static long unsignedVarInt(DataInput in,long max) throws IOException {
        long result=0L;
        for(int shift=0;shift<=28;shift+=7) {
            int value=in.readUnsignedByte();
            result|=(long)(value & 0x7F)<<shift;
            if((value & 0x80)==0) {
                if(result>max) throw new IOException("Invalid VarInt: "+result);
                return result;
            }
        }
        throw new IOException("VarInt too long");
    }
    public static void signedVarInt(DataOutput out,int value) throws IOException {
        long raw=((long)value << 1) ^ (value >> 31);
        while ((raw & ~0x7FL)!=0) {
            out.writeByte((int)(raw & 0x7F) | 0x80);
            raw >>>= 7;
        }
        out.writeByte((int)raw);
    }
    public static int signedVarInt(DataInput in) throws IOException {
        int raw=(int)unsignedVarInt(in,0xffffffffL);
        return (raw >>> 1) ^ -(raw & 1);
    }
    public static void compactBlob(DataOutput out,Blob value) throws IOException {
        if(value.size()>MAX_BLOB) throw new IOException("Payload too large");
        varInt(out,value.size());
        out.write(value.bytes());
    }
    public static Blob compactBlob(DataInput in) throws IOException {
        byte[] b=new byte[varInt(in,MAX_BLOB)];
        in.readFully(b);
        return new Blob(b);
    }
    public static void string(DataOutput out,String s) throws IOException {
        byte[] b=s.getBytes(StandardCharsets.UTF_8);
        if(b.length>65536) throw new IOException("String too long");
        out.writeInt(b.length); out.write(b);
    }
    public static String string(DataInput in) throws IOException {
        byte[] b=new byte[count(in,65536)]; in.readFully(b); return new String(b,StandardCharsets.UTF_8);
    }
    public static void uuid(DataOutput out,UUID id) throws IOException { out.writeLong(id.getMostSignificantBits()); out.writeLong(id.getLeastSignificantBits()); }
    public static UUID uuid(DataInput in) throws IOException { return new UUID(in.readLong(),in.readLong()); }
    public static void blob(DataOutput out,Blob value) throws IOException {
        if(value.size()>MAX_BLOB) throw new IOException("Payload too large");
        out.writeInt(value.size()); out.write(value.bytes());
    }
    public static Blob blob(DataInput in) throws IOException {
        byte[] b=new byte[count(in,MAX_BLOB)]; in.readFully(b); return new Blob(b);
    }
    public static void position(DataOutput out,Position p) throws IOException {
        out.writeDouble(p.x); out.writeDouble(p.y); out.writeDouble(p.z); out.writeFloat(p.yaw); out.writeFloat(p.pitch); out.writeBoolean(p.onGround);
    }
    public static Position position(DataInput in) throws IOException { return new Position(in.readDouble(),in.readDouble(),in.readDouble(),in.readFloat(),in.readFloat(),in.readBoolean()); }
    public static void velocity(DataOutput out,Velocity v) throws IOException { out.writeDouble(v.x); out.writeDouble(v.y); out.writeDouble(v.z); }
    public static Velocity velocity(DataInput in) throws IOException { return new Velocity(in.readDouble(),in.readDouble(),in.readDouble()); }
    public static void vitals(DataOutput out,Vitals v) throws IOException {
        out.writeDouble(v.health); out.writeDouble(v.maxHealth); out.writeInt(v.food); out.writeFloat(v.saturation); out.writeInt(v.fireTicks); out.writeInt(v.flags);
    }
    public static Vitals vitals(DataInput in) throws IOException { return new Vitals(in.readDouble(),in.readDouble(),in.readInt(),in.readFloat(),in.readInt(),in.readInt()); }
    public static void inventory(DataOutput out,Inventory i) throws IOException {
        out.writeInt(i.heldSlot); out.writeInt(i.contents.size()); for(Blob b:i.contents) blob(out,b);
        out.writeInt(i.armor.size()); for(Blob b:i.armor) blob(out,b);
    }
    public static Inventory inventory(DataInput in) throws IOException {
        int slot=in.readInt(),n=count(in,54); List<Blob> contents=new ArrayList<>(n),armor=new ArrayList<>(4);
        for(int j=0;j<n;j++) contents.add(blob(in));
        n=count(in,4); for(int j=0;j<n;j++) armor.add(blob(in));
        return new Inventory(slot,contents,armor);
    }
    public static void effect(DataOutput out,Effect e) throws IOException { out.writeInt(e.id); out.writeInt(e.amplifier); out.writeInt(e.duration); out.writeBoolean(e.ambient); }
    public static Effect effect(DataInput in) throws IOException { return new Effect(in.readInt(),in.readInt(),in.readInt(),in.readBoolean()); }
    public static void blockPosition(DataOutput out,BlockPosition p) throws IOException { out.writeInt(p.x); out.writeInt(p.y); out.writeInt(p.z); }
    public static BlockPosition blockPosition(DataInput in) throws IOException { return new BlockPosition(in.readInt(),in.readInt(),in.readInt()); }
    public static void block(DataOutput out,BlockState b) throws IOException { blockPosition(out,b.position); out.writeInt(b.type); out.writeInt(b.data); }
    public static BlockState block(DataInput in) throws IOException { return new BlockState(blockPosition(in),in.readInt(),in.readInt()); }
    public static void entity(DataOutput out,ReplayEntitySnapshot e) throws IOException {
        out.writeInt(e.entityId); uuid(out,e.uuid); string(out,e.kind.name()); out.writeInt(e.ownerId); out.writeInt(e.objectData);
        position(out,e.position); velocity(out,e.velocity); out.writeFloat(e.headYaw); vitals(out,e.vitals); inventory(out,e.inventory);
        out.writeInt(e.effects.size()); for(Effect effect:e.effects) effect(out,effect); blob(out,e.metadata); blob(out,e.item);
    }
    public static ReplayEntitySnapshot entity(DataInput in) throws IOException {
        int id=in.readInt(); UUID uuid=uuid(in); ReplayEntitySnapshot.Kind kind=ReplayEntitySnapshot.Kind.valueOf(string(in));
        int owner=in.readInt(),data=in.readInt(); Position p=position(in); Velocity v=velocity(in); float head=in.readFloat();
        Vitals vitals=vitals(in); Inventory inventory=inventory(in); int n=count(in,256); List<Effect> effects=new ArrayList<>(n);
        for(int j=0;j<n;j++) effects.add(effect(in));
        return new ReplayEntitySnapshot(id,uuid,kind,owner,data,p,v,head,vitals,inventory,effects,blob(in),blob(in));
    }
    public static void metadata(DataOutput out,ReplayMetadata m) throws IOException {
        string(out,m.replayId); string(out,m.matchId); out.writeInt(m.protocolVersion); out.writeLong(m.createdAt); out.writeInt(m.durationTicks);
        string(out,m.arenaId); string(out,m.arenaVersion); string(out,m.worldName); position(out,m.origin); position(out,m.camera);
        out.writeInt(m.sizeX); out.writeInt(m.sizeY); out.writeInt(m.sizeZ); string(out,m.kitId); string(out,m.kitName);
        out.writeBoolean(m.ranked); out.writeInt(m.winnerTeam); string(out,m.endReason); out.writeBoolean(m.truncated);
        out.writeInt(m.participants.size());
        for(ReplayParticipant p:m.participants) {
            out.writeInt(p.entityId); out.writeInt(p.team); uuid(out,p.uuid); string(out,p.name); out.writeInt(p.properties.size());
            for(Property prop:p.properties) {
                string(out,prop.name); string(out,prop.value); out.writeBoolean(prop.signature!=null);
                if(prop.signature!=null) string(out,prop.signature);
            }
        }
    }
    public static ReplayMetadata metadata(DataInput in) throws IOException {
        String id=string(in),match=string(in);
        int protocol=in.readInt(); long created=in.readLong(); int duration=in.readInt();
        String arena=string(in),version=string(in),world=string(in); Position origin=position(in),camera=position(in);
        int sx=in.readInt(),sy=in.readInt(),sz=in.readInt(); String kit=string(in),kitName=string(in); boolean ranked=in.readBoolean();
        int winner=in.readInt(); String reason=string(in); boolean truncated=in.readBoolean(); int n=count(in,256);
        List<ReplayParticipant> participants=new ArrayList<>(n);
        for(int j=0;j<n;j++) {
            int entity=in.readInt(),team=in.readInt(); UUID uuid=uuid(in); String name=string(in); int pn=count(in,64);
            List<Property> props=new ArrayList<>(pn);
            for(int k=0;k<pn;k++) props.add(new Property(string(in),string(in),in.readBoolean()?string(in):null));
            participants.add(new ReplayParticipant(entity,team,uuid,name,props));
        }
        return new ReplayMetadata(id,match,protocol,created,duration,arena,version,world,origin,camera,sx,sy,sz,kit,kitName,ranked,winner,reason,truncated,participants);
    }
}
