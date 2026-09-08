package net.frozenorb.potpvp.replay.menu.edit;

import java.util.HashMap;
import java.util.Map;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.menu.ReplayBackButton;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.entity.Player;

public final class EditReplayMenu extends Menu {

    private final SavedReplayDraft draft;

    public EditReplayMenu(SavedReplayDraft draft) {
        this.draft = draft;
        setPlaceholder(true);
    }

    @Override
    public String getTitle(Player player) {
        return draft.isEditing() ? "Edit Saved Replay" : "Save Replay";
    }


    @Override
    public Map<Integer, Button> getButtons(Player player) {
        if (!draft.getOwner().equals(player.getUniqueId())) {
            throw new SecurityException("You can only edit your own saved replays.");
        }

        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(0, new ReplayIconButton(draft));
        buttons.put(1, new ReplayRenameButton(draft));
        if (draft.isEditing() || PotPvPSI.getInstance().getReplayService().hasReplay(draft.getId())) {
            buttons.put(8, new ReplayCommitButton(draft));
        }
        if (draft.getBack() != null) {
            buttons.put(7, new ReplayBackButton(draft.getBack()));
        }
        return buttons;
    }
}
