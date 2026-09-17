package net.frozenorb.potpvp.replay.command;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.qlib.command.Command;
import net.frozenorb.qlib.command.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ReplayAcceptCommand {

    @Command(names = {"replay accept"}, permission = "")
    public static void replayAccept(Player sender, @Param(name = "player") Player target) {
        ReplayService replayService = PotPvPSI.getInstance().getReplayService();
        if (replayService == null) {
            sender.sendMessage(ChatColor.RED + "Replays are currently unavailable.");
            return;
        }

        try {
            replayService.acceptInvite(sender, target);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            sender.sendMessage(ChatColor.RED + ex.getMessage());
        }
    }
}
