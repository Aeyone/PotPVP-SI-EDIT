package net.frozenorb.potpvp.replay.integration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.lobby.menu.matchhistory.button.MatchHistoryButton;
import net.frozenorb.potpvp.replay.model.ReplayMetadata;
import net.frozenorb.potpvp.replay.model.ReplayParticipant;
import net.frozenorb.potpvp.replay.protocol.nms.v1_7_R4.NativeItemCodec;
import net.frozenorb.qlib.util.UUIDUtils;
import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.apache.logging.log4j.core.helpers.UUIDUtil;
import org.bson.Document;
import org.bukkit.entity.Player;

public final class ReplayInviteMessage {
    private ReplayInviteMessage() { }

    public static void send(Player sender, Player target, ReplayMetadata metadata, Document history) {
        Map<String, String> names = new HashMap<>();
        List<String> winners = new ArrayList<>(), losers = new ArrayList<>();
        for (ReplayParticipant participant : metadata.participants) {
            names.put(participant.uuid.toString(), participant.name);
            (participant.team == metadata.winnerTeam ? winners : losers).add(participant.uuid.toString());
        }
        if (history == null) {
            // Missing Mongo history must not prevent joining a replay; unknown dates stay unknown.
            history = new Document("_id", metadata.matchId).append("kitType", metadata.kitId)
                .append("ranked", metadata.ranked).append("arena", metadata.arenaId)
                .append("winningPlayers", winners).append("losingPlayers", losers);
        }
        UUID inventoryTarget = metadata.participants.stream().filter(p -> p.team == metadata.winnerTeam)
            .findFirst().orElse(metadata.participants.get(0)).uuid;
        MatchHistoryButton record = new MatchHistoryButton(history, inventoryTarget, names);
        KitType kit = KitType.byId(metadata.kitId);
        String kitName = kit == null ? metadata.kitName : kit.getDisplayName();
        String itemTag = NativeItemCodec.hoverTag(record.getButtonItem(target));
        target.spigot().sendMessage(create(sender.getName(), kitName, metadata.matchId, UUIDUtils.name(inventoryTarget) , itemTag));

        new mkremins.fanciful.FancyMessage("Click here or type ").color(org.bukkit.ChatColor.GOLD)
            .command("/replay accept " + sender.getName())
            .tooltip(org.bukkit.ChatColor.GREEN + "Click to join.")
            .then("/replay accept " + sender.getName()).color(org.bukkit.ChatColor.AQUA)
            .command("/replay accept " + sender.getName())
            .tooltip(org.bukkit.ChatColor.GREEN + "Click to join.")
            .then(" to accept the invite.").color(org.bukkit.ChatColor.GOLD)
            .command("/replay accept " + sender.getName())
            .tooltip(org.bukkit.ChatColor.GREEN + "Click to join.").send(target);
    }

    public static TextComponent create(String sender, String kitName, String matchId, String inventoryTarget, String itemTag) {
        TextComponent message = new TextComponent(sender);
        message.setColor(ChatColor.AQUA);
        TextComponent intro = new TextComponent(" invited you to watch a ");
        intro.setColor(ChatColor.YELLOW);
        message.addExtra(intro);
        TextComponent kit = new TextComponent(ChatColor.stripColor(kitName));
        kit.setColor(ChatColor.AQUA);
        kit.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new BaseComponent[]{new TextComponent(itemTag)}));
        kit.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/checkPostMatchInv " + matchId + " " + inventoryTarget));
        message.addExtra(kit);
        TextComponent ending = new TextComponent(" replay. ");
        ending.setColor(ChatColor.YELLOW);
        message.addExtra(ending);
        return message;
    }
}
