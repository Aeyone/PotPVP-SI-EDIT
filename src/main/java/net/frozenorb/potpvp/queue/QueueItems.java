package net.frozenorb.potpvp.queue;

import net.frozenorb.qlib.util.ItemUtils;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import lombok.experimental.UtilityClass;

import static org.bukkit.ChatColor.*;

@UtilityClass
public final class QueueItems {

    public static final ItemStack JOIN_SOLO_UNRANKED_QUEUE_ITEM = new ItemStack(Material.IRON_SWORD);
    public static final ItemStack LEAVE_SOLO_UNRANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1, (byte) DyeColor.RED.getDyeData());

    public static final ItemStack JOIN_SOLO_RANKED_QUEUE_ITEM = new ItemStack(Material.DIAMOND_SWORD);
    public static final ItemStack LEAVE_SOLO_RANKED_QUEUE_ITEM = new ItemStack(Material.INK_SACK, 1, (byte) DyeColor.RED.getDyeData());

    public static final ItemStack JOIN_PARTY_UNRANKED_QUEUE_ITEM = new ItemStack(Material.IRON_SWORD);
    public static final ItemStack LEAVE_PARTY_UNRANKED_QUEUE_ITEM = new ItemStack(Material.ARROW);

    public static final ItemStack JOIN_PARTY_RANKED_QUEUE_ITEM = new ItemStack(Material.DIAMOND_SWORD);
    public static final ItemStack LEAVE_PARTY_RANKED_QUEUE_ITEM = new ItemStack(Material.ARROW);
    
    static {
        ItemUtils.setDisplayName(
            JOIN_SOLO_UNRANKED_QUEUE_ITEM, 
            GRAY.toString() + "Unranked Queue "
        );
        ItemUtils.setDisplayName(
            LEAVE_SOLO_UNRANKED_QUEUE_ITEM,
            RED.toString() + "Leave Unranked Queue"
        );

        ItemUtils.setDisplayName(
            JOIN_SOLO_RANKED_QUEUE_ITEM,
            AQUA.toString() + "Ranked Queue"
        );
        ItemUtils.setDisplayName(
            LEAVE_SOLO_RANKED_QUEUE_ITEM,
            RED.toString() + "Leave Ranked Queue"
        );

        ItemUtils.setDisplayName(
            JOIN_PARTY_UNRANKED_QUEUE_ITEM,
            GRAY.toString() + "Join 2v2 Unranked"
        );
        ItemUtils.setDisplayName(
            LEAVE_PARTY_UNRANKED_QUEUE_ITEM,
            RED.toString() + "Leave 2v2 Unranked Queue"
        );

        ItemUtils.setDisplayName(
            JOIN_PARTY_RANKED_QUEUE_ITEM,
            AQUA.toString() + "Join 2v2 Ranked"
        );
        ItemUtils.setDisplayName(
            LEAVE_PARTY_RANKED_QUEUE_ITEM,
            RED.toString() + "Leave 2v2 Ranked Queue"
        );
    }
}