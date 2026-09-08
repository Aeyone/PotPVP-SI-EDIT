package net.frozenorb.potpvp.replay.menu.match;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayWatchButton extends Button {

    private final String id;

    public ReplayWatchButton(String id) {
        this.id = id;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA.toString() + ChatColor.BOLD + "Watch Replay";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.EYE_OF_ENDER;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            PotPvPSI.getInstance().getReplayService().menus().watch(player, id);
        });
    }
}

