package net.frozenorb.potpvp.postmatchinv.menu;

import com.google.common.collect.ImmutableList;
import java.util.List;
import java.util.function.Consumer;
import net.frozenorb.potpvp.lobby.menu.matchhistory.MatchHistoryMenu;
import net.frozenorb.potpvp.lobby.menu.statistics.StatisticsMenu;
import net.frozenorb.potpvp.postmatchinv.PostMatchPlayer;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class PostMatchProfileButton extends Button {

    private final PostMatchPlayer target;
    private final Consumer<Player> returnMenu;

    public PostMatchProfileButton(PostMatchPlayer target, Consumer<Player> returnMenu) {
        this.target = target;
        this.returnMenu = returnMenu;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.DARK_AQUA + "View " + target.getLastUsername() + "'s Profile";
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.BOOK;
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.WHITE + " View Match History " + ChatColor.GRAY + "(Left-Click)",
            ChatColor.WHITE + " View Total Stats " + ChatColor.GRAY + "(Shift-Click)"
        );
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        if (clickType.isShiftClick()) {
            Button.playNeutral(player);
            new StatisticsMenu(target.getPlayerUuid()).withReturn(returnMenu).openMenu(player);
        } else if (clickType.isLeftClick()) {
            Button.playNeutral(player);
            new MatchHistoryMenu(target.getPlayerUuid()).withReturn(returnMenu).openMenu(player);
        }
    }
}
