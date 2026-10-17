package net.frozenorb.potpvp.postmatchinv;

import net.frozenorb.potpvp.PotPvPLang;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.match.MatchTeam;
import net.frozenorb.qlib.util.UUIDUtils;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import lombok.experimental.UtilityClass;

@UtilityClass
public final class PostMatchInvLang {

    public static final String LINE = ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "-----------------------------------------------------";
    static final String INVENTORY_HEADER = ChatColor.GOLD + "Post-Match Inventories " + ChatColor.GRAY + "(click name to view)";

    private static final String WINNER = PotPvPLang.LEFT_ARROW + ChatColor.GREEN + "Winner: " + ChatColor.GRAY;
    private static final String LOSER = PotPvPLang.LEFT_ARROW + ChatColor.RED + "Loser: " + ChatColor.GRAY;
    private static final String PARTICIPANTS = PotPvPLang.LEFT_ARROW + ChatColor.GREEN + "Participants: ";

    private static final TextComponent COMMA_COMPONENT = new TextComponent(", ");

    static {
        COMMA_COMPONENT.setColor(ChatColor.YELLOW);
    }

    static Object[] gen1v1PlayerInvs(UUID winner, UUID loser, String matchID) {
        return new Object[] {
            new TextComponent[] {
                new TextComponent(WINNER),
                clickToViewLine(winner, matchID),
            },
            new TextComponent[] {
                new TextComponent(LOSER),
                clickToViewLine(loser, matchID)
            }
        };
    }

    // when viewing a 2 team match as a spectator
    static Object[] genSpectatorInvs(MatchTeam winner, MatchTeam loser, String matchID) {
        return genSpectatorInvs(winner.getAllMembers(), loser.getAllMembers(), matchID);
    }

    static Object[] genSpectatorInvs(Set<UUID> winner, Set<UUID> loser, String matchID) {
        return new Object[] {
            clickToViewLine(winner, matchID, new TextComponent(WINNER)),
            clickToViewLine(loser, matchID, new TextComponent(LOSER)),
        };
    }

    // when viewing a 2 team match as a participant
    static Object[] genTeamInvs(MatchTeam viewer, MatchTeam winner, MatchTeam loser, String matchID) {
        return new Object[] {
            clickToViewLine(winner.getAllMembers(), matchID, new TextComponent(WINNER)),
            clickToViewLine(loser.getAllMembers(), matchID, new TextComponent(LOSER)),
        };
    }

    // when viewing a non-2 team match from any perspective
    static Object[] genGenericInvs(Collection<MatchTeam> teams, String matchID) {
        Set<UUID> members = teams.stream()
            .flatMap(t -> t.getAllMembers().stream())
            .collect(Collectors.toSet());

        return genGenericMembers(members, matchID);
    }

    static Object[] genGenericMembers(Set<UUID> members, String matchID) {
        return new Object[] {
            clickToViewLine(members, matchID, new TextComponent(PARTICIPANTS))
        };
    }

    private static TextComponent clickToViewLine(UUID member, String matchID) {
        String memberName = UUIDUtils.name(member);
        TextComponent component = new TextComponent();

        component.setText(memberName);
        component.setColor(ChatColor.YELLOW);
        component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new ComponentBuilder(ChatColor.GREEN + "Click to view inventory of " + PotPvPSI.getInstance().dominantColor + memberName).create()));
        component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/_ " + matchID + " " + memberName));

        return component;
    }

    private static TextComponent[] clickToViewLine(Set<UUID> members, String matchID, TextComponent prefix) {
        List<TextComponent> components = new ArrayList<>();

        components.add(prefix);
        for (UUID member : members) {
            components.add(clickToViewLine(member, matchID));
            components.add(COMMA_COMPONENT);
        }

        if (!components.isEmpty()) components.remove(components.size() - 1); // remove trailing comma
        return components.toArray(new TextComponent[components.size()]);
    }


}
