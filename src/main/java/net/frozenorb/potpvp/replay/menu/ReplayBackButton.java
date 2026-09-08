package net.frozenorb.potpvp.replay.menu;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.potpvp.util.menu.MenuBackButton;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayBackButton extends MenuBackButton {

    private final Consumer<Player> returnMenu;

    public ReplayBackButton(Consumer<Player> returnMenu) {
        super(returnMenu);
        this.returnMenu = returnMenu;
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> returnMenu.accept(player));
    }
}
