package net.frozenorb.potpvp.tab;

import com.google.common.collect.Sets;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.elo.EloHandler;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.party.Party;
import net.frozenorb.qlib.tab.TabLayout;
import net.frozenorb.qlib.util.PlayerUtils;
import net.frozenorb.qlib.util.UUIDUtils;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

final class LobbyLayoutProvider implements BiConsumer<Player, TabLayout> {

    @Override
    public void accept(Player player, TabLayout tabLayout) {
        Party party = PotPvPSI.getInstance().getPartyHandler().getParty(player);

        int cur = 3;

        if (party != null) {
            tabLayout.set(1, cur ++, ChatColor.BLUE.toString() + ChatColor.BOLD + "Your Party");

            int x = 0;

            for (UUID member : getOrderedMembers(player, party)) {
                int ping = PotPvPLayoutProvider.getPingOrDefault(member);
                String suffix = member == party.getLeader() ? ChatColor.GRAY + "*" : "";
                String displayName = ChatColor.BLUE + UUIDUtils.name(member) + suffix;

                tabLayout.set(x++, cur, displayName, ping);

                if (x == 3 && cur == PotPvPLayoutProvider.MAX_TAB_Y) {
                    break;
                }

                if (x == 3) {
                    x = 0;
                    cur++;
                }
            }
            if (x != 0) cur ++;
            cur ++;
        }

        tabLayout.set(1, cur ++, PotPvPSI.getInstance().getDominantColor().toString() + ChatColor.BOLD + "Online Players");

        int x = 0;

        for (Player p : Bukkit.getServer().getOnlinePlayers()) {
            tabLayout.set(x++, cur, p.getDisplayName(), PlayerUtils.getPing(p));

            if (x == 3) {
                x = 0;
                cur++;
            }
        }
    }

    // player first, leader next, then all other members
    private Set<UUID> getOrderedMembers(Player viewer, Party party) {
        Set<UUID> orderedMembers = Sets.newSetFromMap(new LinkedHashMap<>());
        UUID leader = party.getLeader();

        orderedMembers.add(viewer.getUniqueId());

        // if they're the leader we don't display them twice
        if (viewer.getUniqueId() != leader) {
            orderedMembers.add(leader);
        }

        for (UUID member : party.getMembers()) {
            // don't display the leader or the viewer again
            if (member == leader || member == viewer.getUniqueId()) {
                continue;
            }

            orderedMembers.add(member);
        }

        return orderedMembers;
    }

}