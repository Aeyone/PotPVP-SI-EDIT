package net.frozenorb.potpvp.duel;

import net.frozenorb.potpvp.arena.ArenaSchematic;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.party.Party;
import net.frozenorb.potpvp.party.PartyLang;
import net.frozenorb.qlib.util.UUIDUtils;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * Duel chat messages, styled consistently with PartyLang.
 * Supports Spigot's legacy Bungee chat component API (Minecraft 1.7.10).
 */
public final class DuelLang {

    private static final TextComponent DUEL_PREFIX = colored("Duel > ", ChatColor.AQUA);

    static {
        DUEL_PREFIX.setBold(true);
    }

    private DuelLang() {
    }

    public static TextComponent error(String message) {
        TextComponent result = start();
        add(result, message, ChatColor.RED);
        return result;
    }

    public static TextComponent alreadyInvited(String targetName, boolean party, KitType kitType) {
        TextComponent result = start();
        add(result, "You have already invited ", ChatColor.YELLOW);
        add(result, targetName + (party ? "'s Party" : ""), ChatColor.DARK_AQUA);
        add(result, " to a ", ChatColor.YELLOW);
        addKit(result, kitType);
        add(result, " duel.", ChatColor.YELLOW);
        return result;
    }

    public static TextComponent inviteSent(String targetName, boolean party, KitType kitType,
                                           ArenaSchematic arena, String arenaType) {
        TextComponent result = start();
        add(result, "Successfully sent a ", ChatColor.YELLOW);
        addKit(result, kitType);
        add(result, " duel invite to ", ChatColor.YELLOW);
        add(result, targetName + (party ? "'s Party" : ""), ChatColor.DARK_AQUA);
        addArenaSuffix(result, arena, arenaType);
        return result;
    }

    public static TextComponent playerInviteReceived(String senderName, KitType kitType,
                                                      ArenaSchematic arena, String arenaType) {
        return inviteReceived(
            colored(senderName, ChatColor.DARK_AQUA), senderName, kitType, arena, arenaType,
            false, 1, true
        );
    }

    /**
     * Party members see the invite; only the leader gets a clickable Accept action.
     */
    public static TextComponent partyInviteReceived(Party senderParty, String acceptSenderName,
                                                     KitType kitType, ArenaSchematic arena,
                                                     String arenaType, boolean canAccept) {
        String leaderName = UUIDUtils.name(senderParty.getLeader());
        TextComponent partyName = colored(
            leaderName + "'s Party (" + senderParty.getMembers().size() + ")", ChatColor.DARK_AQUA
        );
        partyName.setHoverEvent(PartyLang.hoverablePreviewTooltip(senderParty));
        return inviteReceived(
            partyName, acceptSenderName, kitType, arena, arenaType,
            true, senderParty.getMembers().size(), canAccept
        );
    }

    private static TextComponent inviteReceived(TextComponent inviter, String acceptSenderName,
                                                 KitType kitType, ArenaSchematic arena,
                                                 String arenaType, boolean party, int partySize,
                                                 boolean canAccept) {
        TextComponent result = start();
        result.addExtra(inviter);
        add(result, " invited you to a ", ChatColor.YELLOW);
        addKit(result, kitType);
        add(result, " duel", ChatColor.YELLOW);
        addArenaSuffix(result, arena, arenaType);
        add(result, " ", ChatColor.YELLOW);

        if (canAccept) {
            TextComponent accept = colored("[Accept]", ChatColor.GREEN);
            accept.setClickEvent(new ClickEvent(
                ClickEvent.Action.RUN_COMMAND, "/accept " + acceptSenderName
            ));
            accept.setHoverEvent(new HoverEvent(
                HoverEvent.Action.SHOW_TEXT,
                new ComponentBuilder("Click to accept this duel").color(ChatColor.GREEN).create()
            ));
            result.addExtra(accept);
            add(result, " ", ChatColor.YELLOW);
        }
        return result;
    }


    private static void addArenaSuffix(TextComponent result, ArenaSchematic arena, String arenaType) {
        if (isRandom(arena, arenaType)) {
            add(result, ".", ChatColor.YELLOW);
        } else {
            add(result, " on arena ", ChatColor.YELLOW);
            add(result, arena.getName(), ChatColor.DARK_AQUA);
            add(result, ".", ChatColor.YELLOW);
        }
    }

    private static boolean isRandom(ArenaSchematic arena, String arenaType) {
        return arena == null || "RANDOM".equals(arenaType);
    }

    private static void addKit(TextComponent result, KitType kitType) {
        for (BaseComponent component : TextComponent.fromLegacyText(kitType.getColoredDisplayName())) {
            result.addExtra(component);
        }
    }

    private static TextComponent start() {
        TextComponent result = new TextComponent("");
        result.addExtra(new TextComponent(DUEL_PREFIX));
        return result;
    }

    private static void add(TextComponent result, String message, ChatColor color) {
        result.addExtra(colored(message, color));
    }

    private static TextComponent colored(String text, ChatColor color) {
        TextComponent component = new TextComponent(text);
        component.setColor(color);
        return component;
    }
}
