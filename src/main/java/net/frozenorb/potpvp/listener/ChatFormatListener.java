package net.frozenorb.potpvp.listener;

import net.frozenorb.potpvp.PotPvPSI;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import net.frozenorb.potpvp.match.Match;

/**
 * Applies rank prefixes, if they exist.
 * Copied from https://github.com/FrozenOrb/qHub/blob/master/src/main/java/net/frozenorb/qhub/listener/BasicListener.java#L103
 */
public final class ChatFormatListener implements Listener {

    @EventHandler
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String s = event.getMessage();

        Match match = PotPvPSI.getInstance().getMatchHandler().getMatchPlaying(player);
        if (match != null && PotPvPSI.getInstance().getReplayService() != null) {
            PotPvPSI.getInstance().getReplayService().recordings().message(
                    match,
                PotPvPSI.getInstance().getDominantColor() + "[Replay] " +
                    ChatColor.WHITE + (player.isOp() ? ChatColor.ITALIC : "") + player.getName() +
                    ChatColor.RESET + ": " +
                    ChatColor.GRAY + s
            );
        }
        // if (player.hasMetadata("HydrogenPrefix")) {
        //     String prefix = player.getMetadata("HydrogenPrefix").get(0).asString();
        //     event.setFormat(prefix + "%s: %s");
        // } else {
        //     event.setFormat("%s: %s");
        // }
        
    }

}