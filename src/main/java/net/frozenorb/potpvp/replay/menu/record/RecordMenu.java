package net.frozenorb.potpvp.replay.menu.record;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.frozenorb.potpvp.lobby.menu.statistics.StatisticsMenu;
import net.frozenorb.potpvp.replay.menu.ReplayBackButton;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class RecordMenu extends Menu {

    private final UUID target;

    public RecordMenu(UUID target) {
        setPlaceholder(true);
        this.target = target;
    }

    @Override
    public String getTitle(Player player) {
        return ChatColor.GOLD.toString() + ChatColor.BOLD + "Record";
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 36;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        boolean ownRecords = target.equals(player.getUniqueId());
        buttons.put(ownRecords ? 11 : 13, new RecordHistoryButton(target));
        if (ownRecords) {
            buttons.put(15, new SavedReplaysButton(target));
        }
        buttons.put(31, new ReplayBackButton(viewer -> new StatisticsMenu(target).openMenu(viewer)));
        return buttons;
    }
}
