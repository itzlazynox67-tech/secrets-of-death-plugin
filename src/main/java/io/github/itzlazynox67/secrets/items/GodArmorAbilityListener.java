package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

public final class GodArmorAbilityListener implements Listener {
    private final SecretsPlugin plugin;
    private final NamespacedKey idKey;
    private final Map<UUID, Long> leggingsCooldown = new HashMap<>();
    private final Map<UUID, Long> bootsCooldown = new HashMap<>();
    private final Map<UUID, Long> lastSneak = new HashMap<>();

    public GodArmorAbilityListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "collectible_id");
        new BukkitRunnable() {
            @Override public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    String helmet = id(player.getInventory().getHelmet());
                    String chest = id(player.getInventory().getChestplate());
                    String legs = id(player.getInventory().getLeggings());
                    String boots = id(player.getInventory().getBoots());

                    if ("god_chestplate".equals(chest)) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 1, true, false, true));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 60, 1, true, false, true));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 60, 0, true, false, true));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 2, true, false, true));
                        dust(player, 7);
                    }
                    if ("god_helmet".equals(helmet)) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 60, 0, true, false, true));
                        player.removePotionEffect(PotionEffectType.BLINDNESS);
                        player.removePotionEffect(PotionEffectType.DARKNESS);
                        player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
                        player.removePotionEffect(PotionEffectType.NAUSEA);
                        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1.7, 0), 2, 0.28, 0.22, 0.28, 0.005);
                    }
                    if ("god_leggings".equals(legs)) {
                        dust(player, 5);
                        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.9, 0), 1, 0.22, 0.25, 0.22, 0.005);
                    }
                    if ("god_boots".equals(boots)) {
                        dust(player, 5);
                        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 0.12, 0), 2, 0.3, 0.06, 0.3, 0.005);
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 20L);
    }

    private String id(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    private void dust(Player player, int count) {
        Particle.DustTransition transition = new Particle.DustTransition(
                Color.fromRGB(133, 0, 0), Color.fromRGB(242, 242, 242), 1.15f);
        player.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION,
                player.getLocation().add(0, 1.0, 0), count, 0.42, 0.58, 0.42, 0, transition);
    }

    @EventHandler
    public void onDoubleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking() || !"god_leggings".equals(id(event.getPlayer().getInventory().getLeggings()))) return;
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        long previous = lastSneak.getOrDefault(player.getUniqueId(), 0L);
        lastSneak.put(player.getUniqueId(), now);
        if (now - previous > 350L) return;
        UUID uuid = player.getUniqueId();
        long until = leggingsCooldown.getOrDefault(uuid, 0L);
        if (now < until) {
            player.sendMessage(ChatColor.GRAY + "Heavenstep cooldown: " + Math.max(1, (until - now + 999) / 1000) + "s");
            return;
        }

        Location origin = player.getLocation();
        Vector direction = origin.getDirection().setY(0);
        if (direction.lengthSquared() < 0.01) direction = new Vector(0, 0, 1);
        direction.normalize();
        Location destination = null;
        for (double distance = 8.0; distance >= 1.0; distance -= 0.5) {
            Location candidate = origin.clone().add(direction.clone().multiply(distance));
            candidate.setYaw(origin.getYaw());
            candidate.setPitch(origin.getPitch());
            if (candidate.getBlock().isPassable()
                    && candidate.clone().add(0, 1, 0).getBlock().isPassable()
                    && candidate.clone().subtract(0, 1, 0).getBlock().getType().isSolid()) {
                destination = candidate;
                break;
            }
        }
        if (destination == null) {
            player.sendMessage(ChatColor.GRAY + "There is no clear path for Heavenstep.");
            return;
        }
        leggingsCooldown.put(uuid, now + 18000L);
        Location from = player.getLocation().add(0, 1, 0);
        player.getWorld().spawnParticle(Particle.END_ROD, from, 22, 0.45, 0.65, 0.45, 0.04);
        dust(player, 24);
        player.teleport(destination);
        player.getWorld().spawnParticle(Particle.END_ROD, destination.clone().add(0, 1, 0), 28, 0.55, 0.7, 0.55, 0.04);
        player.getWorld().playSound(destination, Sound.ITEM_CHORUS_FRUIT_TELEPORT, 0.9f, 1.25f);
    }

    @EventHandler
    public void onGroundSlam(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)
                || event.getCause() != EntityDamageEvent.DamageCause.FALL
                || !"god_boots".equals(id(player.getInventory().getBoots()))
                || player.getFallDistance() < 6.0f) return;
        event.setCancelled(true);
        player.setFallDistance(0);
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (now < bootsCooldown.getOrDefault(uuid, 0L)) return;
        bootsCooldown.put(uuid, now + 12000L);

        Location center = player.getLocation();
        World world = player.getWorld();
        dust(player, 45);
        world.spawnParticle(Particle.END_ROD, center.clone().add(0, 0.15, 0), 45, 2.4, 0.12, 2.4, 0.08);
        world.spawnParticle(Particle.CLOUD, center.clone().add(0, 0.1, 0), 24, 1.6, 0.1, 1.6, 0.04);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.45f);
        for (Entity nearby : world.getNearbyEntities(center, 5.0, 3.0, 5.0)) {
            if (!(nearby instanceof LivingEntity target) || target.equals(player)
                    || target.getLocation().distanceSquared(center) > 25.0) continue;
            target.damage(8.0, player);
            Vector push = target.getLocation().toVector().subtract(center.toVector());
            if (push.lengthSquared() < 0.01) push = new Vector(0, 0, 1);
            push.normalize().multiply(1.05).setY(0.65);
            target.setVelocity(push);
        }
    }

    public boolean resetCooldowns(Player player) {
        UUID id = player.getUniqueId();
        boolean found = leggingsCooldown.remove(id) != null | bootsCooldown.remove(id) != null;
        lastSneak.remove(id);
        return found;
    }
}