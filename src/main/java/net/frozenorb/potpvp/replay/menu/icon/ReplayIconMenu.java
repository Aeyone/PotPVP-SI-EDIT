package net.frozenorb.potpvp.replay.menu.icon;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.frozenorb.potpvp.replay.integration.ReplayIconCatalog;
import net.frozenorb.potpvp.replay.menu.ReplayBackButton;
import net.frozenorb.potpvp.replay.menu.edit.EditReplayMenu;
import net.frozenorb.potpvp.replay.menu.edit.SavedReplayDraft;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.pagination.PaginatedMenu;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class ReplayIconMenu extends PaginatedMenu {

    private final SavedReplayDraft draft;

    public ReplayIconMenu(SavedReplayDraft draft) {
        this.draft = draft;
        setPlaceholder(true);
    }

    @Override
    public String getPrePaginatedTitle(Player player) {
        return "Choose an Icon";
    }

    @Override
    public int getMaxItemsPerPage(Player player) {
        return 45;
    }

    @Override
    public Map<Integer, Button> getGlobalButtons(Player player) {
        return Collections.singletonMap(4, new ReplayBackButton(viewer -> new EditReplayMenu(draft).openMenu(viewer)));
    }

    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        Map<Integer, Button> buttons = new LinkedHashMap<>();
        for (ItemStack icon : ReplayIconCatalog.items()) {
            buttons.put(buttons.size(), new ReplayIconChoiceButton(draft, icon));
        }
        return buttons;
    }
}
