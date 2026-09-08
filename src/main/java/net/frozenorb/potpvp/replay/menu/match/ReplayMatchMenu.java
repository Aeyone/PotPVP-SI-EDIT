package net.frozenorb.potpvp.replay.menu.match;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.lobby.menu.matchhistory.MatchHistoryMenu;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.potpvp.replay.menu.ReplayBackButton;
import net.frozenorb.potpvp.replay.model.ReplayMetadata;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.entity.Player;

public final class ReplayMatchMenu extends Menu {

    private final String id;
    private final UUID listOwner;
    private final KitType kit;
    private final Consumer<Player> returnList;

    public ReplayMatchMenu(String id, UUID listOwner, KitType kit, Consumer<Player> returnList) {
        this.id = id;
        this.listOwner = listOwner;
        this.kit = kit;
        this.returnList = returnList == null ? player -> new MatchHistoryMenu(listOwner).openMenu(player) : returnList;
        setPlaceholder(true);
    }

    @Override
    public String getTitle(Player player) {
        return "Match: " + id;
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 36;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        ReplayService service = PotPvPSI.getInstance().getReplayService();
        boolean available = service.hasReplay(id);
        boolean saved = service.library().saved(player.getUniqueId()).stream().anyMatch(entry -> entry.replayId.equals(id));
        ReplayMetadata metadata = service.metadata(id);
        UUID inventoryTarget = metadata != null && metadata.participants.stream().noneMatch(participant -> participant.uuid.equals(listOwner))
            ? metadata.participants.get(0).uuid : listOwner;

        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(available || saved ? 11 : 13, new ReplayInventoriesButton(id, inventoryTarget, this::openMenu));
        if (available) {
            buttons.put(13, new ReplayWatchButton(id));
        }
        if (available || saved) {
            buttons.put(15, new ReplaySaveButton(id, kit, saved, this::openMenu));
        }
        buttons.put(31, new ReplayBackButton(returnList));
        return buttons;
    }
}
