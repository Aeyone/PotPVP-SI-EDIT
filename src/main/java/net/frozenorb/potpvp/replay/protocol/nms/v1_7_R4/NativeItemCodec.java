package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import java.io.*;
import net.frozenorb.potpvp.replay.model.ReplayData.Blob;
import net.minecraft.server.v1_7_R4.*;
import org.bukkit.craftbukkit.v1_7_R4.inventory.CraftItemStack;

/** Full native item NBT, including tags that this fork's network item writer filters. */
public final class NativeItemCodec {
    public static boolean hasItem(int type) { return Item.getById(type) != null; }
    private static final int MAX_ITEM_BYTES = 1024 * 1024;

    public static String hoverTag(org.bukkit.inventory.ItemStack stack) {
        ItemStack item = CraftItemStack.asNMSCopy(stack);
        if (item.tag != null) {
            NBTTagCompound display = item.tag.getCompound("display");
            NBTTagList lore = display.getList("Lore", 8);
            if (lore.size() > 0) {
                NBTTagList hoverLore = new NBTTagList();
                for (int i = 0; i < lore.size(); i++) {
                    String line = lore.getString(i);
                    // Legacy SHOW_ITEM parsing renders an empty string as literal quotes.
                    hoverLore.add(new NBTTagString(line.isEmpty() ? " " : line));
                }
                display.set("Lore", hoverLore);
            }
        }
        return item.save(new NBTTagCompound()).toString();
    }

    public Blob encode(org.bukkit.inventory.ItemStack stack) {
        return encodeNative(stack == null ? null : CraftItemStack.asNMSCopy(stack));
    }

    public Blob encodeNative(ItemStack stack) {
        if (stack == null) return Blob.EMPTY;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NBTCompressedStreamTools.a(stack.save(new NBTTagCompound()), (DataOutput) new DataOutputStream(bytes));
            if (bytes.size() > MAX_ITEM_BYTES) throw new IllegalArgumentException("Item NBT too large");
            return new Blob(bytes.toByteArray());
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Cannot snapshot native item NBT", ex);
        }
    }

    public ItemStack decodeNative(Blob bytes) {
        if (bytes.size() == 0) return null;
        if (bytes.size() > MAX_ITEM_BYTES) throw new IllegalArgumentException("Item NBT too large");
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes.bytes()));
            NBTTagCompound nbt = NBTCompressedStreamTools.a((DataInput) input, new NBTReadLimiter(MAX_ITEM_BYTES));
            if (input.available() != 0) throw new IOException("Trailing item NBT");
            ItemStack item = ItemStack.createStack(nbt);
            if (item == null) throw new IOException("Invalid item NBT");
            return item;
        } catch (IOException | RuntimeException ex) {
            throw new IllegalArgumentException("Invalid replay item", ex);
        }
    }
}
