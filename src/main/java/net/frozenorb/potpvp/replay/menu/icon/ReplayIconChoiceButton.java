package net.frozenorb.potpvp.replay.menu.icon;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.menu.edit.SavedReplayDraft;
import org.bukkit.inventory.ItemStack;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayIconChoiceButton extends Button {

    private final SavedReplayDraft draft;
    private final ItemStack icon;

    public ReplayIconChoiceButton(SavedReplayDraft draft, ItemStack icon) {
        this.draft = draft;
        this.icon = icon.clone();
    }

    @Override
    public String getName(Player player) {
        return ChatColor.WHITE + icon.getType().name().replace('_', ' ')
            + (icon.getDurability() == 0 ? "" : " " + icon.getDurability());
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return icon.getType();
    }

    @Override
    public ItemStack getButtonItem(Player player) {
        return ReplayMenus.item(getMaterial(player), icon.getDurability(), getName(player));
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            draft.setIcon(icon);
            PotPvPSI.getInstance().getReplayService().menus().changed(player, draft);
        });
    }
}

