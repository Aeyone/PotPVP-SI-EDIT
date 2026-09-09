package net.frozenorb.potpvp.replay.codec;

import java.io.*;
import net.frozenorb.potpvp.replay.event.ReplayEventType;
import net.frozenorb.potpvp.replay.event.ReplayPayloads;
import net.frozenorb.potpvp.replay.model.ReplayData.*;

/**
 * Current on-disk payload compaction.
 *
 * Playback still receives the exact ReplayPayloads domain byte schema:
 * compact() changes only the representation written inside the replay file,
 * expand() reconstructs the original payload bytes before validation/playback.
 *
 * Supported payloads use a one-byte mode:
 *   0 = raw domain payload follows
 *   1 = compact representation follows
 */
final class ReplayCompactPayloads {

    private static final int RAW=0, COMPACT=1;

    private ReplayCompactPayloads() {}

    static Blob compact(ReplayEventType type,Blob original) throws IOException {
        if(!supported(type)) return original;

        byte[] raw=original.bytes();
        byte[] compact=tryCompact(type,raw);

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        if(compact!=null && compact.length<raw.length) {
            out.writeByte(COMPACT);
            out.write(compact);
        } else {
            out.writeByte(RAW);
            out.write(raw);
        }

        out.flush();
        return new Blob(bytes.toByteArray());
    }

    static Blob expand(ReplayEventType type,Blob stored) throws IOException {
        if(!supported(type)) return stored;
        if(stored.size()<1) throw new IOException("Missing replay payload mode");

        DataInputStream in=new DataInputStream(new ByteArrayInputStream(stored.bytes()));
        int mode=in.readUnsignedByte();

        if(mode==RAW) {
            byte[] raw=new byte[in.available()];
            in.readFully(raw);
            return new Blob(raw);
        }
        if(mode!=COMPACT) throw new IOException("Invalid replay payload mode: "+mode);

        byte[] raw=expandCompact(type,in);
        if(in.available()!=0) throw new IOException("Trailing compact payload bytes");
        return new Blob(raw);
    }

    private static boolean supported(ReplayEventType type) {
        switch(type.schema) {
            case ENTITY:
            case PARTICLE:
            case POSITION:
            case VELOCITY:
            case VITALS:
            case EQUIPMENT:
            case INVENTORY:
            case EFFECT:
            case BLOCK:
            case BREAK:
            case WORLD_EFFECT:
                return true;
            case NUMBER:
                return type==ReplayEventType.PLAYER_HEAD_ROTATION
                    || type==ReplayEventType.PLAYER_ANIMATION
                    || type==ReplayEventType.PLAYER_POTION_REMOVE
                    || type==ReplayEventType.ITEM_PICKUP;
            default:
                return false;
        }
    }

    private static byte[] tryCompact(ReplayEventType type,byte[] raw) throws IOException {
        switch(type.schema) {
            case ENTITY: {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                ReplayCompactEntityIO.write(new DataOutputStream(bytes),ReplayPayloads.entity(new Blob(raw)));
                return bytes.toByteArray();
            }
            case PARTICLE: return compactParticle(raw);
            case POSITION: return compactPosition(raw);
            case VELOCITY: return compactVelocity(raw);
            case VITALS: return compactVitals(raw);
            case EQUIPMENT: return compactEquipment(raw);
            case INVENTORY: return compactInventory(raw);
            case EFFECT: return compactEffect(raw);
            case BLOCK: return compactBlock(raw);
            case BREAK: return compactBreak(raw);
            case WORLD_EFFECT: return compactWorldEffect(raw);
            case NUMBER: return compactNumber(type,raw);
            default: return null;
        }
    }

