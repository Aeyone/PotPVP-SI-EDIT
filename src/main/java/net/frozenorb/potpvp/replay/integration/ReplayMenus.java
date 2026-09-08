package net.frozenorb.potpvp.replay.integration;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;

import net.frozenorb.potpvp.PotPvPSI;
import net.frozenorb.potpvp.kittype.KitType;
import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.potpvp.replay.menu.edit.EditReplayMenu;
import net.frozenorb.potpvp.replay.menu.edit.SavedReplayDraft;
import net.frozenorb.potpvp.replay.menu.match.ReplayMatchMenu;
import net.frozenorb.potpvp.replay.menu.record.RecordMenu;
import net.frozenorb.potpvp.replay.menu.saved.SavedReplaysMenu;
import net.frozenorb.potpvp.replay.menu.speed.ReplaySpeedMenu;
import net.frozenorb.potpvp.replay.playback.*;
import net.frozenorb.potpvp.replay.storage.ReplayLibrary;
import mkremins.fanciful.FancyMessage;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import static net.frozenorb.potpvp.PotPvPLang.LEFT_ARROW;
import static net.frozenorb.potpvp.PotPvPLang.RIGHT_ARROW;

/** GUI navigation and player-bound chat callbacks. Only /replay <matchId> is a registered replay command. */
public final class ReplayMenus implements Listener {
    private final ReplayService service;
    private final Map<UUID, SavedReplayDraft> renaming = new ConcurrentHashMap<>();
    private final Map<UUID, LinkedHashMap<String, Callback>> callbacks = new HashMap<>();
    private final Map<UUID, Long> clicks = new HashMap<>();
    private static final class Callback {
        final long expires = System.nanoTime() + 600000000000L;
        final Consumer<Player> action;
        Callback(Consumer<Player> action) { this.action = action; }
    }

    private static final class ReplayControl {
        final int slot;
        final ItemStack item;
        final BiConsumer<Player, ReplaySession> action;

