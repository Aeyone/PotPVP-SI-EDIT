package net.frozenorb.potpvp.lobby;

import net.frozenorb.qlib.util.ItemUtils;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import lombok.experimental.UtilityClass;

import static org.bukkit.ChatColor.*;

@UtilityClass
public final class LobbyItems {

    public static final ItemStack SPECTATE_RANDOM_ITEM = new ItemStack(Material.COMPASS);
    public static final ItemStack SPECTATE_MENU_ITEM = new ItemStack(Material.PAPER);
    public static final ItemStack ENABLE_SPEC_MODE_ITEM = new ItemStack(Material.REDSTONE_TORCH_ON);
    public static final ItemStack DISABLE_SPEC_MODE_ITEM = new ItemStack(Material.LEVER);
    public static final ItemStack MANAGE_ITEM = new ItemStack(Material.ANVIL);
    public static final ItemStack UNFOLLOW_ITEM = new ItemStack(Material.INK_SACK, 1, DyeColor.RED.getDyeData());
    public static final ItemStack PLAYER_STATISTICS = new ItemStack(Material.EMERALD, 1, (byte) 3);
    public static final ItemStack MENU = new ItemStack(Material.ITEM_FRAME);
    public static final ItemStack FIGHT_WITH_BOT_ITEM = new ItemStack(Material.GOLD_SWORD);

    static {
        ItemUtils.setDisplayName(
            SPECTATE_RANDOM_ITEM,
            YELLOW.toString() + "Spectate Random Match"
        );

        ItemUtils.setDisplayName(
            SPECTATE_MENU_ITEM,
            GREEN.toString() + "Spectate Menu"
        );

        ItemUtils.setDisplayName(
            ENABLE_SPEC_MODE_ITEM,
            AQUA.toString() + "Enable Spectator Mode"
        );

        ItemUtils.setDisplayName(
            DISABLE_SPEC_MODE_ITEM,
            RED.toString() + "Disable Spectator Mode"
        );

        ItemUtils.setDisplayName(
            MANAGE_ITEM,
            GRAY.toString() + "Manage"
        );

        ItemUtils.setDisplayName(
            UNFOLLOW_ITEM,
            RED.toString() + "Stop Following"
        );

        ItemUtils.setDisplayName(
            PLAYER_STATISTICS,
            LIGHT_PURPLE.toString() + "Statistics"
        );

        ItemUtils.setDisplayName(
            MENU,
            DARK_AQUA.toString() + "Menu"
        );

        ItemUtils.setDisplayName(
            FIGHT_WITH_BOT_ITEM,
            YELLOW.toString() + "Fight With Bot"
        );
    }

}