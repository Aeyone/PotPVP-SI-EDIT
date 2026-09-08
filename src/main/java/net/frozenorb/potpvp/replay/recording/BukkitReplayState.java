package net.frozenorb.potpvp.replay.recording;

import java.util.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import net.frozenorb.potpvp.replay.protocol.ReplayProtocolAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

/** Main thread snapshots, with item NBT re-encoded only when the actual stack changes. */
public final class BukkitReplayState {
    private ItemStack[] contents = new ItemStack[0], armor = new ItemStack[0];
    private Inventory previous = Inventory.EMPTY;

    public Inventory inventory(Player p, ReplayProtocolAdapter protocol, int slot) {
        ItemStack[] next = p.getInventory().getContents(), nextArmor = p.getInventory().getArmorContents();
        List<Blob> contentBytes = update(contents, next, previous.contents, protocol);
        List<Blob> armorBytes = update(armor, nextArmor, previous.armor, protocol);
        contents = cloneItems(next); armor = cloneItems(nextArmor);
        previous = new Inventory(slot, contentBytes, armorBytes);
        return previous;
    }
    private List<Blob> update(ItemStack[] before, ItemStack[] after, List<Blob> encoded, ReplayProtocolAdapter protocol) {
        List<Blob> result = new ArrayList<>(after.length);
        for (int i = 0; i < after.length; i++) result.add(i < before.length && Objects.equals(before[i], after[i])
            ? encoded.get(i) : protocol.item(after[i]));
        return result;
    }
    public static ItemStack[] cloneItems(ItemStack[] items) {
        ItemStack[] copy = items.clone();
        for (int i = 0; i < copy.length; i++) if (copy[i] != null) copy[i] = copy[i].clone();
        return copy;
    }
    public static Position position(Entity entity) { return position(entity.getLocation(), entity.isOnGround()); }
    public static Position position(Location p, boolean onGround) { return new Position(p.getX(), p.getY(), p.getZ(), p.getYaw(), p.getPitch(), onGround); }
    public static Velocity velocity(Entity entity) { Vector v = entity.getVelocity(); return new Velocity(v.getX(), v.getY(), v.getZ()); }
    public static Vitals vitals(Player player) {
        int flags = (player.getFireTicks() > 0 ? 1 : 0) | (player.isSneaking() ? 2 : 0) | (player.isSprinting() ? 8 : 0) | (player.isBlocking() ? 16 : 0);
        return new Vitals(player.getHealth(), player.getMaxHealth(), player.getFoodLevel(), player.getSaturation(), player.getFireTicks(), flags);
    }
    public static List<Effect> effects(Player player) {
        List<Effect> effects = new ArrayList<>();
        for (PotionEffect e : player.getActivePotionEffects()) effects.add(new Effect(e.getType().getId(), e.getAmplifier(), e.getDuration(), e.isAmbient()));
        return effects;
    }
    public static BlockState block(org.bukkit.block.Block block) {
        return new BlockState(new BlockPosition(block.getX(), block.getY(), block.getZ()), block.getTypeId(), block.getData() & 15);
    }
}
