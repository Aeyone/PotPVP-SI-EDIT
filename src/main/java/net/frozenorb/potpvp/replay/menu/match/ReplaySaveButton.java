package net.frozenorb.potpvp.replay.menu.match;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.replay.integration.ReplayMenus;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public final class ReplaySaveButton extends Button {

    private final String id;
    private final KitType kit;
    private final boolean saved;
    private final Consumer<Player> returnDetail;

    public ReplaySaveButton(String id, KitType kit, boolean saved, Consumer<Player> returnDetail) {
        this.id = id;
        this.kit = kit;
        this.saved = saved;
        this.returnDetail = returnDetail;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GREEN.toString() + ChatColor.BOLD + (saved ? "Edit Replay" : "Save Replay");
    }

    @Override
    public List<String> getDescription(Player player) {
        return Collections.emptyList();
    }

    @Override
    public Material getMaterial(Player player) {
        return saved ? Material.GOLD_INGOT : Material.EMERALD;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        ReplayMenus.click(player, clickType, () -> {
            PotPvPSI.getInstance().getReplayService().menus().save(player, id, kit, returnDetail);
        });
    }
}

