package net.frozenorb.potpvp.replay.menu.saved;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.lobby.menu.matchhistory.MatchHistoryMenu;
import net.frozenorb.potpvp.replay.storage.ReplayLibrary;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

/** Uses the same record buttons and Mongo loader as Match History. */
public final class SavedReplaysMenu extends MatchHistoryMenu {

    private final UUID owner;

    public SavedReplaysMenu(UUID owner) {
        super(owner);
        setPlaceholder(true);
        this.owner = owner;
    }

    @Override
    public void openMenu(Player player) {
        if (!owner.equals(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You can only view your own saved replays.");
            return;
        }
        Map<String, ReplayLibrary.Saved> entries = new LinkedHashMap<>();
        for (ReplayLibrary.Saved entry : PotPvPSI.getInstance().getReplayService().library().saved(owner)) {
            entries.put(entry.replayId, entry);
        }
        super.openMenu(player, new ArrayList<>(entries.keySet()), entries);
    }
}