    private static byte[] expandCompact(ReplayEventType type,DataInputStream in) throws IOException {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        switch(type.schema) {
            case ENTITY:
                ReplayDataIO.entity(out,ReplayCompactEntityIO.read(in));
                break;
            case PARTICLE:
                int length=ReplayDataIO.varInt(in,65536);
                out.writeInt(length);
                byte[] name=new byte[length];
                in.readFully(name); out.write(name);
                ReplayDataIO.position(out,readPosition(in));
                for(int i=0;i<4;i++) out.writeFloat(in.readFloat());
                out.writeInt(ReplayDataIO.varInt(in,10000));
                break;
            case POSITION:
                out.writeDouble(ReplayDataIO.signedVarInt(in)/32.0D);
                out.writeDouble(ReplayDataIO.signedVarInt(in)/32.0D);
                out.writeDouble(ReplayDataIO.signedVarInt(in)/32.0D);
                out.writeFloat(angle(in.readByte()));
                out.writeFloat(angle(in.readByte()));
                out.writeBoolean(in.readBoolean());
                break;

            case VELOCITY:
                out.writeDouble((double)in.readFloat());
                out.writeDouble((double)in.readFloat());
                out.writeDouble((double)in.readFloat());
                break;

            case VITALS:
                out.writeDouble((double)in.readFloat());
                out.writeDouble((double)in.readFloat());
                out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeFloat(in.readFloat());
                out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeInt(ReplayDataIO.signedVarInt(in));
                break;

            case EQUIPMENT:
                out.writeInt(ReplayDataIO.signedVarInt(in));
                expandBlob(in,out);
                break;

            case INVENTORY:
                out.writeInt(ReplayDataIO.signedVarInt(in));
                int count=ReplayDataIO.varInt(in,54);
                out.writeInt(count);
                for(int i=0;i<count;i++) expandBlob(in,out);
                count=ReplayDataIO.varInt(in,4);
                out.writeInt(count);
                for(int i=0;i<count;i++) expandBlob(in,out);
                break;

            case EFFECT:
                out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeBoolean(in.readBoolean());
                break;

            case BLOCK:
                for(int i=0;i<5;i++) out.writeInt(ReplayDataIO.signedVarInt(in));
                break;

            case BREAK:
                for(int i=0;i<4;i++) out.writeInt(ReplayDataIO.signedVarInt(in));
                break;

            case WORLD_EFFECT:
                for(int i=0;i<5;i++) out.writeInt(ReplayDataIO.signedVarInt(in));
                out.writeBoolean(in.readBoolean());
                break;

            case NUMBER:
                if(type==ReplayEventType.PLAYER_HEAD_ROTATION) {
                    out.writeDouble((double)angle(in.readByte()));
                } else {
                    out.writeDouble((double)ReplayDataIO.signedVarInt(in));
                }
                break;

            default:
                throw new IOException("Unsupported compact payload: "+type);
        }

        out.flush();
        return bytes.toByteArray();
    }

    static void writePosition(DataOutput out,Position position) throws IOException {
        out.write(compact(ReplayEventType.PLAYER_MOVE,ReplayPayloads.position(position)).bytes());
    }

    static Position readPosition(DataInputStream in) throws IOException {
        int mode=in.readUnsignedByte();
        if(mode==RAW) return ReplayDataIO.position(in);
        if(mode!=COMPACT) throw new IOException("Invalid position mode: "+mode);
        return new Position(ReplayDataIO.signedVarInt(in)/32.0D,ReplayDataIO.signedVarInt(in)/32.0D,
            ReplayDataIO.signedVarInt(in)/32.0D,angle(in.readByte()),angle(in.readByte()),in.readBoolean());
    }