        ReplayControl(int slot, ItemStack item, BiConsumer<Player, ReplaySession> action) {
            this.slot = slot;
            this.item = item;
            this.action = action;
        }
    }
    public ReplayMenus(ReplayService service) { this.service = service; }
    public static ItemStack item(Material material, int data, String name, String... lore) {
        ItemStack item = new ItemStack(material, 1, (short) data); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        List<String> lines = new ArrayList<>(); for (String line : lore) lines.add(ChatColor.translateAlternateColorCodes('&', line));
        meta.setLore(lines); item.setItemMeta(meta); return item;
    }
    public static void click(Player player, ClickType clickType, Runnable action) {
        if (!clickType.isLeftClick() && !clickType.isRightClick()) return;
        Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> safe(player, action));
    }
    public static void safe(Player player, Runnable action) {
        try { action.run(); }
        catch (RuntimeException ex) {
            player.sendMessage(ChatColor.RED + (ex.getMessage() == null ? "Unable to open this record." : ex.getMessage()));
            PotPvPSI.getInstance().getLogger().log(java.util.logging.Level.WARNING, "Record UI failed for " + player.getUniqueId(), ex);
        }
    }
    public void records(Player player, UUID target) {
        new RecordMenu(target).openMenu(player);
    }

    public void saved(Player player, UUID owner) {
        new SavedReplaysMenu(owner).openMenu(player);
    }

    public void match(Player player, String id, UUID listOwner, KitType kit) {
        match(player, id, listOwner, kit, null);
    }

    public void match(Player player, String id, UUID listOwner, KitType kit, Consumer<Player> returnList) {
        new ReplayMatchMenu(id, listOwner, kit, returnList).openMenu(player);
    }

    public void watch(Player p, String id) {
        id = net.frozenorb.potpvp.replay.storage.FileReplayRepository.parseId(id);
        p.closeInventory();
        if (service.playback().session(p) != null) service.leave(p, null);
        service.watch(p, id);
    }

    public void save(Player p, String id, KitType kit, Consumer<Player> back) {
        for (ReplayLibrary.Saved entry : service.library().saved(p.getUniqueId())) if (entry.replayId.equals(id)) {
            editor(p, new SavedReplayDraft(p.getUniqueId(), id, entry.name, new ItemStack(Material.getMaterial(entry.icon), 1, (short) entry.data), true, back));
            return;
        }

        if (!service.hasReplay(id)) throw new IllegalStateException("This replay is not available.");

        if (!p.isOp() && service.library().saved(p.getUniqueId()).size() >= ReplayLibrary.SAVED_LIMIT) {
            throw new IllegalStateException("Your saved replay folder is full (27/27).");
        }

        ItemStack icon = kit == null ? new ItemStack(Material.BOOK) : new ItemStack(kit.getIcon().getItemType(), 1, kit.getIcon().getData());
        editor(p, new SavedReplayDraft(p.getUniqueId(), id, kit.getDisplayName(), icon, false, back));
    }
    private void editor(Player player, SavedReplayDraft draft) {
        new EditReplayMenu(draft).openMenu(player);
    }

    public void rename(Player player, SavedReplayDraft draft) {
        checkOwner(player, draft);
        renaming.put(player.getUniqueId(), draft);
        player.closeInventory();
        player.sendMessage(ChatColor.YELLOW + "Enter a name (1-48 characters), or type cancel.");
    }

    public void commit(Player player, SavedReplayDraft draft, boolean delete, Runnable done) {
        checkOwner(player, draft);
        service.bookmark(player, new ReplayLibrary.Saved(draft.getId(), draft.getName(),
            draft.getIcon().getTypeId(), draft.getIcon().getDurability() & 65535), delete, done);
    }

    public void changed(Player player, SavedReplayDraft draft) {
        checkOwner(player, draft);
        if (draft.isEditing()) {
            commit(player, draft, false, () -> editor(player, draft));
        } else {
            editor(player, draft);
        }
    }

    private void checkOwner(Player player, SavedReplayDraft draft) {
        if (!draft.getOwner().equals(player.getUniqueId())) {
            throw new SecurityException("You can only edit your own saved replays.");
        }
    }

    private List<ReplayControl> controls(ReplaySession session) {
        boolean paused = session.clock().getState() != ReplayClock.State.PLAYING;

        List<ReplayControl> controls = new ArrayList<>();

        controls.add(new ReplayControl(
            0,
            item(
                Material.WATCH,
                0,
                LEFT_ARROW + "&b&lSpeed Setting" + RIGHT_ARROW
            ),
            (player, replay) ->
                new ReplaySpeedMenu(replay).openMenu(player)
        ));

        controls.add(new ReplayControl(
            3,
            item(
                Material.IRON_PLATE,
                0,
                LEFT_ARROW + "&e&lBackward 5 Seconds" + RIGHT_ARROW
            ),
            (player, replay) -> {
                replay.seek((replay.clock().getPlayhead() - 100) / 20);
                hotbar(player);
            }
        ));

        controls.add(new ReplayControl(
            4,
            item(
                Material.INK_SACK,
                paused ? 8 : 10,
                LEFT_ARROW
                    + (paused ? "&a&lPlay" : "&7&lPause")
                    + RIGHT_ARROW
            ),
            (player, replay) -> {
                if (replay.clock().getState() == ReplayClock.State.FINISHED) {
                    replay.restart();
                } else if (replay.clock().getState() == ReplayClock.State.PAUSED) {
                    replay.resume();
                } else {
                    replay.pause();
                }

                hotbar(player);
            }
        ));

        controls.add(new ReplayControl(
            5,
            item(
                Material.GOLD_PLATE,
                0,
                LEFT_ARROW + "&e&lForward 5 Seconds" + RIGHT_ARROW
            ),
            (player, replay) -> {
                replay.seek((replay.clock().getPlayhead() + 100) / 20);
                hotbar(player);
            }
        ));

        controls.add(new ReplayControl(
            8,
            item(
                Material.FIRE,
                0,
                LEFT_ARROW + "&c&lExit Replay" + RIGHT_ARROW
            ),
            (player, replay) -> {
                player.closeInventory();
                service.leave(player, null);
            }
        ));

        return controls;
    }

    public void hotbar(Player p) {
        ReplaySession session = service.playback().session(p);
        if (session == null) {
            return;
        }

        p.getInventory().clear();

        for (ReplayControl control : controls(session)) {
            p.getInventory().setItem(control.slot, control.item);
        }

        p.updateInventory();
    }

    public void control(Player p) {
        long now = System.nanoTime();
        Long previous = clicks.put(p.getUniqueId(), now);

        if (previous != null && now - previous < 150000000L) {
            return;
        }

        ReplaySession session = service.playback().session(p);
        if (session == null) {
            return;
        }

        int slot = p.getInventory().getHeldItemSlot();

        safe(p, () -> {
            for (ReplayControl control : controls(session)) {
                if (control.slot == slot) {
                    control.action.accept(p, session);
                    return;
                }
            }
        });
    }
    private String callback(Player p, String matchId, Consumer<Player> action) {
        String id = net.frozenorb.potpvp.replay.storage.FileReplayRepository.parseId(matchId);
        LinkedHashMap<String, Callback> actions = callbacks.computeIfAbsent(p.getUniqueId(), ignored -> new LinkedHashMap<>());
        actions.remove(id);
        while (actions.size() >= 32) actions.remove(actions.keySet().iterator().next());
        actions.put(id, new Callback(action));
        return "/__record " + id;
    }
    public void replayLine(Player p, String id, KitType kit) {
        if (!service.hasReplay(id)) return;
        p.sendMessage("\n");
        new FancyMessage("Match Replay: ").color(ChatColor.GRAY).then("[Watch]").color(ChatColor.AQUA)
            .command("/replay " + id).tooltip(ChatColor.GREEN + "Click to view a replay of this fight.")
            .then(" ").then("[Save]").color(ChatColor.GREEN)
            .command(callback(p, id, v -> save(v, id, kit, null))).tooltip(ChatColor.GREEN + "Click to save this replay of this fight.").send(p);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void callback(PlayerCommandPreprocessEvent e) {
        if (!e.getMessage().startsWith("/__record ")) return;
        e.setCancelled(true); String id = e.getMessage().substring(10);
        Map<String, Callback> actions = callbacks.get(e.getPlayer().getUniqueId()); Callback action = actions == null ? null : actions.get(id);
        if (action == null || System.nanoTime() > action.expires) { e.getPlayer().sendMessage(ChatColor.RED + "This record link has expired. Open Record in Stats to continue."); return; }
        safe(e.getPlayer(), () -> action.action.accept(e.getPlayer()));
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void chat(AsyncPlayerChatEvent e) {
        SavedReplayDraft draft = renaming.remove(e.getPlayer().getUniqueId()); if (draft == null) return;
        e.setCancelled(true); String input = ChatColor.stripColor(e.getMessage()).trim();
        Bukkit.getScheduler().runTask(PotPvPSI.getInstance(), () -> safe(e.getPlayer(), () -> {
            if (!e.getPlayer().isOnline()) return;
            if (input.equalsIgnoreCase("cancel")) { editor(e.getPlayer(), draft); return; }
            if (input.isEmpty() || input.length() > 48 || input.indexOf('&') >= 0 || input.chars().anyMatch(c -> Character.isISOControl(c))) {
                renaming.put(draft.getOwner(), draft); e.getPlayer().sendMessage(ChatColor.RED + "Use 1-48 plain text characters, or type cancel."); return;
            }
            draft.setName(input); changed(e.getPlayer(), draft);
        }));
    }
    @EventHandler public void quit(PlayerQuitEvent e) { renaming.remove(e.getPlayer().getUniqueId()); callbacks.remove(e.getPlayer().getUniqueId()); clicks.remove(e.getPlayer().getUniqueId()); }
}
