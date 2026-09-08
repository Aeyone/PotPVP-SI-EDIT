package net.frozenorb.potpvp.replay.menu.speed;

import java.util.Collections;
import java.util.List;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.playback.ReplaySession;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplaySpeedButton extends Button {

    private final ReplaySession session;
    private final double speed;

    public ReplaySpeedButton(ReplaySession session, double speed) {
        this.session = session;
        this.speed = speed;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA + Double.toString(speed) + "x";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.WATCH;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            if (PotPvPSI.getInstance().getReplayService().playback().session(player) == session) {
                session.speed(speed);
                player.closeInventory();
                PotPvPSI.getInstance().getReplayService().menus().hotbar(player);
            }
        });
    }
}
