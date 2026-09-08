package net.frozenorb.potpvp.replay.viewer;

import java.util.*;
import java.util.function.Predicate;
import net.frozenorb.potpvp.replay.recording.BukkitReplayState;
import net.frozenorb.potpvp.util.VisibilityUtils;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.util.Vector;

/** Reversible camera transaction. Construct before changing ownership, enter once, restore at most once. */
public final class ReplayViewerSession {
    private final Player player;
    private final Location location;
    private final GameMode gameMode;
    private final ItemStack[] inventory, armor;
    private final ItemStack cursor;
    private final int held, food, fire, level, totalExperience;
    private final double health, maxHealth;
    private final float saturation, exhaustion, experience, fallDistance, flySpeed, walkSpeed;
    private final boolean allowFlight, flying;
    private final Vector velocity;
    private final Collection<PotionEffect> effects;
    private final Scoreboard scoreboard;
    private final Map<UUID, Boolean> sees = new HashMap<>(), seenBy = new HashMap<>();
    private boolean restored, teleporting;

    public ReplayViewerSession(Player p) {
        player = p; location = p.getLocation().clone(); gameMode = p.getGameMode();
        inventory = BukkitReplayState.cloneItems(p.getInventory().getContents());
        armor = BukkitReplayState.cloneItems(p.getInventory().getArmorContents());
        cursor = p.getItemOnCursor() == null ? null : p.getItemOnCursor().clone();
        held = p.getInventory().getHeldItemSlot(); food = p.getFoodLevel(); fire = p.getFireTicks();
        health = p.getHealth(); maxHealth = p.getMaxHealth(); saturation = p.getSaturation(); exhaustion = p.getExhaustion();
        level = p.getLevel(); experience = p.getExp(); totalExperience = p.getTotalExperience(); fallDistance = p.getFallDistance();
        allowFlight = p.getAllowFlight(); flying = p.isFlying(); flySpeed = p.getFlySpeed(); walkSpeed = p.getWalkSpeed();
        velocity = p.getVelocity().clone(); effects = new ArrayList<>(p.getActivePotionEffects()); scoreboard = p.getScoreboard();
        for (Player other : Bukkit.getOnlinePlayers()) if (!other.equals(p)) {
            // Replay isolation is temporary, not the viewer's original visibility preference.
            if (net.frozenorb.potpvp.replay.ReplayService.isBusy(other.getUniqueId())) continue;
            sees.put(other.getUniqueId(), p.canSee(other)); seenBy.put(other.getUniqueId(), other.canSee(p));
        }
    }
    public void enter(Location camera) {
        player.closeInventory();
        player.getInventory().clear(); player.getInventory().setArmorContents(new ItemStack[4]); player.setItemOnCursor(null);
        player.setGameMode(GameMode.ADVENTURE);
        for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
        player.setFireTicks(0); player.setFallDistance(0); player.setVelocity(new Vector());
        player.setAllowFlight(true); player.setFlying(flying); player.setFoodLevel(20); player.setSaturation(20);
        for (Player other : Bukkit.getOnlinePlayers()) if (!other.equals(player)) { player.hidePlayer(other); other.hidePlayer(player); }
        teleport(camera);
        player.updateInventory();
        player.sendMessage(ChatColor.GREEN + "Use your hotbar to control the replay or leave. Playback controls are shared with everyone.");
    }
    public boolean isTeleporting() { return teleporting; }
    public void teleport(Location target) {
        teleporting = true;
        try { if (!player.teleport(target)) throw new IllegalStateException("Replay camera teleport was cancelled"); }
        finally { teleporting = false; }
    }
    public void restore(Predicate<UUID> stillWatching) {
        if (restored) return;
        restored = true;
        RuntimeException failure = null;
        // Each part gets an attempt even when an external listener rejects another restoration step.
        List<Runnable> steps = Arrays.asList(
            () -> { player.closeInventory(); teleport(location); },
            () -> { player.setGameMode(gameMode); player.getInventory().setContents(BukkitReplayState.cloneItems(inventory));
                player.getInventory().setArmorContents(BukkitReplayState.cloneItems(armor)); player.getInventory().setHeldItemSlot(held);
                player.setItemOnCursor(cursor == null ? null : cursor.clone()); player.updateInventory(); },
            () -> { player.setMaxHealth(maxHealth); player.setHealth(Math.min(health, maxHealth)); player.setFoodLevel(food);
                player.setSaturation(saturation); player.setExhaustion(exhaustion); player.setFireTicks(fire); player.setFallDistance(fallDistance); },
            () -> { player.setAllowFlight(allowFlight); if (allowFlight) player.setFlying(flying);
                player.setFlySpeed(flySpeed); player.setWalkSpeed(walkSpeed); player.setVelocity(velocity); },
            () -> { for (PotionEffect effect : player.getActivePotionEffects()) player.removePotionEffect(effect.getType());
                for (PotionEffect effect : effects) player.addPotionEffect(effect, true); },
            () -> { player.setTotalExperience(totalExperience); player.setLevel(level); player.setExp(experience); player.setScoreboard(scoreboard); },
            () -> {
                VisibilityUtils.updateVisibility(player);
                if (player.isOnline()) net.frozenorb.qlib.nametag.FrozenNametagHandler.reloadOthersFor(player);
                for (Player other : Bukkit.getOnlinePlayers()) if (!other.equals(player)) {
                    if (stillWatching.test(other.getUniqueId()) || Boolean.FALSE.equals(sees.get(other.getUniqueId()))) player.hidePlayer(other);
                    if (stillWatching.test(other.getUniqueId()) || Boolean.FALSE.equals(seenBy.get(other.getUniqueId()))) other.hidePlayer(player);
                }
            });
        for (Runnable step : steps) try { step.run(); }
        catch (RuntimeException ex) { if (failure == null) failure = ex; else failure.addSuppressed(ex); }
        if (failure != null) throw failure;
    }
}
