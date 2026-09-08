package net.frozenorb.potpvp.replay.recording;

import net.frozenorb.potpvp.match.event.*;
import net.frozenorb.potpvp.replay.event.*;
import net.frozenorb.potpvp.replay.model.ReplayData.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.projectiles.ProjectileSource;

public final class ReplayCaptureListener implements Listener {
    private final ReplayRecordingManager recordings;
    private final Runnable flushBlocks;
    public ReplayCaptureListener(ReplayRecordingManager recordings, Runnable flushBlocks) { this.recordings = recordings; this.flushBlocks = flushBlocks; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void start(MatchCountdownStartEvent e) { recordings.start(e.getMatch()); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void end(MatchEndEvent e) { flushBlocks.run(); recordings.result(e.getMatch()); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void death(PlayerDeathEvent e) {
        MatchReplayRecorder r = recordings.player(e.getEntity().getUniqueId());
        recordings.observe(r, recorder -> recorder.death(e.getEntity()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void held(PlayerItemHeldEvent e) {
        recordings.observe(recordings.player(e.getPlayer().getUniqueId()), r -> r.held(e.getPlayer(), e.getNewSlot()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void teleport(PlayerTeleportEvent e) {
        MatchReplayRecorder recorder = recordings.player(e.getPlayer().getUniqueId());
        if (recorder == null || !recorder.alive(e.getPlayer().getUniqueId())) return;
        if (!e.getFrom().getWorld().equals(e.getTo().getWorld())) {
            recorder.truncate(); recordings.finish(recorder.match(), "WORLD_CHANGE");
        } else recordings.observe(recorder, r -> r.teleport(e.getPlayer(), e.getTo()));
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void health(PlayerHealthChangeEvent e) {
        recordings.observe(recordings.player(e.getPlayer().getUniqueId()), r -> r.health(e.getPlayer(), e.getNewHealth()));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void potionAdd(PotionEffectAddEvent e) {
        if (e.getEntity() instanceof Player) recordings.observe(recordings.player(e.getEntity().getUniqueId()),
            r -> r.potion((Player) e.getEntity(), e.getEffect(), true));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void potionRemove(PotionEffectRemoveEvent e) {
        if (e.getEntity() instanceof Player) recordings.observe(recordings.player(e.getEntity().getUniqueId()),
            r -> r.potion((Player) e.getEntity(), e.getEffect(), false));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void launch(ProjectileLaunchEvent e) { projectile(e.getEntity()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void fish(PlayerFishEvent e) { if (e.getState() == PlayerFishEvent.State.FISHING) projectile(e.getHook()); }
    private void projectile(Projectile entity) {
        ProjectileSource source = entity.getShooter();
        if (!(source instanceof Player)) return;
        Player player = (Player) source;
        recordings.observe(recordings.player(player.getUniqueId()), r -> { if (r.alive(player.getUniqueId())) r.spawn(entity, r.logicalId(player.getUniqueId())); });
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void impact(ProjectileHitEvent e) {
        recordings.observe(recordings.player(e.getEntity().getUniqueId()), r ->
            r.event(ReplayEventType.PROJECTILE_IMPACT, r.logicalId(e.getEntity().getUniqueId()), ReplayPayloads.position(BukkitReplayState.position(e.getEntity()))));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void drop(PlayerDropItemEvent e) {
        recordings.observe(recordings.player(e.getPlayer().getUniqueId()), r -> r.spawn(e.getItemDrop(), r.logicalId(e.getPlayer().getUniqueId())));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void item(ItemSpawnEvent e) {
        // Server-created drops have no shooter; bind once to the allocated match's full XYZ bounds.
        recordings.observe(recordings.at(e.getLocation()), r -> r.spawn(e.getEntity(), 0));
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pickup(PlayerPickupItemEvent e) {
        recordings.observe(recordings.player(e.getPlayer().getUniqueId()), r -> {
            int item = r.logicalId(e.getItem().getUniqueId());
            if (item != 0) r.event(ReplayEventType.ITEM_PICKUP, item, ReplayPayloads.number(r.logicalId(e.getPlayer().getUniqueId())));
        });
    }
}
