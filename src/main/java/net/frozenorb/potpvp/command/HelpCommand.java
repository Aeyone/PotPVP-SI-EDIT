package net.frozenorb.potpvp.command;

import com.google.common.collect.ImmutableList;

import net.frozenorb.potpvp.PotPvPLang;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.match.MatchHandler;
import net.frozenorb.qlib.command.Command;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Generic /help command, changes message sent based on if sender is playing in
 * or spectating a match.
 */
public final class HelpCommand {

    private static final List<String> HELP_MESSAGE_HEADER = ImmutableList.of(
        PotPvPSI.getInstance().getDominantColor() + PotPvPLang.LONG_LINE,
        "§d§lHelp: "
    );

    private static final List<String> HELP_MESSAGE = ImmutableList.of(
        "§9Common Commands:",
        "§e/duel §7- Select a bot player to a duel",
        "§e/duel <player> §7- Challenge a player to a duel",
        "§e/party invite <player> §7- Invite a player to a party",
        "§e/party help §7- Information on party commands",
        "§e/spectate <player> §7- Spectate a player in a match",
        "",
        "§9Other Commands:",
        "§e/follow <player> §7- Follow a player's movements",
        "§e/music §7- Listen to music",
        "§e/report <player> <reason> §7- Report a player for violating the rules",
        "§e/request <message> §7- Request assistance from a staff member"
    );

    private static final List<String> HELP_MESSAGE_FOOTER = ImmutableList.of(
        "",
        "§9Server Information:",
        "§eServer IP §7- §dmc.pokke.work",
        "§eTeamspeak §7- §dts.pokke.work",
        PotPvPSI.getInstance().getDominantColor() + PotPvPLang.LONG_LINE
    );

    @Command(names = {"help", "?", "halp", "helpme"}, permission = "")
    public static void help(Player sender) {
        HELP_MESSAGE_HEADER.forEach(sender::sendMessage);
        HELP_MESSAGE.forEach(sender::sendMessage);
        HELP_MESSAGE_FOOTER.forEach(sender::sendMessage);
    }

}
