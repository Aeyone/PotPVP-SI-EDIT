package net.frozenorb.potpvp.lobby.menu.matchhistory;


import net.frozenorb.qlib.menu.Button;
import com.google.common.collect.Lists;
import net.frozenorb.qlib.util.UUIDUtils;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;
import java.util.UUID;

public class MatchHistoryMenuButton extends Button {

    private UUID target;

    public MatchHistoryMenuButton(UUID target) {
        this.target = target;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.GOLD.toString() + ChatColor.BOLD + "Record";
    }

    @Override
    public List<String> getDescription(Player player) {
        List<String> description = Lists.newArrayList();
        boolean isSelf = target.equals(player.getUniqueId());
        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "----------------------");
        if (isSelf) {
            description.add(ChatColor.GRAY + "View your saved replays");
            description.add(ChatColor.GRAY + "and match history.");
        } else {
            description.add(ChatColor.GRAY + "View " + UUIDUtils.name(target) + "'s match history.");
        }
        description.add("");
        description.add(ChatColor.YELLOW + "Click to View!");
        description.add(ChatColor.GRAY.toString() + ChatColor.STRIKETHROUGH + "----------------------");

        return description;
    }

    @Override
    public Material getMaterial(Player player) {
        return Material.COMPASS;
    }

    @Override
    public void clicked(Player player, int slot, ClickType clickType) {
        Button.playNeutral(player);
        net.frozenorb.potpvp.replay.integration.ReplayMenus.safe(player, () -> {
            if (net.frozenorb.potpvp.PotPvPSI.getInstance().getReplayService() == null) throw new IllegalStateException("Records are unavailable.");
            net.frozenorb.potpvp.PotPvPSI.getInstance().getReplayService().menus().records(player, target);
        });
    }
}
