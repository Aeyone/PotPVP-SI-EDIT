package net.frozenorb.potpvp.replay.command;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.qlib.command.Command;
import net.frozenorb.qlib.command.Param;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class ReplayInviteCommand {

    @Command(names = {"replay invite"}, permission = "")
    public static void replayInvite(Player sender, @Param(name = "player") Player target) {
        ReplayService replayService = PotPvPSI.getInstance().getReplayService();
        if (replayService == null) {
            sender.sendMessage(ChatColor.AQUA  +ChatColor.BOLD.toString() + "Replay > " + ChatColor.RED + "Replays are currently unavailable.");
            return;
        }

        try {
            replayService.invite(sender, target);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            sender.sendMessage(ChatColor.AQUA  +ChatColor.BOLD.toString() + "Replay > " + ChatColor.RED + ex.getMessage());
        }
    }
}
