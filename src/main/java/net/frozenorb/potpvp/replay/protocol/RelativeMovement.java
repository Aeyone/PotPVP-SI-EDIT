package net.frozenorb.potpvp.replay.protocol;

import net.frozenorb.potpvp.replay.model.ReplayData.Position;

public final class RelativeMovement {
    public static final int SCALE=32;
    private RelativeMovement() {}
    public static int fixed(double value) { return (int)Math.floor(value*SCALE); }
    public static boolean fits(Position from,Position to) {
        return fitsAxis(from.x,to.x) && fitsAxis(from.y,to.y) && fitsAxis(from.z,to.z);
    }
    private static boolean fitsAxis(double from,double to) {
        long delta=(long)fixed(to)-fixed(from); return delta>=-128 && delta<=127;
    }
    public static byte delta(double from,double to) {
        long delta=(long)fixed(to)-fixed(from);
        if (delta < -128 || delta>127) throw new IllegalArgumentException("Relative movement overflow");
        return (byte)delta;
    }
}
