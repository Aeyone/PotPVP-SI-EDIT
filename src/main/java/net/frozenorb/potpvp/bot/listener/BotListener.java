package net.frozenorb.potpvp.bot.listener;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.bot.BotPendingManager;
import net.frozenorb.potpvp.bot.BotPendingData;
import net.frozenorb.potpvp.bot.BotPendingType;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.party.event.PartyDisbandEvent;
import net.frozenorb.potpvp.party.event.PartyMemberKickEvent;
import net.frozenorb.potpvp.party.event.PartyMemberLeaveEvent;
import net.frozenorb.potpvp.queue.MatchQueue;
import net.frozenorb.potpvp.queue.MatchQueueEntry;
import net.frozenorb.potpvp.queue.QueueHandler;
import net.frozenorb.potpvp.util.Skin;
import net.frozenorb.potpvp.util.SkinUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Set;
import java.util.UUID;
import java.util.Map;

import static net.frozenorb.potpvp.duel.command.AcceptCommand.accept;
import static net.frozenorb.potpvp.duel.command.DuelCommand.duel;
import static net.frozenorb.potpvp.duel.command.DuelCommand.getRandomArenaSchematic;

public class BotListener implements Listener {

    @EventHandler
    public void onPlayerLogin(PlayerLoginEvent event) {
        Player player = event.getPlayer();
        if (!PotPvPSI.getInstance().getBotManager().getList().contains(player.getName())) {
            return;
        }

        Skin cached = Skin.getCachedSkin(player.getName());
        if (cached != null) {
            SkinUtils.setSkin(player, cached);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        BotPendingManager botPendingManager = PotPvPSI.getInstance().getBotPendingManager();
        BotPendingData botPendingData = botPendingManager.getPending(player.getName());
        if (botPendingData == null) {
            return;
        }

        if (botPendingData.pendingType == BotPendingType.JOIN_PARTY) {
            // Let all login listeners finish initializing the bot before changing its party/inventory.
            Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> botPendingManager.completePartyJoin(player, botPendingData));
            return;
        }

        Player target = botPendingData.target;
        KitType kitType = botPendingData.kitType;
        Set<String> allArenas = botPendingData.allArenas;

        switch (botPendingData.pendingType) {
            case DUEL: {
                if (allArenas == null || allArenas.isEmpty()) {
                    duel(target, player, kitType);
                } else {
                    duel(target, player, kitType, getRandomArenaSchematic(allArenas), allArenas.size() == 1 ? "EXACT" : "RANDOM");
                }
                accept(player, target);
                break;
            }
            case QUEUE: {
                QueueHandler queueHandler = PotPvPSI.getInstance().getQueueHandler();
                MatchQueueEntry targetEntry = queueHandler.getQueueEntry(target.getUniqueId());
                if (targetEntry != null) {
                    MatchQueue queue = targetEntry.getQueue();
                    queueHandler.joinQueue(player, queue.getKitType(), false, target.getUniqueId());
                }
                break;
            }
            default:{}
        }
        botPendingManager.getPendingBot().remove(player.getName());

        Bukkit.getScheduler().runTaskLater( PotPvPSI.getInstance(), ()-> {
            if (!PotPvPSI.getInstance().getMatchHandler().isPlayingMatch(player)) {
                PotPvPSI.getInstance().getBotManager().delBot(player.getName());
            }
        }, 20L * 5);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyDisband(PartyDisbandEvent event) {
        PotPvPSI.getInstance().getBotPendingManager().cancelPartyJoins(event.getParty());
        for (UUID member : event.getParty().getMembers()) {
            Player player = Bukkit.getPlayer(member);
            if (player != null) removePartyBotLater(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyMemberLeave(PartyMemberLeaveEvent event) {
        PotPvPSI.getInstance().getBotPendingManager().cancelPartyJoins(event.getMember());
        removePartyBotLater(event.getMember());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPartyMemberKick(PartyMemberKickEvent event) {
        PotPvPSI.getInstance().getBotPendingManager().cancelPartyJoins(event.getMember());
        removePartyBotLater(event.getMember());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        PotPvPSI.getInstance().getBotPendingManager().cancelPartyJoins(event.getPlayer());
        removePartyBotLater(event.getPlayer());
    }

    private void removePartyBotLater(Player bot) {
        if (!PotPvPSI.getInstance().getBotManager().isBot(bot.getName())) return;
        Map<String, Object> settings = PotPvPSI.getInstance().getBotManager().getSettings(bot.getName());
        // Disband/leave events run inside Party's mutation; do not recursively kick there.
        Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
            if (PotPvPSI.getInstance().getBotManager().getSettings(bot.getName()) != settings) return;
            Player current = Bukkit.getPlayerExact(bot.getName());
            if (current != null && current != bot) return;
            if (PotPvPSI.getInstance().getPartyHandler().getParty(bot) == null) {
                PotPvPSI.getInstance().getBotManager().delBot(bot.getName());
            }
        });
    }
}