    private static byte[] compactParticle(byte[] raw) throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        int length=ReplayDataIO.count(in,65536);
        byte[] name=new byte[length]; in.readFully(name);
        ReplayDataIO.varInt(out,length); out.write(name);
        writePosition(out,ReplayDataIO.position(in));
        for(int i=0;i<4;i++) out.writeFloat(in.readFloat());
        ReplayDataIO.varInt(out,ReplayDataIO.count(in,10000));
        if(in.available()!=0) throw new IOException("Trailing particle payload bytes");
        return bytes.toByteArray();
    }

    private static byte[] compactPosition(byte[] raw) throws IOException {
        if(raw.length!=33) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));

        double x=in.readDouble(), y=in.readDouble(), z=in.readDouble();
        float yaw=in.readFloat(), pitch=in.readFloat();
        boolean onGround=in.readBoolean();

        Integer xi=grid(x), yi=grid(y), zi=grid(z);
        Byte yawByte=angleByte(yaw), pitchByte=angleByte(pitch);
        if(xi==null || yi==null || zi==null || yawByte==null || pitchByte==null) return null;

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        ReplayDataIO.signedVarInt(out,xi);
        ReplayDataIO.signedVarInt(out,yi);
        ReplayDataIO.signedVarInt(out,zi);
        out.writeByte(yawByte);
        out.writeByte(pitchByte);
        out.writeBoolean(onGround);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactVelocity(byte[] raw) throws IOException {
        if(raw.length!=24) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        double x=in.readDouble(), y=in.readDouble(), z=in.readDouble();
        if(!floatExact(x) || !floatExact(y) || !floatExact(z)) return null;

        ByteArrayOutputStream bytes=new ByteArrayOutputStream(12);
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeFloat((float)x);
        out.writeFloat((float)y);
        out.writeFloat((float)z);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactVitals(byte[] raw) throws IOException {
        if(raw.length!=32) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        double health=in.readDouble(), maxHealth=in.readDouble();
        int food=in.readInt();
        float saturation=in.readFloat();
        int fireTicks=in.readInt(), flags=in.readInt();

        if(!floatExact(health) || !floatExact(maxHealth)) return null;

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeFloat((float)health);
        out.writeFloat((float)maxHealth);
        ReplayDataIO.signedVarInt(out,food);
        out.writeFloat(saturation);
        ReplayDataIO.signedVarInt(out,fireTicks);
        ReplayDataIO.signedVarInt(out,flags);
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactNumber(ReplayEventType type,byte[] raw) throws IOException {
        if(raw.length!=8) return null;
        double value=new DataInputStream(new ByteArrayInputStream(raw)).readDouble();

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        if(type==ReplayEventType.PLAYER_HEAD_ROTATION) {
            if(!floatExact(value)) return null;
            Byte angle=angleByte((float)value);
            if(angle==null) return null;
            out.writeByte(angle);
        } else {
            if(!Double.isFinite(value) || Double.doubleToLongBits(value)!=Double.doubleToLongBits((double)(int)value)
                    || value<Integer.MIN_VALUE || value>Integer.MAX_VALUE) return null;
            ReplayDataIO.signedVarInt(out,(int)value);
        }

        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactEquipment(byte[] raw) throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        int slot=in.readInt();

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        ReplayDataIO.signedVarInt(out,slot);
        compactBlob(in,out);
        if(in.available()!=0) return null;
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactInventory(byte[] raw) throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        ReplayDataIO.signedVarInt(out,in.readInt());

        int count=in.readInt();
        if(count<0 || count>54) return null;
        ReplayDataIO.varInt(out,count);
        for(int i=0;i<count;i++) compactBlob(in,out);

        count=in.readInt();
        if(count<0 || count>4) return null;
        ReplayDataIO.varInt(out,count);
        for(int i=0;i<count;i++) compactBlob(in,out);

        if(in.available()!=0) return null;
        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactEffect(byte[] raw) throws IOException {
        if(raw.length!=13) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        ReplayDataIO.signedVarInt(out,in.readInt());
        ReplayDataIO.signedVarInt(out,in.readInt());
        ReplayDataIO.signedVarInt(out,in.readInt());
        out.writeBoolean(in.readBoolean());

        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactBlock(byte[] raw) throws IOException {
        if(raw.length!=20) return null;
        return compactInts(raw,5,false);
    }

    private static byte[] compactBreak(byte[] raw) throws IOException {
        if(raw.length!=16) return null;
        return compactInts(raw,4,false);
    }

    private static byte[] compactWorldEffect(byte[] raw) throws IOException {
        if(raw.length!=21) return null;
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        for(int i=0;i<5;i++) ReplayDataIO.signedVarInt(out,in.readInt());
        out.writeBoolean(in.readBoolean());

        out.flush();
        return bytes.toByteArray();
    }

    private static byte[] compactInts(byte[] raw,int count,boolean trailingBoolean) throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);

        for(int i=0;i<count;i++) ReplayDataIO.signedVarInt(out,in.readInt());
        if(trailingBoolean) out.writeBoolean(in.readBoolean());

        out.flush();
        return bytes.toByteArray();
    }

    private static void compactBlob(DataInputStream in,DataOutputStream out) throws IOException {
        int length=in.readInt();
        if(length<0 || length>ReplayDataIO.MAX_BLOB || length>in.available())
            throw new IOException("Invalid nested replay blob length: "+length);

        ReplayDataIO.varInt(out,length);
        byte[] bytes=new byte[length];
        in.readFully(bytes);
        out.write(bytes);
    }

    private static void expandBlob(DataInputStream in,DataOutputStream out) throws IOException {
        int length=ReplayDataIO.varInt(in,ReplayDataIO.MAX_BLOB);
        out.writeInt(length);
        byte[] bytes=new byte[length];
        in.readFully(bytes);
        out.write(bytes);
    }

    private static Integer grid(double value) {
        if(!Double.isFinite(value)) return null;
        double scaled=value*32.0D;
        if(scaled< Integer.MIN_VALUE || scaled>Integer.MAX_VALUE || scaled!=Math.rint(scaled)) return null;
        int result=(int)scaled;
        return Double.doubleToLongBits(result/32.0D)==Double.doubleToLongBits(value) ? result : null;
    }

    static Byte angleByte(float value) {
        if(!Float.isFinite(value)) return null;
        double scaled=value*256.0D/360.0D;
        if(scaled!=Math.rint(scaled) || scaled<-128.0D || scaled>127.0D) return null;
        byte result=(byte)((int)scaled);
        return Float.floatToIntBits(angle(result))==Float.floatToIntBits(value) ? result : null;
    }

    static float angle(byte value) {
        return (float)(value*360.0D/256.0D);
    }

    static boolean floatExact(double value) {
        return Double.doubleToLongBits(value)==Double.doubleToLongBits((double)(float)value);
    }
}
