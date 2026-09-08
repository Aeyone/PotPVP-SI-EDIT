package net.frozenorb.potpvp.replay.model;

import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayData.Position;

public final class ReplayMetadata {
    public final String replayId;
    public final String matchId,arenaId,arenaVersion,worldName,kitId,kitName,endReason;
    public final int protocolVersion,durationTicks,winnerTeam;
    public final long createdAt;
    public final boolean ranked,truncated;
    public final Position origin,camera;
    public final int sizeX,sizeY,sizeZ;
    public final List<ReplayParticipant> participants;
    public ReplayMetadata(String replayId,String matchId,int protocolVersion,long createdAt,int durationTicks,
            String arenaId,String arenaVersion,String worldName,Position origin,Position camera,int sizeX,int sizeY,int sizeZ,
            String kitId,String kitName,boolean ranked,int winnerTeam,String endReason,boolean truncated,
            Collection<ReplayParticipant> participants) {
        if (durationTicks<0 || sizeX<1 || sizeY<1 || sizeZ<1
                || sizeX>1024 || sizeY>256 || sizeZ>1024 || participants.isEmpty() || participants.size()>256)
            throw new IllegalArgumentException("Invalid replay metadata");
        this.replayId=Objects.requireNonNull(replayId); this.matchId=Objects.requireNonNull(matchId);
        if (!replayId.equals(matchId) || !replayId.matches("[0-9a-f]{7}")) throw new IllegalArgumentException("Replay ID must equal its 7-character Match ID");
        this.protocolVersion=protocolVersion; this.createdAt=createdAt; this.durationTicks=durationTicks;
        this.arenaId=Objects.requireNonNull(arenaId); this.arenaVersion=Objects.requireNonNull(arenaVersion);
        this.worldName=Objects.requireNonNull(worldName); this.origin=Objects.requireNonNull(origin); this.camera=Objects.requireNonNull(camera);
        this.sizeX=sizeX; this.sizeY=sizeY; this.sizeZ=sizeZ; this.kitId=Objects.requireNonNull(kitId); this.kitName=Objects.requireNonNull(kitName);
        this.ranked=ranked; this.winnerTeam=winnerTeam; this.endReason=Objects.requireNonNull(endReason); this.truncated=truncated;
        this.participants=ReplayData.list(participants);
    }
    public boolean canView(UUID player,boolean staff) {
        return staff || participants.stream().anyMatch(p->p.uuid.equals(player));
    }
    public ReplayMetadata finish(int duration,int winner,String reason,boolean cut) {
        return new ReplayMetadata(replayId,matchId,protocolVersion,createdAt,duration,arenaId,arenaVersion,worldName,
            origin,camera,sizeX,sizeY,sizeZ,kitId,kitName,ranked,winner,reason,cut,participants);
    }
}
