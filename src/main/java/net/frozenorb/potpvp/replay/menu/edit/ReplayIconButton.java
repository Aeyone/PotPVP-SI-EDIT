package net.frozenorb.potpvp.replay.menu.edit;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.replay.menu.icon.ReplayIconMenu;
import org.bukkit.inventory.ItemStack;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayIconButton extends Button {

    private final SavedReplayDraft draft;

    public ReplayIconButton(SavedReplayDraft draft) {
        this.draft = draft;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA + "Icon";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.singletonList(ChatColor.GRAY + "Click to choose an icon.");
    }

    @Override
    public Material getMaterial(Player player) {
        return draft.getIcon().getType();
    }

    @Override
    public ItemStack getButtonItem(Player player) {
        return ReplayMenus.item(getMaterial(player), draft.getIcon().getDurability(), getName(player),
            getDescription(player).toArray(new String[0]));
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            new ReplayIconMenu(draft).openMenu(player);
        });
    }
}

