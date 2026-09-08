package net.frozenorb.potpvp.replay;

import java.util.Arrays;
import net.frozenorb.potpvp.replay.model.ReplayData.Blob;
import net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.NativeItemCodec;
import net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.ReplayProtocolV1_7_R4;
import net.frozenorb.potpvp.replay.model.ReplayData.BlockPosition;
import net.frozenorb.potpvp.replay.model.ReplayData.BlockState;
import net.frozenorb.chunksnapshot.ChunkSectionSnapshot;
import net.minecraft.server.v1_7_R4.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Uses the exact supplied server jar, not a substitute Bukkit implementation. */
public class NativeItemCodecTest {
    @BeforeClass public static void bootstrapNativeRegistry() { DispenserRegistry.b(); }
    @Test public void cameraBoostOnlyChangesClientCreativeFlagAndNeverEnablesFlying() throws Exception {
        for (boolean flying : new boolean[]{false, true}) for (int version : new int[]{5, 47}) {
            PlayerAbilities server = new PlayerAbilities(); server.canFly = true; server.isFlying = flying;
            server.canInstantlyBuild = false; server.isInvulnerable = false;
            PacketPlayOutAbilities original = new PacketPlayOutAbilities(server);
            PacketPlayOutAbilities boosted = net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.CameraFlightBridge.boostAbilities(original);
            assertFalse(server.canInstantlyBuild); assertFalse(original.f());
            assertEquals(flying, boosted.d()); assertEquals(original.g(), boosted.g(), 0);
            net.minecraft.util.io.netty.buffer.ByteBuf bytes = net.minecraft.util.io.netty.buffer.Unpooled.buffer();
            try {
                PacketDataSerializer wire = new PacketDataSerializer(bytes, version); boosted.b(wire);
                assertEquals(4 | 8 | (flying ? 2 : 0), wire.readUnsignedByte());
                assertEquals(original.g(), wire.readFloat(), 0); assertEquals(original.h(), wire.readFloat(), 0);
                assertEquals(0, wire.readableBytes());
            } finally { bytes.release(); }
        }
    }
    @Test public void nativeDrinkingSoundIsRecordedWithoutAnyNetworkRecipient() throws Exception {
        java.util.List<net.frozenorb.potpvp.replay.event.ReplayPayloads.Sound> sounds = new java.util.ArrayList<>();
        net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.ReplayConsumptionSounds.Observer observer =
            new net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.ReplayConsumptionSounds.Observer(sounds::add);
        observer.a((EntityHuman) null, "random.drink", 1000, 80, 1200, 0.5F, 0.93F);
        observer.a("random.eat", 1000, 80, 1200, 1F, 1.05F);
        observer.a("random.bow", 1000, 80, 1200, 1F, 1F);
        assertEquals(2, sounds.size());
        net.frozenorb.potpvp.replay.event.ReplayEvent event = new net.frozenorb.potpvp.replay.event.ReplayEvent(
            net.frozenorb.potpvp.replay.event.ReplayEventType.SOUND, 12, 0, 0,
            net.frozenorb.potpvp.replay.event.ReplayPayloads.sound(sounds.get(0)));
        net.frozenorb.potpvp.replay.model.ReplayRecording decoded = new net.frozenorb.potpvp.replay.codec.ReplayCodecV3().read(
            new java.io.ByteArrayInputStream(ReplayCoreTest.encode(ReplayCoreTest.recording(java.util.Collections.singletonList(event)))));
        net.frozenorb.potpvp.replay.event.ReplayPayloads.Sound copy = net.frozenorb.potpvp.replay.event.ReplayPayloads.sound(decoded.events.get(0).payload);
        assertEquals("random.drink", copy.name); assertEquals(0.5F, copy.volume, 0); assertEquals(0.93F, copy.pitch, 0);
        assertEquals(12, decoded.events.get(0).tick);
    }
    @Test public void ghostDeathUsesHealthMetadataWithoutTheClientInventoryDropStatus() throws Exception {
        for (int version : new int[]{5, 47}) {
            net.minecraft.util.io.netty.buffer.ByteBuf bytes = net.minecraft.util.io.netty.buffer.Unpooled.buffer();
            try {
                Packet packet = ReplayProtocolV1_7_R4.deathPacket(123456);
                assertFalse(packet instanceof PacketPlayOutEntityStatus);
                PacketDataSerializer wire = new PacketDataSerializer(bytes, version);
                packet.b(wire);
                assertEquals(123456, version == 5 ? wire.readInt() : wire.a());
                assertEquals((3 << 5) | 6, wire.readUnsignedByte()); // float health watcher, index 6
                assertEquals(0.0F, wire.readFloat(), 0.0F);
                assertEquals(127, wire.readUnsignedByte());
                assertEquals(0, wire.readableBytes());
            } finally { bytes.release(); }
        }
    }
    @Test public void lightningPacketUsesAllocatedIdAndNativeFixedPointCoordinates() throws Exception {
        net.minecraft.util.io.netty.buffer.ByteBuf bytes = net.minecraft.util.io.netty.buffer.Unpooled.buffer();
        try {
            PacketDataSerializer wire = new PacketDataSerializer(bytes, 5);
            ReplayProtocolV1_7_R4.lightningPacket(123456,
                new net.frozenorb.potpvp.replay.model.ReplayData.Position(-0.1, 80.5, 1200.03, 0, 0, false)).b(wire);
            assertEquals(123456, wire.a());
            assertEquals(1, wire.readUnsignedByte());
            assertEquals(-4, wire.readInt());
            assertEquals(2576, wire.readInt());
            assertEquals(38400, wire.readInt());
            assertEquals(0, wire.readableBytes());
        } finally { bytes.release(); }
    }
    @Test public void potionDataAmountAndArbitraryNbtSurviveRoundTrip() {
        NativeItemCodec codec = new NativeItemCodec();
        ItemStack potion = new ItemStack(Items.POTION, 3, 16421);
        potion.tag = new NBTTagCompound(); potion.tag.setString("PracticeCustomTag", "must survive");
        NBTTagCompound display = new NBTTagCompound(); display.setString("Name", "Splash Healing");
        NBTTagList lore = new NBTTagList(); lore.add(new NBTTagString("line one")); lore.add(new NBTTagString("line two"));
        display.set("Lore", lore); potion.tag.set("display", display);
        NBTTagList enchantments = new NBTTagList(); NBTTagCompound enchantment = new NBTTagCompound();
        enchantment.setShort("id", (short) 16); enchantment.setShort("lvl", (short) 5); enchantments.add(enchantment); potion.tag.set("ench", enchantments);
        ItemStack copy = codec.decodeNative(codec.encodeNative(potion));
        assertEquals(3, copy.count); assertEquals(16421, copy.getData());
        assertEquals(potion.save(new NBTTagCompound()), copy.save(new NBTTagCompound()));
    }
    @Test public void equipmentDamageAndSkullNbtFieldsSurvive() {
        NativeItemCodec codec = new NativeItemCodec();
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD, 1, 73);
        sword.tag = new NBTTagCompound();
        NBTTagCompound owner = new NBTTagCompound(); owner.setString("Id", ReplayCoreTest.ID.toString()); owner.setString("Name", "Player");
        NBTTagCompound properties = new NBTTagCompound(); NBTTagList textures = new NBTTagList();
        NBTTagCompound texture = new NBTTagCompound(); texture.setString("Value", "texture-value"); texture.setString("Signature", "signed-value");
        textures.add(texture); properties.set("textures", textures); owner.set("Properties", properties); sword.tag.set("SkullOwner", owner);
        assertEquals(sword.save(new NBTTagCompound()), codec.decodeNative(codec.encodeNative(sword)).save(new NBTTagCompound()));
        ItemStack skull = new ItemStack(Items.SKULL, 1, 3);
        skull.tag = new NBTTagCompound(); skull.tag.set("SkullOwner", owner);
        assertEquals(skull.save(new NBTTagCompound()), codec.decodeNative(codec.encodeNative(skull)).save(new NBTTagCompound()));
    }
    @Test public void emptyAndCorruptItemsHaveExplicitOutcomes() {
        NativeItemCodec codec = new NativeItemCodec(); assertNull(codec.decodeNative(Blob.EMPTY));
        Blob valid = codec.encodeNative(new ItemStack(Items.POTION, 1, 16421));
        for (Blob bad : Arrays.asList(new Blob(new byte[]{1, 2}), new Blob(Arrays.copyOf(valid.bytes(), valid.size() - 1)))) {
            try { codec.decodeNative(bad); fail(); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void arenaBaselineDecodesPackedAndCompactSectionsAtNegativeCoordinates() {
        BlockPosition position = new BlockPosition(-17, 80, -1);
        byte[] ids = new byte[4096]; ids[255] = (byte) 35;
        NibbleArray data = new NibbleArray(4096, 4); data.a(15, 0, 15, 14);
        ChunkSectionSnapshot packed = new ChunkSectionSnapshot(1, 0, ids, data, null, null, 0, (byte) 0, (byte) 0, (byte) 0);
        BlockState state = ReplayProtocolV1_7_R4.snapshotBlock(packed, position);
        assertEquals(35, state.type); assertEquals(14, state.data);
        ChunkSectionSnapshot compact = new ChunkSectionSnapshot(4096, 0, null, null, null, null, 9, (byte) 7, (byte) 0, (byte) 0);
        state = ReplayProtocolV1_7_R4.snapshotBlock(compact, position);
        assertEquals(9, state.type); assertEquals(7, state.data);
        assertEquals(0, ReplayProtocolV1_7_R4.snapshotBlock(null, position).type);
    }
    @Test public void iconCatalogIncludesEveryRegisteredMaterialAndHealingPotionVariants() {
        java.util.List<org.bukkit.inventory.ItemStack> icons = net.frozenorb.potpvp.replay.integration.ReplayIconCatalog.items();
        for (org.bukkit.Material material : org.bukkit.Material.values())
            if (material != org.bukkit.Material.AIR && material.getId() >= 0 && NativeItemCodec.hasItem(material.getId()))
                assertTrue(material.name(), icons.stream().anyMatch(icon -> icon.getTypeId() == material.getId()));
        assertTrue(icons.stream().anyMatch(icon -> icon.getType() == org.bukkit.Material.POTION && icon.getDurability() == 16421));
        assertTrue(icons.stream().anyMatch(icon -> icon.getType() == org.bukkit.Material.WOOL && icon.getDurability() == 15));
    }
}
