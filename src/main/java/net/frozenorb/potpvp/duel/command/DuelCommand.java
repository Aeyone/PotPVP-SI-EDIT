package net.frozenorb.potpvp.duel.command;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.arena.ArenaSchematic;
import net.frozenorb.potpvp.arena.menu.select.SelectArenaMenu;
import net.frozenorb.potpvp.duel.DuelHandler;
import net.frozenorb.potpvp.duel.DuelInvite;
import net.frozenorb.potpvp.duel.DuelLang;
import net.frozenorb.potpvp.duel.PartyDuelInvite;
import net.frozenorb.potpvp.duel.PlayerDuelInvite;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.kittype.menu.select.SelectKitTypeMenu;
import net.frozenorb.potpvp.lobby.LobbyHandler;
import net.frozenorb.potpvp.party.Party;
import net.frozenorb.potpvp.party.PartyHandler;
import net.frozenorb.potpvp.setting.Setting;
import net.frozenorb.potpvp.setting.SettingHandler;
import net.frozenorb.potpvp.validation.PotPvPValidation;
import net.frozenorb.qlib.command.Command;
import net.frozenorb.qlib.command.Param;
import net.frozenorb.qlib.command.Type;
import net.frozenorb.qlib.qLib;
import net.frozenorb.qlib.util.UUIDUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public final class DuelCommand {

    @Command(names = {"duel", "1v1"}, permission = "")
    public static void duel(Player sender, @Type(DuelTargetParameterType.class) @Param(name = "player", defaultValue = DuelTargetParameterType.BOT_MENU_SENTINEL) Player target) {
        if (sender == target) {
            sender.spigot().sendMessage(DuelLang.error("You can't duel yourself!"));
            return;
        }

        PartyHandler partyHandler = PotPvPSI.getInstance().getPartyHandler();
        LobbyHandler lobbyHandler = PotPvPSI.getInstance().getLobbyHandler();
        SettingHandler settingHandler = PotPvPSI.getInstance().getSettingHandler();

        Party senderParty = partyHandler.getParty(sender);
        Party targetParty = partyHandler.getParty(target);

        if (senderParty != null && targetParty != null) {
            // Party vs party.
            if (!PotPvPValidation.canSendDuel(senderParty, targetParty, sender)) {
                return;
            }

            new SelectKitTypeMenu(kitType -> {
                sender.closeInventory();

                // Re-check parties because they may have changed while the menu was open.
                Party newSenderParty = partyHandler.getParty(sender);
                Party newTargetParty = partyHandler.getParty(target);

                if (newSenderParty != null && newTargetParty != null) {
                    if (newSenderParty.isLeader(sender.getUniqueId())) {
                        if (settingHandler.getSetting(sender, Setting.SELECT_MAP)) {
                            selectArena(sender, newSenderParty, newTargetParty, kitType);
                        } else {
                            duel(sender, newSenderParty, newTargetParty, kitType);
                        }
                    } else {
                        sender.spigot().sendMessage(DuelLang.error("You must be the party leader to send duel invites."));
                    }
                }
            }, "Select a kit type...").openMenu(sender);
        } else if (senderParty == null && targetParty == null) {
            // Player vs player.
            if (!PotPvPValidation.canSendDuel(sender, target)) {
                return;
            }

            if (target.hasPermission("potpvp.famous") && System.currentTimeMillis() - lobbyHandler.getLastLobbyTime(target) < 3_000) {
                sender.spigot().sendMessage(DuelLang.error(target.getName() + " just returned to the lobby, please wait a moment."));
                return;
            }

            new SelectKitTypeMenu(
                kitType -> {
                    sender.closeInventory();
                    if (settingHandler.getSetting(sender, Setting.SELECT_MAP)) {
                        selectArena(sender, target, kitType);
                    } else {
                        duel(sender, target, kitType);
                    }
                },
                "Select a kit type..."
            ).openMenu(sender);
        } else if (senderParty == null) {
            sender.spigot().sendMessage(DuelLang.error("You must create a party to duel " + target.getName() + "'s party."));
        } else {
            sender.spigot().sendMessage(DuelLang.error("You must leave your party to duel " + target.getName() + "."));
        }
    }

    public static void getArenas(Player sender, KitType kitType, Consumer<Set<String>> callback) {
        new SelectArenaMenu(
            kitType,
            arenas -> {
                sender.closeInventory();
                callback.accept(arenas);
            },
            "Select an arena..."
        ).openMenu(sender);
    }

    public static ArenaSchematic getRandomArenaSchematic(Set<String> allArenas) {
        String arenaName = new ArrayList<>(allArenas).get(qLib.RANDOM.nextInt(allArenas.size()));
        for (ArenaSchematic schematic : PotPvPSI.getInstance().getArenaHandler().getSchematics()) {
            if (schematic.getName().equals(arenaName)) {
                return schematic;
            }
        }
        return null;
    }

    public static void selectArena(Player sender, Player target, KitType kitType) {
        selectArena(sender, target, kitType, () -> { });
    }

    public static void selectArena(Player sender, Player target, KitType kitType, Runnable afterDuel) {
        getArenas(sender, kitType, allArenas -> {
            duel(sender, target, kitType, getRandomArenaSchematic(allArenas), allArenas.size() == 1 ? "EXACT" : "RANDOM");
            afterDuel.run();
        });
    }

    public static void selectArena(Player sender, Party senderParty, Party targetParty, KitType kitType) {
        getArenas(sender, kitType, allArenas -> {
            duel(sender, senderParty, targetParty, kitType, getRandomArenaSchematic(allArenas), allArenas.size() == 1 ? "EXACT" : "RANDOM");
        });
    }

    public static void duel(Player sender, Player target, KitType kitType) {
        duel(sender, target, kitType, null, "RANDOM");
    }

    public static void duel(Player sender, Player target, KitType kitType, ArenaSchematic arena, String type) {
        if (!PotPvPValidation.canSendDuel(sender, target)) {
            return;
        }

        DuelHandler duelHandler = PotPvPSI.getInstance().getDuelHandler();
        DuelInvite alreadySentInvite = duelHandler.findInvite(sender, target);

        if (alreadySentInvite != null) {
            if (alreadySentInvite.getKitType() == kitType) {
                sender.spigot().sendMessage(DuelLang.alreadyInvited(target.getName(), false, kitType));
                return;
            }
            // New kit: replace the old invite, so /accept gets the latest one.
            duelHandler.removeInvite(alreadySentInvite);
        }

        // Save first, so the clickable accept command can resolve this invite immediately.
        duelHandler.insertInvite(new PlayerDuelInvite(sender, target, kitType, arena));
        target.spigot().sendMessage(DuelLang.playerInviteReceived(sender.getName(), kitType, arena, type));
        sender.spigot().sendMessage(DuelLang.inviteSent(target.getName(), false, kitType, arena, type));
    }

    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType) {
        duel(sender, senderParty, targetParty, kitType, null, "RANDOM");
    }

    public static void duel(Player sender, Party senderParty, Party targetParty, KitType kitType, ArenaSchematic arena, String type) {
        if (!PotPvPValidation.canSendDuel(senderParty, targetParty, sender)) {
            return;
        }

        DuelHandler duelHandler = PotPvPSI.getInstance().getDuelHandler();
        String targetPartyLeader = UUIDUtils.name(targetParty.getLeader());
        DuelInvite alreadySentInvite = duelHandler.findInvite(senderParty, targetParty);

        if (alreadySentInvite != null) {
            if (alreadySentInvite.getKitType() == kitType) {
                sender.spigot().sendMessage(DuelLang.alreadyInvited(targetPartyLeader, true, kitType));
                return;
            }
            duelHandler.removeInvite(alreadySentInvite);
        }

        duelHandler.insertInvite(new PartyDuelInvite(senderParty, targetParty, kitType, arena));

        // Show the same formatted invite to all online members. Only their leader can accept.
        for (UUID memberId : targetParty.getMembers()) {
            Player member = Bukkit.getPlayer(memberId);
            if (member != null) {
                boolean canAccept = targetParty.isLeader(memberId);
                member.spigot().sendMessage(DuelLang.partyInviteReceived(
                    senderParty, sender.getName(), kitType, arena, type, canAccept
                ));
            }
        }

        sender.spigot().sendMessage(DuelLang.inviteSent(targetPartyLeader, true, kitType, arena, type));
    }
}
