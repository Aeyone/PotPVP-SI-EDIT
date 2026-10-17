package net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.*;
import net.frozenorb.potpvp.PotPvPSI;
import net.minecraft.server.v1_7_R4.PacketPlayOutAbilities;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;

/**
 * Client fly-boost compatibility shared by lobby Spectate Mode and replay Adventure cameras.
 */
public final class CameraFlightBridge extends PacketAdapter implements AutoCloseable {
    private final PotPvPSI plugin;

    public CameraFlightBridge(PotPvPSI plugin) {
        super(plugin, ListenerPriority.HIGHEST, PacketType.Play.Server.ABILITIES);
        this.plugin = plugin;
        ProtocolLibrary.getProtocolManager().addPacketListener(this);
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        if (event.isCancelled() || !Bukkit.isPrimaryThread()) return;
        Player player = event.getPlayer();
        boolean replay = plugin.getReplayService() != null && plugin.getReplayService().playback().isolated(player);
        boolean specMode = plugin.getLobbyHandler().isInSpectatorMode(player) && plugin.getLobbyHandler().isInLobby(player);
        boolean following = plugin.getFollowHandler().getFollowing(player).isPresent() && plugin.getLobbyHandler().isInLobby(player);
        PacketPlayOutAbilities original = (PacketPlayOutAbilities) event.getPacket().getHandle();
        if ((replay || specMode || following) && original.e()) {
            event.setPacket(PacketContainer.fromPacket(boostAbilities(original)));
        }
    }

    public static PacketPlayOutAbilities boostAbilities(PacketPlayOutAbilities original) {
        PacketPlayOutAbilities copy = new PacketPlayOutAbilities();
        // Verified public getters/setters in lib/server.jar. Only wire bit 0x08 changes.
        copy.a(original.c());
        copy.b(original.d());
        copy.c(original.e());
        copy.d(true);
        copy.a(original.g());
        copy.b(original.h());
        return copy;
    }

    @Override
    public void close() {
        ProtocolLibrary.getProtocolManager().removePacketListener(this);
        for (Player player : Bukkit.getOnlinePlayers()) ((CraftPlayer) player).getHandle().updateAbilities();
    }
}
