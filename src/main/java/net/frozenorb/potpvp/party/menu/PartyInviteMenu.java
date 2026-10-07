package net.frozenorb.potpvp.party.menu;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.bot.BotPendingData;
import net.frozenorb.potpvp.bot.BotPendingManager;
import net.frozenorb.potpvp.duel.menu.BotDuelButton;
import net.frozenorb.potpvp.party.Party;
import net.frozenorb.potpvp.party.command.PartyInfoCommand;
import net.frozenorb.potpvp.party.command.PartyInviteCommand;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.pagination.PaginatedMenu;
import net.frozenorb.qlib.util.UUIDUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.*;
import java.util.List;

import static org.bukkit.ChatColor.*;

public class PartyInviteMenu extends PaginatedMenu {

    private final Party party;

    public PartyInviteMenu(Party party) {
        this.party = party;
        setAutoUpdate(true);
        setPlaceholder(true);
    }

    @Override
    public String getPrePaginatedTitle(Player player) {
        String leaderName = UUIDUtils.name(party.getLeader());
        return AQUA.toString() + BOLD + leaderName + AQUA + "'s Party";
    }

    @Override
    public Map<Integer, Button> getGlobalButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(4, new Button() {
            @Override
            public String getName(Player player) {
                return AQUA + "Party Info";
            }

            @Override
            public List<String> getDescription(Player player) {
                List<String> description = new ArrayList<>();
                description.add("");
                description.add(GREEN + "Click to view");
                return description;
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.NETHER_STAR;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType) {
                player.closeInventory();
                PartyInfoCommand.partyInfo(player, player);
            }

        });
        return buttons;
    }

    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        int index = 0;
        for (Player target : PotPvPSI.getInstance().getServer().getOnlinePlayers()) {
            if (PotPvPSI.getInstance().getPartyHandler().hasParty(target)
                || PotPvPSI.getInstance().getBotManager().isBot(target.getName())) continue;
            buttons.put(index ++, new Button() {
                @Override
                public String getName(Player player) {
                    return AQUA + target.getName();
                }

                @Override
                public List<String> getDescription(Player player) {
                    List<String> description = new ArrayList<>();
                    description.add("");
                    description.add(GREEN + "Click to invite");
                    return description;
                }

                @Override
                public Material getMaterial(Player player) {
                    return Material.SKULL_ITEM;
                }
                @Override
                public byte getDamageValue(Player player) {
                    return 3;
                }

                @Override
                public void clicked(Player player, int slot, ClickType clickType) {
                    if (!checkLeader(player)) return;
                    Player currentTarget = Bukkit.getPlayer(target.getUniqueId());
                    if (currentTarget == null || !currentTarget.isOnline()) {
                        Button.playFail(player);
                        player.sendMessage(RED + "This player is no longer online.");
                        return;
                    }
                    Button.playNeutral(player);
                    PartyInviteCommand.partyInvite(player, currentTarget);
                }
            });
        }
        List<String> botNames = new ArrayList<>(PotPvPSI.getInstance().getBotConfig().getBotNames());
        Collections.sort(botNames, String.CASE_INSENSITIVE_ORDER);

        // Pagination counts map entries, so include the padding in the page size.
        if (!botNames.isEmpty()) {
            while (index % 9 != 0) {
                buttons.put(index++, Button.placeholder(Material.STAINED_GLASS_PANE, (byte) 15, " "));
            }
        }

        for (String botName : botNames) {
            buttons.put(index ++, new BotDuelButton(botName) {
                    @Override
                    public List<String> getDescription(Player player) {
                        List<String> description = new ArrayList<>();
                        description.add("");
                        BotPendingManager pendingManager = PotPvPSI.getInstance().getBotPendingManager();
                        Player bot = Bukkit.getPlayerExact(botName);
                        BotPendingData pending = pendingManager.getPending(botName);
                        if (bot != null && party.isMember(bot.getUniqueId())
                            && PotPvPSI.getInstance().getBotManager().isBot(botName)) {
                            description.add(RED + "Click to kick");
                        } else if (pending != null && pending.party == party) {
                            description.add(YELLOW + "Loading... Click to cancel");
                        } else if (pendingManager.isNameReserved(botName)) {
                            description.add(RED + "Already active or loading");
                        } else {
                            String error = pendingManager.getPartyJoinError(player, party, null);
                            description.add(error == null ? GREEN + "Click to invite" : RED + error);
                        }
                        return description;
                    }

                    @Override
                    public void clicked(Player player, int slot, ClickType clickType) {
                        if (!checkLeader(player)) return;
                        BotPendingManager pendingManager = PotPvPSI.getInstance().getBotPendingManager();
                        Player target = Bukkit.getPlayerExact(botName);
                        BotPendingData pending = pendingManager.getPending(botName);
                        if (target != null && party.isMember(target.getUniqueId())
                            && PotPvPSI.getInstance().getBotManager().isBot(botName)) {
                            Button.playNeutral(player);
                            party.kick(target);
                            PotPvPSI.getInstance().getBotManager().delBot(botName);
                        } else if (pending != null && pending.party == party) {
                            Button.playNeutral(player);
                            pendingManager.cancelPartyJoin(botName, pending, "Bot invitation cancelled.");
                        } else {
                            Button.playNeutral(player);
                            pendingManager.prepareJoinParty(player, botName, party);
                        }
                    }
            });
        }
        return buttons;
    }

    private boolean checkLeader(Player player) {
        if (PotPvPSI.getInstance().getBotPendingManager().isPartyLeader(player, party)) return true;
        Button.playFail(player);
        player.sendMessage(RED + "You are no longer the leader of this party.");
        player.closeInventory();
        return false;
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 9 * 6;
    }

    @Override
    public int getMaxItemsPerPage(Player player) {
        return 9 * 5;
    }

}
