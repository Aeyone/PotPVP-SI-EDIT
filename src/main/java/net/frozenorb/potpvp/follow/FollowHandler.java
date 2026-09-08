package net.frozenorb.potpvp.follow;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.follow.listener.FollowGeneralListener;
import net.frozenorb.potpvp.match.Match;
import net.frozenorb.potpvp.match.MatchHandler;
import net.frozenorb.potpvp.match.MatchState;
import net.frozenorb.potpvp.util.InventoryUtils;
import net.frozenorb.potpvp.util.VisibilityUtils;
import net.frozenorb.qlib.nametag.FrozenNametagHandler;
import net.frozenorb.qlib.util.UUIDUtils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class FollowHandler {

    // (follower -> target)
    private final Map<UUID, UUID> followingData = new ConcurrentHashMap<>();

    public FollowHandler() {
        Bukkit.getPluginManager().registerEvents(new FollowGeneralListener(this), PotPvPSI.getInstance());
    }

    public Optional<UUID> getFollowing(Player player) {
        return Optional.ofNullable(followingData.get(player.getUniqueId()));
    }

    public void startFollowing(Player player, Player target) {
        net.frozenorb.potpvp.replay.ReplayService replay = PotPvPSI.getInstance().getReplayService();
        if (replay != null && replay.busy(target.getUniqueId())) {
            net.frozenorb.potpvp.replay.playback.ReplaySession session = replay.playback().session(target);
            if (session == null) { player.sendMessage(ChatColor.YELLOW + "That player is loading a replay. Please try again shortly."); return; }
            try { player.closeInventory(); replay.join(player, session); }
            catch (RuntimeException ex) { player.sendMessage(ChatColor.RED + "Could not join the replay: " + ex.getMessage()); return; }
            followingData.put(player.getUniqueId(), target.getUniqueId());
            player.sendMessage(ChatColor.BLUE + "Now following " + ChatColor.YELLOW + target.getName() + ChatColor.BLUE + " in a shared replay. Exit with /unfollow or your hotbar.");
            return;
        }
        followingData.put(player.getUniqueId(), target.getUniqueId());
        player.sendMessage(ChatColor.BLUE + "Now following " + ChatColor.YELLOW + target.getName() + ChatColor.BLUE + ", exit with /unfollow.");

        MatchHandler matchHandler = PotPvPSI.getInstance().getMatchHandler();
        Match targetMatch = matchHandler.getMatchPlayingOrSpectating(target);

        if (targetMatch != null && targetMatch.getState() != MatchState.ENDING) {
            targetMatch.addSpectator(player, target);
        } else {
            InventoryUtils.resetInventoryDelayed(player);
            VisibilityUtils.updateVisibility(player);
            FrozenNametagHandler.reloadOthersFor(player);

            player.teleport(target);
        }
    }

    public void stopFollowing(Player player) {
        if (player == null) return;
        UUID prevTarget = followingData.remove(player.getUniqueId());

        if (prevTarget != null) {
            player.sendMessage(ChatColor.BLUE + "Stopped following " + ChatColor.YELLOW + UUIDUtils.name(prevTarget) + ChatColor.BLUE + ".");
            InventoryUtils.resetInventoryDelayed(player);
            VisibilityUtils.updateVisibility(player);
            FrozenNametagHandler.reloadOthersFor(player);
        }
    }

    public Set<UUID> getFollowers(Player player) {
        Set<UUID> followers = new HashSet<>();
        if (player == null) return followers;

        followingData.forEach((follower, followed) -> {
            if (followed.equals(player.getUniqueId())) {
                followers.add(follower);
            }
        });

        return followers;
    }

}
