package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.*;

public final class PoseidonsWrathAbilityListener implements Listener {
    private static final String ID = "poseidons_wrath";
    private static final int MAX_COMBO = 5;
    private static final long COMBO_WINDOW_MS = 3500L;
    private final SecretsPlugin plugin;
    private final NamespacedKey artifactKey;
    private final Map<UUID, Integer> combos = new HashMap<>();
    private final Map<UUID, Long> lastComboHit = new HashMap<>();
    private final Map<UUID, Long> prisonCooldowns = new HashMap<>();
    private final Map<UUID, Long> maelstromCooldowns = new HashMap<>();
    private final Map<UUID, Long> riptideCooldowns = new HashMap<>();
    private final Set<UUID> graspActive = new HashSet<>();

    public PoseidonsWrathAbilityListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.artifactKey = new NamespacedKey(plugin, "collectible_id");
        startPassiveTask();
    }

    private boolean isWeapon(ItemStack item) {
        return item != null && item.hasItemMeta()
                && ID.equals(item.getItemMeta().getPersistentDataContainer().get(artifactKey, PersistentDataType.STRING));
    }

    private boolean holding(Player player) {
        return isWeapon(player.getInventory().getItemInMainHand());
    }

    private boolean owns(Player player) {
        for (ItemStack item : player.getInventory().getContents()) if (isWeapon(item)) return true;
        return isWeapon(player.getInventory().getItemInOffHand());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAbilityInput(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        if (!holding(player)) return;
        Action action = event.getAction();

        if (player.isSneaking() && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            waterPrison(player);
            return;
        }
        if (player.isSneaking() && (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK)) {
            event.setCancelled(true);
            maelstrom(player);
            return;
        }
        if (!player.isSneaking() && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            riptideLaunch(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyDamageResetCombo(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !holding(victim)) return;
        if (combos.getOrDefault(victim.getUniqueId(), 0) > 0) {
            combos.remove(victim.getUniqueId());
            lastComboHit.remove(victim.getUniqueId());
            victim.sendActionBar(net.kyori.adventure.text.Component.text("§bPoseidon's Wrath combo reset"));
        }
    }

    @EventHandler
    public void onSneakSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (player.isSneaking() && holding(player)) maelstrom(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWeaponHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker) || !holding(attacker)
                || !(event.getEntity() instanceof LivingEntity target) || target.equals(attacker)) return;

        UUID id = attacker.getUniqueId();
        long now = System.currentTimeMillis();
        if (now - lastComboHit.getOrDefault(id, 0L) > COMBO_WINDOW_MS) combos.remove(id);
        lastComboHit.put(id, now);
        int combo = Math.min(MAX_COMBO, combos.getOrDefault(id, 0) + 1);
        combos.put(id, combo);
        attacker.sendActionBar(net.kyori.adventure.text.Component.text("§bAbyssal Grasp: " + combo + "/" + MAX_COMBO));

        if (combo == MAX_COMBO && graspActive.add(id)) {
            combos.remove(id);
            lastComboHit.remove(id);
            attacker.sendMessage(ChatColor.AQUA + "Abyssal Grasp unleashed!");
            abyssalGrasp(attacker);
        }
    }

    private void waterPrison(Player caster) {
        if (!ready(prisonCooldowns, caster, 45000L)) return;
        prisonCooldowns.put(caster.getUniqueId(), System.currentTimeMillis() + 45000L);
        double prisonRadius = 14.0 + (caster.getWorld().hasStorm() ? 3.0 : 0.0) + (caster.isInWater() ? 3.0 : 0.0);
        List<Player> targets = nearbyPlayers(caster, prisonRadius);
        if (targets.isEmpty()) {
            caster.sendMessage(ChatColor.GRAY + "No enemy players are close enough for Water Prison.");
            return;
        }
        World world = caster.getWorld();
        world.playSound(caster.getLocation(), Sound.BLOCK_CONDUIT_ACTIVATE, 1.4f, 0.7f);
        for (Player target : targets) {
            Location anchor = target.getLocation().clone().add(0, 1.2, 0);
            new BukkitRunnable() {
                int ticks = 0;
                @Override public void run() {
                    if (!target.isOnline() || target.isDead() || ticks >= 100 || !target.getWorld().equals(world)) {
                        cancel();
                        return;
                    }
                    target.setVelocity(new Vector(0, 0, 0));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 10, true, false, false));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 25, 250, true, false, false));
                    sphere(world, anchor, 1.15, Color.fromRGB(40, 180, 255));
                    target.getWorld().spawnParticle(Particle.BUBBLE_COLUMN_UP, target.getLocation().add(0, 0.6, 0), 5, 0.35, 0.5, 0.35, 0.02);
                    ticks += 5;
                }
            }.runTaskTimer(plugin, 0L, 5L);
        }
    }

    private void maelstrom(Player caster) {
        if (!ready(maelstromCooldowns, caster, 30000L)) return;
        maelstromCooldowns.put(caster.getUniqueId(), System.currentTimeMillis() + 30000L);
        Location center = caster.getLocation().clone();
        World world = caster.getWorld();
        world.playSound(center, Sound.ENTITY_DOLPHIN_SPLASH, 1.5f, 0.6f);
        new BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                if (ticks >= 100 || !caster.isOnline()) { cancel(); return; }
                double maelstromRadius = 13.0 + (caster.getWorld().hasStorm() ? 3.0 : 0.0) + (caster.isInWater() ? 3.0 : 0.0);
                for (Player target : nearbyPlayers(caster, maelstromRadius)) {
                    Vector pull = center.toVector().subtract(target.getLocation().toVector());
                    if (pull.lengthSquared() > 0.2) target.setVelocity(pull.normalize().multiply(0.55).setY(0.18));
                    if (ticks % 20 == 0) target.damage((caster.getWorld().hasStorm() || caster.isInWater()) ? 3.0 : 2.0, caster);
                }
                for (int i = 0; i < 36; i++) {
                    double angle = (Math.PI * 2 * i / 36.0) + ticks * 0.12;
                    double radius = 1.0 + (ticks % 30) * 0.16;
                    Location p = center.clone().add(Math.cos(angle) * radius, 0.25 + (ticks % 20) * 0.08, Math.sin(angle) * radius);
                    world.spawnParticle(Particle.SPLASH, p, 2, 0.08, 0.08, 0.08, 0.02);
                }
                ticks += 5;
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    private void abyssalGrasp(Player caster) {
        List<Player> targets = nearbyPlayers(caster, 22.0);
        if (targets.isEmpty()) {
            caster.sendMessage(ChatColor.GRAY + "Abyssal Grasp found no players in range.");
            graspActive.remove(caster.getUniqueId());
            return;
        }
        World world = caster.getWorld();
        world.playSound(caster.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 1.6f, 0.8f);
        Map<UUID, Location> releaseLocations = new HashMap<>();
        for (Player target : targets) releaseLocations.put(target.getUniqueId(), target.getLocation().clone());

        new BukkitRunnable() {
            int ticks = 0;
            @Override public void run() {
                if (ticks >= 200 || !caster.isOnline()) {
                    for (Player target : targets) {
                        if (!target.isOnline() || target.isDead()) continue;
                        target.removePotionEffect(PotionEffectType.SLOWNESS);
                        target.setVelocity(new Vector(0, -1.8, 0));
                        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_SPLASH, 1.0f, 0.7f);
                    }
                    graspActive.remove(caster.getUniqueId());
                    cancel();
                    return;
                }
                for (Player target : targets) {
                    if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) continue;
                    Location loc = target.getLocation();
                    target.setVelocity(new Vector(0, 0.12, 0));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 10, true, false, false));
                    target.damage(2.0, caster);
                    world.spawnParticle(Particle.SPLASH, loc.clone().add(0, 0.8, 0), 18, 0.5, 0.8, 0.5, 0.12);
                    world.spawnParticle(Particle.BUBBLE_COLUMN_UP, loc, 8, 0.4, 0.5, 0.4, 0.04);
                    tentacle(world, caster.getLocation(), loc);
                }
                ticks += 1;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void tentacle(World world, Location from, Location to) {
        Vector start = from.toVector().add(new Vector(0, 0.5, 0));
        Vector end = to.toVector().add(new Vector(0, 0.8, 0));
        Vector delta = end.clone().subtract(start);
        for (int i = 1; i <= 12; i++) {
            Location point = start.clone().add(delta.clone().multiply(i / 12.0));
            world.spawnParticle(Particle.DUST, point, 2, 0.08, 0.08, 0.08, 0,
                    new Particle.DustOptions(Color.fromRGB(30, 150, 255), 1.5f));
        }
    }

    private void sphere(World world, Location center, double radius, Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        for (int y = 0; y <= 10; y++) {
            double phi = Math.PI * y / 10.0;
            for (int x = 0; x < 20; x++) {
                double theta = Math.PI * 2 * x / 20.0;
                Location point = center.clone().add(
                        radius * Math.sin(phi) * Math.cos(theta),
                        radius * Math.cos(phi),
                        radius * Math.sin(phi) * Math.sin(theta));
                world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, dust);
            }
        }
    }

    private List<Player> nearbyPlayers(Player caster, double radius) {
        List<Player> result = new ArrayList<>();
        for (Entity entity : caster.getNearbyEntities(radius, radius, radius)) {
            if (entity instanceof Player target && !target.equals(caster)
                    && target.getLocation().distanceSquared(caster.getLocation()) <= radius * radius) result.add(target);
        }
        return result;
    }

    private void riptideLaunch(Player player) {
        if (!ready(riptideCooldowns, player, 2000L)) return;
        if (!player.isInWaterOrRain()) {
            player.sendMessage(ChatColor.AQUA + "Riptide needs water or rain.");
            return;
        }
        riptideCooldowns.put(player.getUniqueId(), System.currentTimeMillis() + 2000L);
        Vector launch = player.getEyeLocation().getDirection().normalize().multiply(2.5);
        player.setVelocity(launch);
        player.setFallDistance(0);
        player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation(), 30, 0.6, 0.6, 0.6, 0.15);
        player.getWorld().spawnParticle(Particle.BUBBLE, player.getLocation(), 24, 0.5, 0.5, 0.5, 0.08);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 1.0f, 1.0f);
    }

    private void startPassiveTask() {
        new BukkitRunnable() {
            @Override public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (!owns(player)) continue;
                    boolean submerged = player.isInWater();
                    player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 60, 0, true, false, false));
                    if (submerged) {
                        player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
                        player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 260, 0, true, false, false));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 60, 1, true, false, false));
                        player.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 0, true, false, false));
                        player.setRemainingAir(player.getMaximumAir());
                    }
                    player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation().add(0, 1, 0), 3, 0.35, 0.45, 0.35, 0.01);
                }
            }
        }.runTaskTimer(plugin, 1L, 40L);
    }

    private boolean ready(Map<UUID, Long> cooldowns, Player player, long cooldown) {
        long until = cooldowns.getOrDefault(player.getUniqueId(), 0L);
        if (System.currentTimeMillis() < until) {
            long seconds = Math.max(1, (until - System.currentTimeMillis() + 999) / 1000);
            player.sendMessage(ChatColor.GRAY + "Poseidon's Wrath cooldown: " + seconds + "s");
            return false;
        }
        return true;
    }
}
