package net.frozenorb.potpvp.replay.command;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.qlib.command.Command;
import net.frozenorb.qlib.command.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ReplayCommand {

    @Command(names = {"replay"}, permission = "")
    public static void replay(Player sender, @Param(name = "matchId") String matchId) {
        ReplayService replayService = PotPvPSI.getInstance().getReplayService();
        if (replayService == null) {
            sender.sendMessage(ChatColor.RED + "Replays are currently unavailable.");
            return;
        }

        try {
            replayService.menus().watch(sender, matchId);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            sender.sendMessage(ChatColor.RED + ex.getMessage());
        }
    }
}
