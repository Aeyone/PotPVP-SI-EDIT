package net.frozenorb.potpvp.duel.menu;

import com.google.common.collect.ImmutableList;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.qlib.menu.Button;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.List;

public class BotDuelButton extends Button {

    private final String botName;

    public BotDuelButton(String botName) {
        this.botName = botName;
    }

    @Override
    public String getName(Player player) {
        return ChatColor.AQUA + botName;
    }

    @Override
    public List<String> getDescription(Player player) {
        return ImmutableList.of(
            "",
            ChatColor.YELLOW + "Click to duel"
        );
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
        if (PotPvPSI.getInstance().getBotPendingManager().isNameReserved(botName)) {
            Button.playFail(player);
            player.sendMessage(ChatColor.RED + botName + " is already active or loading.");
            return;
        }
        Button.playNeutral(player);
        if (PotPvPSI.getInstance().getPartyHandler().getParty(player) != null) {
            player.sendMessage(ChatColor.RED + "You must leave your party to duel " + botName + ".");
        } else {
            BotDuelMenuUtils.openKitSelection(player, botName);
        }
    }

}
