package net.frozenorb.potpvp.replay.menu.delete;

import java.util.HashMap;
import java.util.Map;
import net.frozenorb.potpvp.replay.menu.ReplayBackButton;
import net.frozenorb.potpvp.replay.menu.edit.EditReplayMenu;
import net.frozenorb.potpvp.replay.menu.edit.SavedReplayDraft;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.entity.Player;

public final class DeleteReplayMenu extends Menu {

    private final SavedReplayDraft draft;

    public DeleteReplayMenu(SavedReplayDraft draft) {
        this.draft = draft;
    }

    @Override
    public String getTitle(Player player) {
        return "Delete Saved Replay?";
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 27;
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(11, new ConfirmReplayDeleteButton(draft));
        buttons.put(15, new ReplayBackButton(viewer -> new EditReplayMenu(draft).openMenu(viewer)));
        return buttons;
    }
}
