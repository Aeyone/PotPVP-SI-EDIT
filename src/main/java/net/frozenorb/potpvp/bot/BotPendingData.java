package net.frozenorb.potpvp.bot;

import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.party.Party;
import org.bukkit.entity.Player;

import java.util.Set;

public class BotPendingData {
    public Player target;
    public KitType kitType;
    public Set<String> allArenas;
    public BotPendingType pendingType;
    public final Party party;
    public boolean botStarted;

    public BotPendingData(Player target, KitType kitType, Set<String> allArenas, BotPendingType pendingType) {
        this(target, kitType, allArenas, pendingType, null);
    }

    public BotPendingData(Player target, Party party) {
        this(target, null, null, BotPendingType.JOIN_PARTY, party);
    }

    private BotPendingData(Player target, KitType kitType, Set<String> allArenas, BotPendingType pendingType, Party party) {
        this.target = target;
        this.kitType = kitType;
        this.allArenas = allArenas;
        this.pendingType = pendingType;
        this.party = party;
    }
}
