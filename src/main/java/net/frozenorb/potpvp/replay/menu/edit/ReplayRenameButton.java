package net.frozenorb.potpvp.replay.menu.edit;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayRenameButton extends Button {

    private final SavedReplayDraft draft;

    public ReplayRenameButton(SavedReplayDraft draft) {
        this.draft = draft;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.YELLOW + "Name: " + draft.getName();
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.singletonList(ChatColor.GRAY + "Click to rename in chat.");
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.NAME_TAG;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            PotPvPSI.getInstance().getReplayService().menus().rename(player, draft);
        });
    }
}

