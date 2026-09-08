package net.frozenorb.potpvp.replay.menu.match;

import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.frozenorb.potpvp.postmatchinv.menu.PostMatchMenu;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplayInventoriesButton extends Button {

    private final String id;
    private final UUID target;
    private final Consumer<Player> returnDetail;

    public ReplayInventoriesButton(String id, UUID target, Consumer<Player> returnDetail) {
        this.id = id;
        this.target = target;
        this.returnDetail = returnDetail;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.YELLOW.toString() + ChatColor.BOLD + "View Inventories";
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.CHEST;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            new PostMatchMenu(id, target).withReturn(target, returnDetail).openMenu(player);
        });
    }
}

