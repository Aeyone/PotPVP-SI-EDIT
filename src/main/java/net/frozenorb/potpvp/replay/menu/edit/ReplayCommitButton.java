package net.frozenorb.potpvp.replay.menu.edit;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.menu.delete.DeleteReplayMenu;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayCommitButton extends Button {

    private final SavedReplayDraft draft;

    public ReplayCommitButton(SavedReplayDraft draft) {
        this.draft = draft;
    }

    @Override
    public String getName(Player player) {
        return draft.isEditing() ? ChatColor.RED + "Delete" : ChatColor.GREEN + "Save";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return draft.isEditing() ? Material.REDSTONE_BLOCK : Material.EMERALD_BLOCK;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            if (draft.isEditing()) {
                new DeleteReplayMenu(draft).openMenu(player);
            } else {
                PotPvPSI.getInstance().getReplayService().menus().commit(player, draft, false,
                    () -> {
                        if (draft.getBack() != null) draft.getBack().accept(player);
                        else player.closeInventory();
                    }
                );
            }
        });
    }
}

