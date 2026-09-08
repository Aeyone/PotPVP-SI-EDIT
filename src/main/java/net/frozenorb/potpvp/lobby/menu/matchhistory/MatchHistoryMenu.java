package net.frozenorb.potpvp.lobby.menu.matchhistory;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.lobby.menu.matchhistory.button.MatchHistoryButton;
import net.frozenorb.potpvp.lobby.menu.statistics.StatisticsMenu;
import net.frozenorb.potpvp.match.MatchHandler;
import net.frozenorb.potpvp.postmatchinv.menu.PostMatchMenu;
import net.frozenorb.potpvp.replay.storage.ReplayLibrary;
import net.frozenorb.potpvp.util.MongoUtils;
import net.frozenorb.potpvp.util.menu.MenuBackButton;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.buttons.BackButton;
import net.frozenorb.qlib.menu.pagination.PaginatedMenu;
import net.frozenorb.qlib.util.UUIDUtils;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

import java.util.*;

public class MatchHistoryMenu extends PaginatedMenu {

     private static MatchHistoryHandler matchHistoryHandler = PotPvPSI.getInstance().getMatchHistoryHandler();
     private Map<Integer, Button> buttons = new HashMap<>();
     private UUID target;
     private java.util.function.Consumer<Player> returnMenu;
     private boolean savedList;
     private int loadGeneration;

     public MatchHistoryMenu withReturn(java.util.function.Consumer<Player> menu) {
         returnMenu = menu;
         return this;
     }

     public MatchHistoryMenu(UUID target) {
         this.target = target;
         setPlaceholder(true);
     }
    @Override
    public String getPrePaginatedTitle(Player player) {
        return ChatColor.GOLD.toString() + ChatColor.BOLD + UUIDUtils.name(target);
    }

    @Override
    public Map<Integer, Button> getAllPagesButtons(Player player) {
        if (savedList && !target.equals(player.getUniqueId())) return Collections.emptyMap();
        return this.buttons;
    }

    @Override
    public int getMaxItemsPerPage(Player player) {
        return savedList ? 27 : 9 * 5;
    }

    @Override
    public Map<Integer, Button> getGlobalButtons(Player player) {
        Map<Integer, Button> globalButtons = new HashMap<>();
        globalButtons.put(4, new MenuBackButton( p -> {
            if (returnMenu != null) {
                returnMenu.accept(p);
            } else {
                PotPvPSI.getInstance().getReplayService().menus().records(p, target);
            }
        }){
            @Override
            public List<String> getDescription(Player player) {
                return Collections.emptyList();
            }
        });
        return globalButtons;
    }

     @Override
     public void openMenu(Player player) {
        openMenu(player, null, null);
     }
    public void openMenu(Player player, List<String> list, Map<String, ReplayLibrary.Saved> entries) {
        if (entries != null && !target.equals(player.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "You can only view your own saved replays.");
            return;
        }
        savedList = entries != null;
        int generation = ++loadGeneration;
        final Map<String, ReplayLibrary.Saved> saved = entries == null ? null : new LinkedHashMap<>(entries);
        final List<String> requested = list == null ? null : new ArrayList<>(list);
        java.util.function.Consumer<Player> returnList = savedList
            ? viewer -> PotPvPSI.getInstance().getReplayService().menus().saved(viewer, target)
            : viewer -> new MatchHistoryMenu(target).withReturn(returnMenu).openMenu(viewer);
        super.openMenu(player);

        Bukkit.getScheduler().runTaskAsynchronously(PotPvPSI.getInstance(), () -> {
            List<Document> documents = new ArrayList<>();
            boolean failed = false;
            try {
            MongoCollection<Document> collection = MongoUtils.getCollection(MatchHandler.MONGO_COLLECTION_NAME);

            if (requested == null && matchHistoryHandler.getMatchList(target) == null) {
                matchHistoryHandler.loadMatchList(target);
            }
            List<String> matchList;
            if (requested != null) {
                matchList = requested;
            } else {
                matchList = matchHistoryHandler.getMatchList(target);
            }

            FindIterable<Document> result = collection.find(Filters.in("_id", matchList))
                    .projection(new Document("_id", 1)
                            .append("kitType", 1)
                            .append("ranked", 1)
                            .append("arena", 1)
                            .append("startedAt", 1)
                            .append("endedAt", 1)
                            .append("winningPlayers", 1)
                            .append("losingPlayers", 1))
                    .sort(Sorts.descending("startedAt"));

            for (Document doc : result) documents.add(doc);
            } catch (RuntimeException ex) {
                failed = true;
                PotPvPSI.getInstance().getLogger().log(java.util.logging.Level.WARNING, "Cannot load match records for " + target, ex);
            }
            final boolean loadFailed = failed;
            Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
                if (!player.isOnline() || generation != loadGeneration || net.frozenorb.qlib.menu.Menu.currentlyOpenedMenus.get(player.getName()) != this) return;
                if (loadFailed) player.sendMessage(ChatColor.RED + "Match details could not be loaded. Please try again shortly.");
                if (saved != null) {
                    Set<String> found = new HashSet<>();
                    for (Document doc : documents) found.add(doc.getString("_id"));
                    // A permanent bookmark must remain editable even if Mongo history is missing.
                    for (String id : saved.keySet()) if (!found.contains(id)) documents.add(replayDocument(id));
                }
                Map<Integer, Button> matchHistoryButtons = new LinkedHashMap<>();
                Map<String, String> nameCache = new HashMap<>();
                for (Document doc : documents) {
                    ReplayLibrary.Saved entry = saved == null ? null : saved.get(doc.getString("_id"));
                    matchHistoryButtons.put(matchHistoryButtons.size(), new MatchHistoryButton(doc, target, nameCache, entry).withReturn(returnList));
                }
                this.setButtons(matchHistoryButtons);
                super.openMenu(player);
            });
        });
    }

    private Document replayDocument(String id) {
        Document doc = new Document("_id", id);
        net.frozenorb.potpvp.replay.model.ReplayMetadata metadata = PotPvPSI.getInstance().getReplayService().metadata(id);
        if (metadata == null) return doc;
        doc.append("kitType", metadata.kitId).append("ranked", metadata.ranked).append("arena", metadata.arenaId);
        List<String> winners = new ArrayList<>(), losers = new ArrayList<>();
        for (net.frozenorb.potpvp.replay.model.ReplayParticipant participant : metadata.participants)
            (participant.team == metadata.winnerTeam ? winners : losers).add(participant.uuid.toString());
        return doc.append("winningPlayers", winners).append("losingPlayers", losers);
    }

    private void setButtons(Map<Integer, Button> buttons) {
        this.buttons = buttons;
    }


}
