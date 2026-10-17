package net.frozenorb.potpvp.lobby.menu;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.kit.menu.kits.KitsMenu;
import net.frozenorb.potpvp.kittype.menu.select.SelectKitTypeMenu;
import net.frozenorb.potpvp.lobby.LobbyHandler;
import net.frozenorb.potpvp.lobby.menu.statistics.StatisticsMenu;
import net.frozenorb.potpvp.setting.menu.SettingsMenu;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.bukkit.ChatColor.*;

public class LobbyMenu extends Menu {

    public LobbyMenu() {
        super(PotPvPSI.getInstance().dominantColor + "Menu");
        setPlaceholder(true);
        setAutoUpdate(true);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        buttons.put(10, new Button() {
            @Override
            public String getName(Player player) {
                return LIGHT_PURPLE.toString() + BOLD + "Statistics";
            }

            @Override
            public List<String> getDescription(Player player) {
                return Collections.emptyList();
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.EMERALD;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType) {
                playNeutral(player);
                new StatisticsMenu(player.getUniqueId()).openMenu(player);
            }
        });

        int index = 13;

        if (Bukkit.getPluginManager().isPluginEnabled("NoteBlockPlayer")) {
            index = 14;
            buttons.put(12, new Button() {
                @Override
                public String getName(Player player) {
                    return GREEN.toString() + BOLD + "Music";
                }
                @Override
                public List<String> getDescription(Player player) {
                    return Collections.emptyList();
                }
                @Override
                public Material getMaterial(Player player) {
                    return Material.NOTE_BLOCK;
                }
                @Override
                public void clicked(Player player, int slot, ClickType clickType) {
                    playNeutral(player);
                    player.performCommand("music");
                }
            });
        }

        buttons.put(index, new Button() {
            @Override
            public String getName(Player player) {
                return YELLOW.toString() + BOLD + "Kit Editor";
            }

            @Override
            public List<String> getDescription(Player player) {
                return Collections.emptyList();
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.BOOK;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType) {
                playNeutral(player);
                LobbyHandler lobbyHandler = PotPvPSI.getInstance().getLobbyHandler();

                if (lobbyHandler.isInLobby(player)) {
                    new SelectKitTypeMenu(kitType -> {
                        new KitsMenu(kitType).openMenu(player);
                    },  YELLOW + "Select a kit to edit...").openMenu(player);
                }
            }
        });
        buttons.put(16, new Button() {
            @Override
            public String getName(Player player) {
                return GOLD.toString() + BOLD + "Settings";
            }

            @Override
            public List<String> getDescription(Player player) {
                return Collections.emptyList();
            }

            @Override
            public Material getMaterial(Player player) {
                return Material.PAINTING;
            }

            @Override
            public void clicked(Player player, int slot, ClickType clickType) {
                playNeutral(player);
                new SettingsMenu().openMenu(player);
            }
        });
        return buttons;
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return 9 * 3;
    }
}
