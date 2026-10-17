package net.frozenorb.potpvp.listener;

import net.minecraft.server.v1_7_R4.MinecraftServer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.craftbukkit.v1_7_R4.CraftWorld;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftTameableAnimal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.projectiles.ProjectileSource;

/**
 * Allows manually placed mobs in practice worlds and disables villager trading.
 */
public final class WorldEntityListener implements Listener {

    public void enableManualSpawning() {
        // Difficulty updates copy this flag back to worlds, so enable it at both levels.
        MinecraftServer.getServer().setSpawnAnimals(true);
        for (World world : Bukkit.getWorlds()) {
            allowManualSpawning(world);
        }
    }

    private void allowManualSpawning(World world) {
        // mSpigot otherwise kills animals on their first tick, even after a custom spawn.
        ((CraftWorld) world).getHandle().spigotConfig.mobsEnabled = true;
        world.setSpawnFlags(world.getAllowMonsters(), true);
        world.setGameRuleValue("doMobSpawning", "false");
        for (LivingEntity entity : world.getLivingEntities()) {
            disablePushing(entity);
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        allowManualSpawning(event.getWorld());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        disablePushing(event.getEntity());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        // Collision reduction is not saved to NBT; reapply it to loaded decorations.
        for (Entity entity : event.getChunk().getEntities()) {
            disablePushing(entity);
        }
    }

    private void disablePushing(Entity entity) {
        if (entity instanceof LivingEntity && !(entity instanceof Player)) {
            // mSpigot's entity shove is multiplied by (1 - Y). Keep block/selection boxes intact.
            net.minecraft.server.v1_7_R4.Entity handle = ((CraftEntity) entity).getHandle();
            handle.Y = 1.0F;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerInteract(PlayerInteractEntityEvent event) {
        if (event.getRightClicked() instanceof Villager
            || ((event.getRightClicked() instanceof Hanging || event.getRightClicked() instanceof Tameable)
                && !canEditEntities(event.getPlayer()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        Entity target = event.getEntity();
        if (target instanceof Player) return;
        // Filled item frames fire a damage event when their displayed item is removed.
        if ((target instanceof LivingEntity || target instanceof Hanging)
            && !canEditEntities(getPlayerSource(event.getDamager()))) {
            event.setCancelled(true);
            // Cats/wolves clear their sit goal BEFORE firing damage events, even if cancelled.
            if (target instanceof CraftTameableAnimal) {
                CraftTameableAnimal animal = (CraftTameableAnimal) target;
                if (animal.isSitting()) {
                    animal.setSitting(true);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        // Empty frames/paintings use a hanging-break event instead of a damage event.
        if (!canEditEntities(getPlayerSource(event.getRemover()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        if (!canEditEntities(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    private boolean canEditEntities(Player player) {
        return player != null && player.isOp() && player.getGameMode() == GameMode.CREATIVE
            && player.hasMetadata("Build");
    }

    private Player getPlayerSource(Entity source) {
        if (source instanceof Player) return (Player) source;
        if (source instanceof Projectile) {
            ProjectileSource shooter = ((Projectile) source).getShooter();
            return shooter instanceof Player ? (Player) shooter : null;
        }
        if (source instanceof TNTPrimed) {
            Entity igniter = ((TNTPrimed) source).getSource();
            return igniter instanceof Player ? (Player) igniter : null;
        }
        return null;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTradeOpen(InventoryOpenEvent event) {
        // Also covers merchant windows opened directly by another plugin.
        if (event.getInventory().getType() == InventoryType.MERCHANT) {
            event.setCancelled(true);
        }
    }
}
