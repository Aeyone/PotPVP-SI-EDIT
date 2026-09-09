package net.frozenorb.potpvp.replay.menu.delete;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.menu.edit.SavedReplayDraft;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ConfirmReplayDeleteButton extends Button {

    private final SavedReplayDraft draft;

    public ConfirmReplayDeleteButton(SavedReplayDraft draft) {
        this.draft = draft;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.RED + "Confirm Delete";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.REDSTONE_BLOCK;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            PotPvPSI.getInstance().getReplayService().menus().commit(player, draft, true,
                () -> {
                    if (draft.getBack() != null) draft.getBack().accept(player);
                    else player.closeInventory();
                }
            );
        });
    }
}

