package net.frozenorb.potpvp.replay.model;

import java.util.*;

/** Version-independent, immutable values. No Bukkit objects may escape into these records. */
public final class ReplayData {
    private ReplayData() {}

    public static <T> List<T> list(Collection<T> values) {
        return Collections.unmodifiableList(new ArrayList<>(values));
    }

    public static final class Blob {
        public static final Blob EMPTY = new Blob(new byte[0]);
        private final byte[] value;
        public Blob(byte[] value) { this.value = value.clone(); }
        public byte[] bytes() { return value.clone(); }
        public int size() { return value.length; }
        @Override public boolean equals(Object other) {
            return other instanceof Blob && Arrays.equals(value, ((Blob) other).value);
        }
        @Override public int hashCode() { return Arrays.hashCode(value); }
    }

    public static final class Position {
        public final double x, y, z;
        public final float yaw, pitch;
        public final boolean onGround;
        public Position(double x, double y, double z, float yaw, float pitch, boolean onGround) {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch)
                    || Math.abs(x) > 30000000 || Math.abs(z) > 30000000 || Math.abs(y) > 4096) {
                throw new IllegalArgumentException("Invalid replay position");
            }
            this.x=x; this.y=y; this.z=z; this.yaw=yaw; this.pitch=pitch; this.onGround=onGround;
        }
        public Position translate(double dx, double dy, double dz) {
            return new Position(x+dx,y+dy,z+dz,yaw,pitch,onGround);
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Position)) return false;
            Position p=(Position)o;
            return x==p.x && y==p.y && z==p.z && yaw==p.yaw && pitch==p.pitch && onGround==p.onGround;
        }
        @Override public int hashCode() { return Objects.hash(x,y,z,yaw,pitch,onGround); }
    }

    public static final class Velocity {
        public static final Velocity ZERO=new Velocity(0,0,0);
        public final double x,y,z;
        public Velocity(double x,double y,double z) {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || Math.abs(x)>1024 || Math.abs(y)>1024 || Math.abs(z)>1024)
                throw new IllegalArgumentException("Invalid velocity");
            this.x=x; this.y=y; this.z=z;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Velocity)) return false;
            Velocity v=(Velocity)o; return x==v.x && y==v.y && z==v.z;
        }
        @Override public int hashCode() { return Objects.hash(x,y,z); }
    }

    public static final class Property {
        public final String name,value,signature;
        public Property(String name,String value,String signature) {
            this.name=Objects.requireNonNull(name); this.value=Objects.requireNonNull(value);
            this.signature=signature;
        }
    }

    public static final class Effect {
        public final int id,amplifier,duration;
        public final boolean ambient;
        public Effect(int id,int amplifier,int duration,boolean ambient) {
            if (id<1 || id>255 || amplifier<0 || amplifier>255 || duration<0)
                throw new IllegalArgumentException("Invalid effect");
            this.id=id; this.amplifier=amplifier; this.duration=duration; this.ambient=ambient;
        }
    }

    public static final class Inventory {
        public static final Inventory EMPTY=new Inventory(0,Collections.emptyList(),Collections.emptyList());
        public final int heldSlot;
        public final List<Blob> contents,armor;
        public Inventory(int heldSlot,Collection<Blob> contents,Collection<Blob> armor) {
            if (heldSlot<0 || heldSlot>8 || contents.size()>54 || armor.size()>4)
                throw new IllegalArgumentException("Invalid inventory");
            this.heldSlot=heldSlot; this.contents=list(contents); this.armor=list(armor);
        }
        public Blob hand() { return heldSlot<contents.size()?contents.get(heldSlot):Blob.EMPTY; }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Inventory)) return false;
            Inventory i=(Inventory)o; return heldSlot==i.heldSlot && contents.equals(i.contents) && armor.equals(i.armor);
        }
        @Override public int hashCode() { return Objects.hash(heldSlot,contents,armor); }
    }

    public static final class Vitals {
        public static final Vitals DEFAULT=new Vitals(20,20,20,5,0,0);
        public final double health,maxHealth;
        public final int food,fireTicks,flags;
        public final float saturation;
        public Vitals(double health,double maxHealth,int food,float saturation,int fireTicks,int flags) {
            if (!Double.isFinite(health) || !Double.isFinite(maxHealth) || !Float.isFinite(saturation)
                    || maxHealth<=0 || health<0 || health>maxHealth || food<0 || food>20)
                throw new IllegalArgumentException("Invalid vitals");
            this.health=health; this.maxHealth=maxHealth; this.food=food; this.saturation=saturation;
            this.fireTicks=fireTicks; this.flags=flags;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Vitals)) return false;
            Vitals v=(Vitals)o;
            return health==v.health && maxHealth==v.maxHealth && food==v.food && saturation==v.saturation
                && fireTicks==v.fireTicks && flags==v.flags;
        }
        @Override public int hashCode() { return Objects.hash(health,maxHealth,food,saturation,fireTicks,flags); }
    }

    public static final class BlockPosition {
        public final int x,y,z;
        public BlockPosition(int x,int y,int z) {
            if (Math.abs((long)x)>30000000 || y<0 || y>255 || Math.abs((long)z)>30000000)
                throw new IllegalArgumentException("Invalid block position");
            this.x=x; this.y=y; this.z=z;
        }
        @Override public boolean equals(Object o) {
            if (!(o instanceof BlockPosition)) return false;
            BlockPosition p=(BlockPosition)o; return x==p.x && y==p.y && z==p.z;
        }
        @Override public int hashCode() { return Objects.hash(x,y,z); }
    }

    public static final class BlockState {
        public final BlockPosition position;
        public final int type,data;
        public BlockState(BlockPosition position,int type,int data) {
            if (type<0 || type>4095 || data<0 || data>15) throw new IllegalArgumentException("Invalid block");
            this.position=Objects.requireNonNull(position); this.type=type; this.data=data;
        }
    }
}
