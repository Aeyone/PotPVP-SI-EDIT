package net.frozenorb.potpvp.bot;

import lombok.Getter;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.bot.config.BotProfile;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.party.Party;
import net.frozenorb.potpvp.util.Skin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class BotPendingManager {

    @Getter private final Map<String, BotPendingData> pendingBot = new ConcurrentHashMap<>();
    private final Set<String> loadingBotNames = ConcurrentHashMap.newKeySet();

    public BotPendingManager() {
        Skin.loadCache();
    }

    public void prepareDuel(Player player, KitType kitType, Set<String> allArenas) {
        prepareBot(player, kitType, allArenas, BotPendingType.DUEL);
    }

    public void prepareDuel(Player player, String name, KitType kitType, Set<String> allArenas) {
        prepareBot(player, name, kitType, allArenas, BotPendingType.DUEL);
    }

    public void prepareQueue(Player player, KitType kitType) {
        prepareBot(player, kitType, null, BotPendingType.QUEUE);
    }

    public void prepareJoinParty(Player player, String name, Party party) {
        String error = getPartyJoinError(player, party, null);
        if (error != null) {
            if (player != null && player.isOnline()) player.sendMessage(ChatColor.RED + error);
            return;
        }
        BotProfile profile = name == null ? null : PotPvPSI.getInstance().getBotConfig().getBot(name);
        if (profile == null) {
            player.sendMessage(ChatColor.RED + "This bot no longer exists.");
            return;
        }
        String botName = profile.getName();
        if (isNameReserved(botName)) {
            player.sendMessage(ChatColor.RED + botName + " is already active or loading.");
            return;
        }

        // Reserve the party slot before loading the skin, not just before login.
        BotPendingData request = new BotPendingData(player, party);
        pendingBot.put(botName, request);
        player.sendMessage(ChatColor.YELLOW + "Preparing " + botName + " to join your party...");
        Bukkit.getScheduler().runTaskLater(PotPvPSI.getInstance(), () -> {
            if (pendingBot.get(botName) == request) {
                cancelPartyJoin(botName, request, "Bot loading timed out. Please try again.");
            }
        }, 20L * 20);

        if (Skin.getCachedSkin(botName) != null) {
            startPartyBot(botName, request);
        } else {
            Skin.getSkinByName(botName).whenComplete((skin, throwable) ->
                Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
                    if (pendingBot.get(botName) != request) return;
                    if (throwable != null || skin == null || !skin.isComplete()) {
                        player.sendMessage(ChatColor.YELLOW + "Unable to load skin for " + botName + ", using the default skin.");
                    }
                    startPartyBot(botName, request);
                }));
        }
    }

    private void startPartyBot(String name, BotPendingData request) {
        if (pendingBot.get(name) != request) return;
        String error = getPartyJoinError(request.target, request.party, request);
        BotManager botManager = PotPvPSI.getInstance().getBotManager();
        if (error != null || Bukkit.getPlayerExact(name) != null || botManager.isBot(name)) {
            cancelPartyJoin(name, request, error != null ? error : name + " is already active.");
            return;
        }
        request.botStarted = true;
        if (!botManager.addBot(name, request.target)) {
            cancelPartyJoin(name, request, "Unable to start " + name + ".");
        }
    }

    public BotPendingData getPending(String name) {
        for (Map.Entry<String, BotPendingData> entry : pendingBot.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
        }
        return null;
    }

    public void completePartyJoin(Player bot, BotPendingData request) {
        if (getPending(bot.getName()) != request) return;
        String error = getPartyJoinError(request.target, request.party, request);
        if (!bot.isOnline() || !request.botStarted || !PotPvPSI.getInstance().getBotManager().isBot(bot.getName())) {
            error = "The bot disconnected before joining your party.";
        }
        if (error != null) {
            cancelPartyJoin(bot.getName(), request, error);
            return;
        }
        try {
            request.party.join(bot);
        } finally {
            if (request.party.isMember(bot.getUniqueId())) {
                removePendingBot(bot.getName());
            } else {
                cancelPartyJoin(bot.getName(), request, "The bot could not join your party.");
            }
        }
    }

    public boolean isPartyLeader(Player player, Party party) {
        return player != null && player.isOnline() && party != null
            && PotPvPSI.getInstance().getPartyHandler().getParties().contains(party)
            && PotPvPSI.getInstance().getPartyHandler().getParty(player) == party
            && party.isLeader(player.getUniqueId());
    }

    public String getPartyJoinError(Player player, Party party, BotPendingData excluded) {
        if (!isPartyLeader(player, party)) return "You are no longer the leader of this party.";
        if (player.hasMetadata("ModMode") || !PotPvPSI.getInstance().getLobbyHandler().isInLobby(player)
            || PotPvPSI.getInstance().getQueueHandler().isQueued(party)) {
            return "Your party must be idle in the lobby to add bots.";
        }
        int humans = 0;
        int bots = 0;
        for (UUID member : party.getMembers()) {
            Player online = Bukkit.getPlayer(member);
            if (online == null) continue;
            if (!PotPvPSI.getInstance().getLobbyHandler().isInLobby(online)) {
                return "All party members must be in the lobby to add bots.";
            }
            if (PotPvPSI.getInstance().getBotManager().isBot(online.getName())) bots++;
            else humans++;
        }
        int pending = 0;
        for (BotPendingData data : pendingBot.values()) {
            if (data != excluded && data.pendingType == BotPendingType.JOIN_PARTY && data.party == party) pending++;
        }
        if (bots + pending >= humans) return "Bot limit reached.";
        if (!player.isOp() && party.getMembers().size() + pending >= Party.MAX_SIZE) {
            return "Your party has reached the " + Party.MAX_SIZE + " player limit.";
        }
        return null;
    }

    public void cancelPartyJoin(String name, BotPendingData request, String reason) {
        if (request.pendingType != BotPendingType.JOIN_PARTY || getPending(name) != request) return;
        removePendingBot(name);
        if (request.target.isOnline()) request.target.sendMessage(ChatColor.RED + reason);
        if (request.botStarted) PotPvPSI.getInstance().getBotManager().delBot(name);
    }

    public void cancelPartyJoins(Party party) {
        for (Map.Entry<String, BotPendingData> entry : pendingBot.entrySet()) {
            if (entry.getValue().party == party) {
                cancelPartyJoin(entry.getKey(), entry.getValue(), "Your party was disbanded; the bot invitation was cancelled.");
            }
        }
    }

    public void cancelPartyJoins(Player requester) {
        for (Map.Entry<String, BotPendingData> entry : pendingBot.entrySet()) {
            BotPendingData data = entry.getValue();
            if (data.pendingType == BotPendingType.JOIN_PARTY && data.target.getUniqueId().equals(requester.getUniqueId())) {
                cancelPartyJoin(entry.getKey(), data, "Your pending bot invitation was cancelled.");
            }
        }
    }

    public void prepareManualAdd(Player player, String name) {
        if (player == null || !player.isOnline() || name == null || name.trim().isEmpty()) {
            return;
        }

        String requestedName = name.trim();
        BotProfile profile = PotPvPSI.getInstance().getBotConfig().getBot(requestedName);
        if (profile == null) {
            player.sendMessage(ChatColor.RED + requestedName + " is not exists.");
            return;
        }

        String botName = profile.getName();
        if (isNameReserved(botName)) {
            player.sendMessage(ChatColor.RED + botName + " is already active or loading.");
            return;
        }

        if (Skin.getCachedSkin(botName) != null) {
            addManualBot(player, botName);
            return;
        }

        String botNameKey = nameKey(botName);
        if (!loadingBotNames.add(botNameKey)) {
            player.sendMessage(ChatColor.RED + botName + " is already loading skin data.");
            return;
        }

        player.sendMessage(ChatColor.YELLOW + "Loading skin for " + ChatColor.AQUA + botName + ChatColor.YELLOW + "...");
        Skin.getSkinByName(botName).whenComplete((skin, throwable) -> Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
            try {
                if (throwable != null) {
                    throwable.printStackTrace();
                    player.sendMessage(ChatColor.YELLOW + "Failed to load skin for " + botName + ", adding bot without cached skin.");
                } else if (skin == null || !skin.isComplete()) {
                    player.sendMessage(ChatColor.YELLOW + "Failed to load skin for " + botName + ", adding bot without cached skin.");
                }

                if (player.isOnline() && !isNameActive(botName)) {
                    addManualBot(player, botName);
                } else if (player.isOnline()) {
                    player.sendMessage(ChatColor.RED + botName + " is already active.");
                }
            } finally {
                loadingBotNames.remove(botNameKey);
            }
        }));
    }

    private void prepareBot(Player player, KitType kitType, Set<String> allArenas, BotPendingType pendingType) {
        if (player == null || !player.isOnline()) {
            return;
        }

        String name = randomAvailableName();
        if (name == null) {
            player.sendMessage(ChatColor.RED + "No available bots found.");
            return;
        }

        prepareBot(player, name, kitType, allArenas, pendingType);
    }

    private void prepareBot(Player player, String name, KitType kitType, Set<String> allArenas, BotPendingType pendingType) {
        if (player == null || !player.isOnline() || name == null || name.trim().isEmpty()) {
            return;
        }

        String botName = name.trim();
        if (isNameReserved(botName)) {
            player.sendMessage(ChatColor.RED + botName + " is already active or loading.");
            return;
        }

        if (Skin.getCachedSkin(botName) != null) {
            startBot(botName, player, kitType, allArenas, pendingType);
            return;
        }

        String key = nameKey(botName);
        if (!loadingBotNames.add(key)) {
            player.sendMessage(ChatColor.RED + botName + " is already loading skin data.");
            return;
        }

        Skin.getSkinByName(botName).whenComplete((skin, throwable) -> Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
            try {
                if (throwable != null) {
                    throwable.printStackTrace();
                    Bukkit.getLogger().warning("Failed to load skin for bot " + botName + ", spawning without cached skin.");
                } else if (skin == null || !skin.isComplete()) {
                    Bukkit.getLogger().warning("Failed to load skin for bot " + botName + ".");
                }

                if (player.isOnline() && !isNameActive(botName)) {
                    startBot(botName, player, kitType, allArenas, pendingType);
                }
            } finally {
                loadingBotNames.remove(key);
            }
        }));
    }

    private void startBot(String name, Player player, KitType kitType, Set<String> allArenas, BotPendingType pendingType) {
        if (isNameActive(name)) {
            return;
        }

//        String name = PotPvPSI.getInstance().getFakeChatManager().getConfig().generateRandomNickname();
        BotManager botManager = PotPvPSI.getInstance().getBotManager();
        pendingBot.put(name, new BotPendingData(player, kitType, allArenas, pendingType));
        if (!botManager.addBot(name, player)) {
            clearReservation(name);
        }
    }

    private void addManualBot(Player player, String name) {
        if (PotPvPSI.getInstance().getBotManager().addBot(name, player)) {
            player.sendMessage(ChatColor.GREEN + "Successfully added " + ChatColor.AQUA + name + ChatColor.GREEN + " to active bots.");
        } else {
            player.sendMessage(ChatColor.RED + name + " already exists.");
        }
    }

    private String randomAvailableName() {
        List<String> names = PotPvPSI.getInstance().getBotConfig().getBotNames();

        if (names.isEmpty()) {
            return null;
        }

        int maxAttempts = names.size() * 2;
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            String name = names.get(ThreadLocalRandom.current().nextInt(names.size()));
            if (!isNameReserved(name)) {
                return name;
            }
        }

        for (String name : names) {
            if (!isNameReserved(name)) {
                return name;
            }
        }

        return null;
    }

    public boolean isNameReserved(String name) {
        return loadingBotNames.contains(nameKey(name)) || isNameActive(name);
    }

    public boolean clearReservation(String name) {
        boolean removedLoading = loadingBotNames.remove(nameKey(name));
        boolean removedPending = removePendingBot(name);
        return removedLoading || removedPending;
    }

    private boolean isNameActive(String name) {
        BotManager botManager = PotPvPSI.getInstance().getBotManager();
        return Bukkit.getPlayer(name) != null || hasPendingBot(name) || botManager.isBot(name);
    }

    private boolean hasPendingBot(String name) {
        if (name == null) {
            return false;
        }

        if (pendingBot.containsKey(name)) {
            return true;
        }

        for (String pendingName : pendingBot.keySet()) {
            if (pendingName.equalsIgnoreCase(name)) {
                return true;
            }
        }

        return false;
    }

    private boolean removePendingBot(String name) {
        if (name == null) {
            return false;
        }

        boolean removed = pendingBot.remove(name) != null;
        for (String pendingName : pendingBot.keySet()) {
            if (pendingName.equalsIgnoreCase(name)) {
                removed = pendingBot.remove(pendingName) != null || removed;
            }
        }

        return removed;
    }

    private String nameKey(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
