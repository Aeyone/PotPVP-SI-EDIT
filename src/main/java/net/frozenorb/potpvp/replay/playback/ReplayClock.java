package net.frozenorb.potpvp.replay.playback;

public final class ReplayClock {
    public enum State { PLAYING, PAUSED, SEEKING, FINISHED, STOPPED }
    private double playhead,speed=1;
    private State state=State.PLAYING;
    public double getPlayhead() { return playhead; }
    public double getSpeed() { return speed; }
    public State getState() { return state; }
    public void tick() { if (state==State.PLAYING) playhead+=speed; }
    public void pause() { if (state==State.PLAYING) state=State.PAUSED; }
    public void resume() { if (state==State.PAUSED) state=State.PLAYING; }
    public void setSpeed(double value) {
        if (value!=0.25 && value!=0.5 && value!=1 && value!=2 && value!=4)
            throw new IllegalArgumentException("Speed must be 0.25, 0.5, 1, 2 or 4");
        speed=value;
    }
    public void finish() { if (state!=State.STOPPED) state=State.FINISHED; }
    public void stop() { state=State.STOPPED; }
    public void restart() { playhead=0; state=State.PLAYING; }
    public void beginSeek() { state=State.SEEKING; }
    public void completeSeek(double tick,boolean paused) {
        if (!Double.isFinite(tick) || tick<0) throw new IllegalArgumentException("Invalid seek");
        playhead=tick; state=paused?State.PAUSED:State.PLAYING;
    }
}
