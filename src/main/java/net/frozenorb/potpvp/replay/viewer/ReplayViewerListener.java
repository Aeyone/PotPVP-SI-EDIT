package net.frozenorb.potpvp.replay.viewer;

import net.frozenorb.potpvp.replay.ReplayService;
import net.frozenorb.potpvp.replay.playback.ReplaySession;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;

public final class ReplayViewerListener implements Listener {
    private final ReplayService service;
    public ReplayViewerListener(ReplayService service) { this.service = service; }
    private boolean busy(Entity entity) { return entity instanceof Player && service.busy(entity.getUniqueId()); }
    private void correctBlocks(Player player, org.bukkit.block.Block block) {
        ReplaySession session = service.playback().session(player);
        if (session != null) session.correctBlocks(player, block);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void quit(PlayerQuitEvent e) { service.leave(e.getPlayer(), null); }
    @EventHandler(priority = EventPriority.LOWEST)
    public void death(PlayerDeathEvent e) { if (busy(e.getEntity())) service.leave(e.getEntity(), null); }
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void kick(PlayerKickEvent e) { service.leave(e.getPlayer(), null); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void damage(EntityDamageEvent e) {
        if (busy(e.getEntity())) e.setCancelled(true);
        if (e instanceof EntityDamageByEntityEvent) {
            Entity source = ((EntityDamageByEntityEvent) e).getDamager();
            if (busy(source) || source instanceof Projectile && ((Projectile) source).getShooter() instanceof Player
                && busy((Player) ((Projectile) source).getShooter())) e.setCancelled(true);
        }
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void preventDamageEarly(EntityDamageEvent e) { damage(e); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void interact(PlayerInteractEvent e) {
        if (busy(e.getPlayer())) {
            e.setCancelled(true); e.setUseItemInHand(Event.Result.DENY); e.setUseInteractedBlock(Event.Result.DENY);
            correctBlocks(e.getPlayer(), e.getClickedBlock());
            if (e.getAction() != Action.PHYSICAL) service.menus().control(e.getPlayer());
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void entity(PlayerInteractEntityEvent e) { if (busy(e.getPlayer()) || busy(e.getRightClicked())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void pickup(PlayerPickupItemEvent e) { if (busy(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void drop(PlayerDropItemEvent e) { if (busy(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void place(BlockPlaceEvent e) {
        if (busy(e.getPlayer())) {
            e.setCancelled(true); e.setBuild(false);
            correctBlocks(e.getPlayer(), e.getBlock());
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void breaking(BlockBreakEvent e) {
        if (busy(e.getPlayer())) {
            e.setCancelled(true); e.setExpToDrop(0);
            correctBlocks(e.getPlayer(), e.getBlock());
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void blockDamage(BlockDamageEvent e) {
        if (busy(e.getPlayer())) {
            e.setCancelled(true); e.setInstaBreak(false);
            correctBlocks(e.getPlayer(), e.getBlock());
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void empty(PlayerBucketEmptyEvent e) { if (busy(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void fill(PlayerBucketFillEvent e) { if (busy(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void click(InventoryClickEvent e) { if (busy(e.getWhoClicked())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e) { if (busy(e.getWhoClicked())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void creative(InventoryCreativeEvent e) {
        if (busy(e.getWhoClicked())) {
            e.setCancelled(true);
            org.bukkit.Bukkit.getScheduler().runTask(net.frozenorb.potpvp.PotPvPSI.getInstance(), () -> ((Player) e.getWhoClicked()).updateInventory());
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void hunger(FoodLevelChangeEvent e) { if (busy(e.getEntity())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void combust(EntityCombustEvent e) { if (busy(e.getEntity())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void target(EntityTargetEvent e) { if (e.getTarget() != null && busy(e.getTarget())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void consume(PlayerItemConsumeEvent e) { if (busy(e.getPlayer())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void launch(ProjectileLaunchEvent e) { if (e.getEntity().getShooter() instanceof Player && busy((Player) e.getEntity().getShooter())) e.setCancelled(true); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void splash(PotionSplashEvent e) { for (LivingEntity entity : e.getAffectedEntities()) if (busy(entity)) e.setIntensity(entity, 0); }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void move(PlayerMoveEvent e) {
        ReplaySession session = service.playback().session(e.getPlayer());
        if (session != null && !session.viewerState(e.getPlayer()).isTeleporting() && e.getTo() != null && !session.arena().contains(e.getTo())) e.setTo(e.getFrom());
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void teleport(PlayerTeleportEvent e) {
        ReplaySession session = service.playback().session(e.getPlayer());
        if (session != null && !session.viewerState(e.getPlayer()).isTeleporting()) e.setCancelled(true);
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void command(PlayerCommandPreprocessEvent e) {
        if (!busy(e.getPlayer())) return;
        String label = e.getMessage().split(" ", 2)[0];
        if (!label.equalsIgnoreCase("/replay") && !label.equalsIgnoreCase("/unfollow") && !label.equals("/__record") && !label.equalsIgnoreCase("/checkPostMatchInv") && !label.equals("/_")) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§eExit the replay before using other commands..");
        }
    }
    @EventHandler(priority = EventPriority.MONITOR)
    public void join(PlayerJoinEvent e) {
        for (ReplaySession session : service.playback().sessions()) {
            for (Player viewer : session.viewers()) { viewer.hidePlayer(e.getPlayer()); e.getPlayer().hidePlayer(viewer); }
        }
    }
}
