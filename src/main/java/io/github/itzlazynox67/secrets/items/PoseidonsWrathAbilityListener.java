package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.damage.DamageType;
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
    private final SecretsPlugin plugin;
    private final NamespacedKey artifactKey;
    private final Map<UUID, Integer> combos = new HashMap<>();
    private final Map<UUID, Long> prisonCooldowns = new HashMap<>();
    private final Map<UUID, Long> maelstromCooldowns = new HashMap<>();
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
        Player player = event.getPlayer();
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            if (isWeapon(event.getItem())) {
                event.setCancelled(true);
                PoseidonTrustShardListener.giveShard(plugin, player);
            }
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND || !holding(player)) return;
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
            victim.sendActionBar(net.kyori.adventure.text.Component.text("§bPoseidon's Wrath combo reset"));
        }
    }

    @EventHandler
    public void onSneakSwing(PlayerAnimationEvent event) {
        Player player = event.getPlayer();
        if (player.isSneaking() && holding(player)) maelstrom(player);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWeaponHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player protectedTarget
                && isPoseidonProtected(protectedTarget)
                && event.getDamager() instanceof Player attacker
                && holding(attacker)) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getDamager() instanceof Player attacker) || !holding(attacker)
                || !(event.getEntity() instanceof LivingEntity target) || target.equals(attacker)) return;
        // Abyssal Grasp counts only genuine mace smash damage, never ordinary melee hits or ability damage.
        if (!DamageType.MACE_SMASH.equals(event.getDamageSource().getDamageType())) return;

        UUID id = attacker.getUniqueId();
        // Hits during the active Grasp animation must not build the next combo.
        if (graspActive.contains(id)) return;

        int combo = Math.min(MAX_COMBO, combos.getOrDefault(id, 0) + 1);
        combos.put(id, combo);
        attacker.sendActionBar(net.kyori.adventure.text.Component.text("§bAbyssal Grasp: " + combo + "/" + MAX_COMBO));

        if (combo == MAX_COMBO && graspActive.add(id)) {
            combos.remove(id);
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
            Location anchor = target.getLocation().clone();
            int startingAir = target.getRemainingAir();
            new BukkitRunnable() {
                int ticks = 0;

                @Override public void run() {
                    if (!target.isOnline() || target.isDead() || ticks >= 100
                            || !target.getWorld().equals(world) || isPoseidonProtected(target)) {
                        if (target.isOnline()) {
                            target.setRemainingAir(Math.max(target.getRemainingAir(), startingAir));
                            target.removePotionEffect(PotionEffectType.SLOWNESS);
                            target.removePotionEffect(PotionEffectType.JUMP_BOOST);
                        }
                        cancel();
                        return;
                    }

                    // Keep the trapped player fixed at the centre of a large spherical water bubble.
                    if (target.getLocation().distanceSquared(anchor) > 0.0025) {
                        target.teleport(anchor);
                    }
                    target.setVelocity(new Vector(0, 0, 0));
                    target.setFallDistance(0);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 10, true, false, false));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 25, 250, true, false, false));
                    target.setRemainingAir(0);

                    Location bubbleCenter = anchor.clone().add(0, 1.8, 0);
                    // Render a lightweight bubble outline only twice per second.
                    if (ticks % 10 == 0) {
                        bubbleSphere(world, bubbleCenter, 2.4, 1.8);
                        world.spawnParticle(Particle.BUBBLE_COLUMN_UP, bubbleCenter, 4, 0.65, 0.8, 0.65, 0.01);
                    }
                    // Apply actual Minecraft drowning damage while the bubble holds the target.
                    if (ticks > 0 && ticks % 20 == 0) {
                        target.damage(2.0, org.bukkit.damage.DamageSource.builder(DamageType.DROWN).build());
                    }
                    ticks++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }
    }

    private void bubbleSphere(World world, Location center, double horizontalRadius, double verticalRadius) {
        // Three sparse latitude rings plus the top and bottom keep the bubble readable
        // without spawning hundreds of particles for every trapped player.
        int ringPoints = 8;
        double[] heights = {-0.72, 0.0, 0.72};
        for (double height : heights) {
            double ringRadius = Math.sqrt(1.0 - height * height);
            for (int i = 0; i < ringPoints; i++) {
                double angle = Math.PI * 2.0 * i / ringPoints;
                Location point = center.clone().add(
                        Math.cos(angle) * ringRadius * horizontalRadius,
                        height * verticalRadius,
                        Math.sin(angle) * ringRadius * horizontalRadius);
                world.spawnParticle(Particle.BUBBLE, point, 1, 0, 0, 0, 0);
            }
        }
        world.spawnParticle(Particle.BUBBLE, center.clone().add(0, verticalRadius, 0), 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.BUBBLE, center.clone().subtract(0, verticalRadius, 0), 1, 0, 0, 0, 0);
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
                // Visible rotating water funnel: splash bursts make the tornado easy to see,
                // with a smaller bubble trail to preserve performance.
                double spin = ticks * 0.22;
                for (int strand = 0; strand < 3; strand++) {
                    for (int step = 0; step < 7; step++) {
                        double height = 0.35 + step * 0.78;
                        double radius = 0.45 + (height / 5.8) * 2.15;
                        double angle = spin + strand * (Math.PI * 2.0 / 3.0) + step * 0.42;
                        Location swirl = center.clone().add(
                                Math.cos(angle) * radius,
                                height,
                                Math.sin(angle) * radius);
                        world.spawnParticle(Particle.SPLASH, swirl, 2, 0.08, 0.12, 0.08, 0.015);
                        if (step % 2 == 0) {
                            world.spawnParticle(Particle.BUBBLE, swirl, 1, 0.03, 0.05, 0.03, 0.01);
                        }
                    }
                }
                // A rotating splash ring marks the tornado's base.
                for (int i = 0; i < 8; i++) {
                    double angle = -spin * 1.7 + Math.PI * 2.0 * i / 8.0;
                    Location base = center.clone().add(Math.cos(angle) * 0.8, 0.15, Math.sin(angle) * 0.8);
                    world.spawnParticle(Particle.SPLASH, base, 2, 0.04, 0.04, 0.04, 0.01);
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
                    // Always clear both states when Grasp ends so the next combo starts at 0/5.
                    combos.remove(caster.getUniqueId());
                    graspActive.remove(caster.getUniqueId());
                    if (caster.isOnline()) caster.sendActionBar(net.kyori.adventure.text.Component.text("§bAbyssal Grasp ended — combo reset"));
                    cancel();
                    return;
                }
                for (Player target : targets) {
                    if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)
                            || isPoseidonProtected(target)) continue;
                    Location loc = target.getLocation();
                    // Kraken arms whip targets around the caster, with a pulsing lift and inward squeeze.
                    Vector fromCaster = loc.toVector().subtract(caster.getLocation().toVector());
                    Vector radial = fromCaster.clone();
                    radial.setY(0);
                    if (radial.lengthSquared() < 0.01) radial = new Vector(1, 0, 0);
                    radial.normalize();
                    Vector around = new Vector(-radial.getZ(), 0, radial.getX());
                    double pulse = Math.sin(ticks * 0.42 + target.getUniqueId().hashCode() * 0.01);
                    Vector fling = around.multiply(0.78)
                            .add(radial.clone().multiply((ticks / 12) % 2 == 0 ? 0.24 : -0.18))
                            .setY(ticks % 28 < 5 ? 0.48 : -0.08);
                    target.setVelocity(fling);
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, 4, true, false, false));
                    // Each squeeze pulse deals one heart; the tentacles remain visually active between pulses.
                    if (ticks % 10 == 0) {
                        target.setNoDamageTicks(0);
                        target.damage(2.0, caster);
                    }
                    if (ticks % 3 == 0) {
                        world.spawnParticle(Particle.BUBBLE, loc.clone().add(0, 0.9, 0), 3, 0.22, 0.45, 0.22, 0.015);
                        tentacle(world, caster.getLocation(), loc);
                    }
                }
                ticks += 1;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void tentacle(World world, Location from, Location to) {
        Location start = from.clone().add(0, 0.45, 0);
        Location end = to.clone().add(0, 0.85, 0);
        Vector direction = end.toVector().subtract(start.toVector());
        Vector side = new Vector(-direction.getZ(), 0, direction.getX());
        if (side.lengthSquared() < 0.001) side = new Vector(1, 0, 0);
        side.normalize();

        // Keep the original long, curved kraken-tentacle shape and restore its blue glow.
        double bend = Math.min(2.2, Math.max(0.65, direction.length() * 0.10));
        double phase = (System.currentTimeMillis() % 2400L) / 2400.0 * Math.PI * 2.0;
        Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(35, 145, 255), 1.35f);
        for (int i = 1; i <= 12; i++) {
            double t = i / 12.0;
            double curve = Math.sin(t * Math.PI) * bend;
            double wave = Math.sin(t * Math.PI * 2.0 + phase) * 0.22;
            Location point = start.clone()
                    .add(direction.clone().multiply(t))
                    .add(side.clone().multiply(curve + wave))
                    .add(0, Math.sin(t * Math.PI) * 0.35, 0);
            world.spawnParticle(Particle.DUST, point, 1, 0.025, 0.025, 0.025, 0, blue);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.BUBBLE, point, 1, 0, 0, 0, 0.01);
            }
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
            if (entity instanceof Player target && !target.equals(caster) && !isPoseidonProtected(target)
                    && target.getLocation().distanceSquared(caster.getLocation()) <= radius * radius) result.add(target);
        }
        return result;
    }

    private boolean isPoseidonProtected(Player target) {
        if (owns(target)) return true;
        for (Player holder : Bukkit.getOnlinePlayers()) {
            if (holder.equals(target) || !owns(holder)) continue;
            if (plugin.getConfig().getBoolean("poseidons_wrath.trusted."
                    + holder.getUniqueId() + "." + target.getUniqueId(), false)) return true;
        }
        return false;
    }

    private void riptideLaunch(Player player) {
        // Riptide is intentionally cooldown-free and silent.
        if (!player.isInWaterOrRain()) return;

        Vector launch = player.getEyeLocation().getDirection().normalize().multiply(4.5);
        player.setVelocity(launch);
        player.setFallDistance(0);
        player.getWorld().spawnParticle(Particle.SPLASH, player.getLocation(), 42, 0.7, 0.7, 0.7, 0.18);
        player.getWorld().spawnParticle(Particle.BUBBLE, player.getLocation(), 32, 0.6, 0.6, 0.6, 0.1);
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

    public boolean resetCooldowns(Player player) {
        UUID id = player.getUniqueId();
        prisonCooldowns.remove(id);
        maelstromCooldowns.remove(id);
        return true;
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
