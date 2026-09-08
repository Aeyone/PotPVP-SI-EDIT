package net.frozenorb.potpvp.replay.menu.record;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.frozenorb.potpvp.replay.menu.saved.SavedReplaysMenu;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class SavedReplaysButton extends Button {

    private final UUID target;

    public SavedReplaysButton(UUID target) {
        this.target = target;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GREEN.toString() + ChatColor.BOLD + "Saved Replays";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.CHEST;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            new SavedReplaysMenu(target).openMenu(player);
        });
    }
}

