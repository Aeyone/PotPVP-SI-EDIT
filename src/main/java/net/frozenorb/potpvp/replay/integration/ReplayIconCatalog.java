package net.frozenorb.potpvp.replay.integration;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.entity.EntityType;
import net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.NativeItemCodec;

/** Every inventory-representable 1.7 material, including its distinct colour/wood/potion icons. */
public final class ReplayIconCatalog {
    private ReplayIconCatalog() { }
    public static List<ItemStack> items() {
        List<ItemStack> result = new ArrayList<>();
        for (Material material : Material.values()) {
            if (material == Material.AIR || material.getId() < 0 || Material.getMaterial(material.getId()) != material
                || !NativeItemCodec.hasItem(material.getId())) continue;
            Set<Integer> data = new LinkedHashSet<>();
            int variants;
            switch (material) {
                case WOOL: case STAINED_CLAY: case STAINED_GLASS: case STAINED_GLASS_PANE: case CARPET: case INK_SACK: variants = 16; break;
                case WOOD: case SAPLING: case WOOD_STEP: case MONSTER_EGGS: variants = 6; break;
                case LOG: case LEAVES: case SMOOTH_BRICK: case RAW_FISH: variants = 4; break;
                case LOG_2: case LEAVES_2: case SAND: case COAL: case GOLDEN_APPLE: case COOKED_FISH: variants = 2; break;
                case DIRT: case LONG_GRASS: case SANDSTONE: case QUARTZ_BLOCK: case ANVIL: variants = 3; break;
                case SKULL_ITEM: variants = 5; break;
                case STEP: variants = 8; break;
                default: variants = 1;
            }
            for (int i = 0; i < variants; i++) data.add(i);
            if (material == Material.POTION) {
                data.add(16); data.add(32); data.add(64); data.add(8192);
                for (int effect : new int[]{1, 2, 3, 4, 5, 6, 8, 9, 10, 12, 13, 14}) {
                    data.add(8192 + effect); data.add(16384 + effect);
                    if (effect != 5 && effect != 12) { data.add(8192 + effect + 64); data.add(16384 + effect + 64); }
                    if (effect == 1 || effect == 2 || effect == 4 || effect == 5 || effect == 9 || effect == 12) {
                        data.add(8192 + effect + 32); data.add(16384 + effect + 32);
                    }
                }
            }
            if (material == Material.MONSTER_EGG) for (EntityType type : EntityType.values())
                if (type.isAlive() && type.isSpawnable() && type.getTypeId() > 0) data.add((int) type.getTypeId());
            for (int value : data) result.add(new ItemStack(material, 1, (short) value));
        }
        return Collections.unmodifiableList(result);
    }
}
