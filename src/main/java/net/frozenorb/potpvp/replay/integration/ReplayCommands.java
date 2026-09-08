package net.frozenorb.potpvp.replay.integration;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.qlib.command.Command;
import net.frozenorb.qlib.command.Param;
import org.bukkit.entity.Player;

public final class ReplayCommands {
    private ReplayCommands() { }
    @Command(names = {"replay"}, permission = "")
    public static void replay(Player player, @Param(name = "matchId") String id) {
        ReplayMenus.safe(player, () -> {
            ReplayService service = PotPvPSI.getInstance().getReplayService();
            if (service == null) throw new IllegalStateException("Replays are unavailable. Please contact an administrator.");
            service.menus().watch(player, id);
        });
    }
}
