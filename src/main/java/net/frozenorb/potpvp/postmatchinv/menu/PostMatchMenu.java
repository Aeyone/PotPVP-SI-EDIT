package net.frozenorb.potpvp.postmatchinv.menu;

import com.google.common.base.Preconditions;

import com.mongodb.client.model.Filters;
import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.kittype.HealingMethod;
import net.frozenorb.potpvp.match.MatchHandler;
import net.frozenorb.potpvp.postmatchinv.PostMatchPlayer;
import net.frozenorb.potpvp.util.InventoryUtils;
import net.frozenorb.potpvp.util.MongoUtils;
import net.frozenorb.qlib.menu.Button;
import net.frozenorb.qlib.menu.Menu;
import net.frozenorb.qlib.qLib;
import net.frozenorb.qlib.util.UUIDUtils;

import org.bson.Document;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;

public final class PostMatchMenu extends Menu {


    private final PostMatchPlayer target;
    private List<PostMatchPlayer> postMatchPlayerlist = new ArrayList<>();
    private String matchId;
    private UUID uuid;
    private UUID returnOwner;
    private java.util.function.Consumer<Player> returnMenu;
    public PostMatchMenu withReturn(UUID owner, java.util.function.Consumer<Player> menu) { returnOwner = owner; returnMenu = menu; return this; }

    public PostMatchMenu(PostMatchPlayer target, List<PostMatchPlayer> postMatchPlayerlist, String matchId) {
        this.target = Preconditions.checkNotNull(target, "target");
        this.postMatchPlayerlist = postMatchPlayerlist;
        this.matchId = matchId;
    }

    public PostMatchMenu(String matchId, UUID uuid) {
        this.matchId = matchId;
        this.uuid = uuid;
        this.target = null;
    }
    @Override
    public String getTitle(Player player) {
        return target == null ? "Loading Inventories" : "Inventory of " + UUIDUtils.name(target.getPlayerUuid());
    }

    @Override
    public int size(Map<Integer, Button> buttons) {
        return target == null ? 27 : super.size(buttons);
    }

    @Override
    public void openMenu(Player player) {
        if (target == null) {
            super.openMenu(player);
            org.bukkit.Bukkit.getScheduler().runTaskAsynchronously(PotPvPSI.getInstance(), () -> {
                try {
                    Document doc = MongoUtils.getCollection(MatchHandler.MONGO_COLLECTION_NAME).find(Filters.eq("_id", matchId)).first();
                    List<String> json = new ArrayList<>();
                    if (doc != null) {
                        Document stored = doc.get("postMatchPlayers", Document.class);
                        if (stored != null) for (String id : stored.keySet()) json.add(stored.get(id, Document.class).toJson());
                    }
                    org.bukkit.Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
                        if (!player.isOnline() || Menu.currentlyOpenedMenus.get(player.getName()) != this) return;
                        net.frozenorb.potpvp.replay.integration.ReplayMenus.safe(player, () -> {
                            List<PostMatchPlayer> snapshots = new ArrayList<>();
                            for (String data : json) snapshots.add(qLib.PLAIN_GSON.fromJson(data, PostMatchPlayer.class));
                            if (snapshots.isEmpty()) { player.sendMessage(ChatColor.RED + "Inventories for this match are not available yet."); return; }
                            PostMatchPlayer selected = snapshots.stream().filter(p -> p.getPlayerUuid().equals(uuid)).findFirst().orElse(null);
                            if (selected == null) { player.sendMessage(ChatColor.RED + "This player's inventory is not available for this match."); return; }
                            new PostMatchMenu(selected, snapshots, matchId).withReturn(returnOwner, returnMenu).openMenu(player);
                        });
                    });
                } catch (Exception ex) {
                    PotPvPSI.getInstance().getLogger().log(java.util.logging.Level.WARNING, "Cannot load inventories for " + matchId, ex);
                    org.bukkit.Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> {
                        if (player.isOnline()) player.sendMessage(ChatColor.RED + "Unable to load match inventories.");
                    });
                }
            });
            return;
        }
        if (this.postMatchPlayerlist.size() == 0) {
            player.sendMessage(ChatColor.RED + "Data for " + UUIDUtils.name(this.uuid) + " in " + this.matchId + " not found.");
            return;
        }
        super.openMenu(player);
    }

    @Override
    public Map<Integer, Button> getButtons(Player player) {
        Map<Integer, Button> buttons = new HashMap<>();
        if (target == null) {
            if (returnMenu != null) buttons.put(22, new net.frozenorb.potpvp.util.menu.MenuBackButton(returnMenu));
            return buttons;
        }
        int x = 0;
        int y = 0;

        List<ItemStack> targetInv = new ArrayList<>(Arrays.asList(target.getInventory()));

        // we want the hotbar (the first 9 items) to be at the bottom (end),
        // not the top (start) of the list, so we rotate them.
        for (int i = 0; i < 9; i++) {
            targetInv.add(targetInv.remove(0));
        }

        for (ItemStack inventoryItem : targetInv) {
            buttons.put(getSlot(x, y), Button.fromItem(inventoryItem));

            if (x++ > 7) {
                x = 0;
                y++;
            }
        }

        x = 3; // start armor backwards, helm first

        for (ItemStack armorItem : target.getArmor()) {
            buttons.put(getSlot(x--, y), Button.fromItem(armorItem));
        }

        y++; // advance line for status buttons

        int position = 0;
        buttons.put(getSlot(position++, y), new PostMatchHealthButton(target.getHealth()));
        buttons.put(getSlot(position++, y), new PostMatchFoodLevelButton(target.getHunger()));
        buttons.put(getSlot(position++, y), new PostMatchPotionEffectsButton(target.getPotionEffects()));

        HealingMethod healingMethod = target.getKitType() == null ? null : target.getKitType().getHealingMethod();

        if (healingMethod != null) {
            int count = healingMethod.count(targetInv.toArray(new ItemStack[targetInv.size()]));
            buttons.put(
                    getSlot(position++, y),
                    new PostMatchHealsLeftButton(
                        target.getPlayerUuid(),
                        healingMethod,
                        count,
                        target.getMissedPots()
                    )
            );
        }

        buttons.put(
                getSlot(position++, y),
                new PostMatchStatisticsButton(
                        target.getKitType(),
                        target.getKitType() == null ? null : target.getKitType().getHealingMethod(),
                        target.getTotalHits(),
                        target.getBlockedHits(),
                        target.getLongestCombo(),
                        target.getThrownHp(),
                        target.getMissedHp(),
                        target.getThrownDebuffs(),
                        target.getMissedDebuffs(),
                        target.getPlayerUuid()
                )
        );
        int index = 0;
        while (postMatchPlayerlist.get(index) != target) {
            index ++;
        }
        PostMatchPlayer otherPlayer = postMatchPlayerlist.get((index + 1) % postMatchPlayerlist.size());

        buttons.put(getSlot(8, y), new PostMatchSwapTargetButton(otherPlayer, postMatchPlayerlist, matchId, returnOwner, returnMenu));
        buttons.put(getSlot(position, y), new PostMatchProfileButton(target, this::openMenu));

        if (returnMenu != null && target.getPlayerUuid().equals(returnOwner)) {
            buttons.put(getSlot(position, y), new net.frozenorb.potpvp.util.menu.MenuBackButton(returnMenu));
        }

        return buttons;
    }

    @Override
    public void onClose(Player player) {
        InventoryUtils.resetInventoryDelayed(player);
    }

}
