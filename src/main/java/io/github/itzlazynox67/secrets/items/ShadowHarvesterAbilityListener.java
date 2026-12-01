package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.attribute.Attribute;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ShadowHarvesterAbilityListener implements Listener {
    private static final double THROW_RANGE = 32.0;
    private static final double THROW_STEP = 1.35;
    private static final double THROW_HITBOX = 1.25;
    private static final int SHADOW_ARMY_COUNT = 10;
    private static final long SHADOW_ARMY_COOLDOWN_MS = 180_000L;
    private static final long ETERNAL_HARVEST_COOLDOWN_MS = 240_000L;
    private final SecretsPlugin plugin;
    private final Map<UUID, ThrownWeapon> thrownWeapons = new HashMap<>();
    private final Map<UUID, Long> shadowArmyCooldowns = new HashMap<>();
    private final Map<UUID, Long> eternalHarvestCooldowns = new HashMap<>();
    private final Map<UUID, Long> abyssalCleaveCooldowns = new HashMap<>();
    private final Map<UUID, java.util.Set<UUID>> shadowTeams = new HashMap<>();
    private final Map<UUID, PendingTeamInvite> pendingTeamInvites = new HashMap<>();
    private final Map<UUID, java.util.List<UUID>> activeClones = new HashMap<>();
    private final Map<UUID, Long> eternalHarvestActiveUntil = new HashMap<>();
    private final java.util.Set<UUID> shadowWaveGuard = new java.util.HashSet<>();

    public ShadowHarvesterAbilityListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        loadShadowTeams();
        startPassiveParticles();
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        ItemStack held = event.getItem();
        if (!isShadowHarvester(held)) return;
        Player player = event.getPlayer();

        if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) {
            if (player.isSneaking()) {
                event.setCancelled(true);
                abyssalCleave(player);
            }
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        event.setCancelled(true);
        if (player.isSneaking()) teleportToLook(player);
        else throwWeapon(player, held);
    }

    @EventHandler
    public void onEternalHarvestKey(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!player.isSneaking() || !isShadowHarvester(player.getInventory().getItemInMainHand())) return;
        event.setCancelled(true);
        activateEternalHarvest(player);
    }

    private void summonShadowArmy(Player owner) {
        UUID ownerId = owner.getUniqueId();
        long now = System.currentTimeMillis();
        long readyAt = shadowArmyCooldowns.getOrDefault(ownerId, 0L);
        if (now < readyAt) {
            owner.sendMessage(ChatColor.DARK_PURPLE + "Shadow Army is recharging for "
                    + Math.max(1, (readyAt - now + 999) / 1000) + "s.");
            return;
        }
        if (activeClones.containsKey(ownerId) && !activeClones.get(ownerId).isEmpty()) {
            owner.sendMessage(ChatColor.DARK_PURPLE + "Your Shadow Army is already active.");
            return;
        }

        shadowArmyCooldowns.put(ownerId, now + SHADOW_ARMY_COOLDOWN_MS);
        java.util.List<UUID> cloneIds = new java.util.ArrayList<>();
        activeClones.put(ownerId, cloneIds);
        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta skullMeta = (SkullMeta) skull.getItemMeta();
        if (skullMeta != null) {
            skullMeta.setOwningPlayer(owner);
            skull.setItemMeta(skullMeta);
        }

        for (int i = 0; i < SHADOW_ARMY_COUNT; i++) {
            double angle = (Math.PI * 2.0 * i) / SHADOW_ARMY_COUNT;
            Location spawn = owner.getLocation().clone().add(Math.cos(angle) * 2.2, 0,
                    Math.sin(angle) * 2.2);
            Zombie clone = owner.getWorld().spawn(spawn, Zombie.class, zombie -> {
                zombie.setAdult();
                zombie.setCustomName(ChatColor.DARK_PURPLE + "Shadow Clone");
                zombie.setCustomNameVisible(false);
                zombie.setPersistent(false);
                zombie.setRemoveWhenFarAway(false);
                zombie.setCanPickupItems(false);
                zombie.setShouldBurnInDay(false);
                zombie.setSilent(true);
                zombie.setTarget(findNearestEnemy(owner, zombie.getLocation(), 28.0));
                if (zombie.getAttribute(Attribute.MAX_HEALTH) != null) {
                    zombie.getAttribute(Attribute.MAX_HEALTH).setBaseValue(30.0);
                    zombie.setHealth(30.0);
                }
                if (zombie.getAttribute(Attribute.ATTACK_DAMAGE) != null) {
                    zombie.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(8.0);
                }
                EntityEquipment equipment = zombie.getEquipment();
                if (equipment != null) {
                    equipment.setHelmet(skull.clone());
                    ItemStack[] armor = owner.getInventory().getArmorContents();
                    equipment.setBoots(armor[0] == null ? null : armor[0].clone());
                    equipment.setLeggings(armor[1] == null ? null : armor[1].clone());
                    equipment.setChestplate(armor[2] == null ? null : armor[2].clone());
                    ItemStack weapon = owner.getInventory().getItemInMainHand();
                    equipment.setItemInMainHand(weapon.clone());
                    equipment.setHelmetDropChance(0.0f);
                    equipment.setChestplateDropChance(0.0f);
                    equipment.setLeggingsDropChance(0.0f);
                    equipment.setBootsDropChance(0.0f);
                    equipment.setItemInMainHandDropChance(0.0f);
                }
            });
            cloneIds.add(clone.getUniqueId());
            spawnCloneBurst(spawn);
        }

        owner.sendMessage(ChatColor.DARK_PURPLE + "Shadow Army summoned: 10 clones are hunting your enemies.");
        owner.playSound(owner.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.8f, 0.65f);

        new BukkitRunnable() {
            private int ticks;
            @Override public void run() {
                Player holder = Bukkit.getPlayer(ownerId);
                java.util.List<UUID> ids = activeClones.get(ownerId);
                if (holder == null || !holder.isOnline() || ids == null || ticks++ >= 300) {
                    removeClones(ownerId);
                    if (holder != null && holder.isOnline()) {
                        holder.sendMessage(ChatColor.DARK_PURPLE + "Shadow Army has faded.");
                    }
                    cancel();
                    return;
                }
                for (UUID cloneId : new java.util.ArrayList<>(ids)) {
                    org.bukkit.entity.Entity entity = Bukkit.getEntity(cloneId);
                    if (!(entity instanceof Zombie zombie) || !zombie.isValid() || zombie.isDead()) {
                        ids.remove(cloneId);
                        continue;
                    }
                    Player target = findNearestEnemy(holder, zombie.getLocation(), 28.0);
                    if (target != null) zombie.setTarget(target);
                    else zombie.setTarget(null);
                    if (isEternalHarvestActive(ownerId)) {
                        zombie.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION,
                                zombie.getLocation().add(0, 1.65, 0), 5, 0.25, 0.2, 0.25, 0,
                                new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.0f));
                    }
                }
                if (ids.isEmpty()) {
                    activeClones.remove(ownerId);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 5L);
    }

    private UUID findCloneOwner(UUID cloneId) {
        for (Map.Entry<UUID, java.util.List<UUID>> entry : activeClones.entrySet()) {
            if (entry.getValue().contains(cloneId)) return entry.getKey();
        }
        return null;
    }

    private Player findNearestEnemy(Player owner, Location from, double range) {
        Player nearest = null;
        double nearestDistance = range * range;
        for (Player candidate : from.getWorld().getPlayers()) {
            if (candidate.getUniqueId().equals(owner.getUniqueId()) || candidate.isDead()
                    || !candidate.isOnline() || isSameScoreboardTeam(owner, candidate)) continue;
            double distance = candidate.getLocation().distanceSquared(from);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private boolean isSameScoreboardTeam(Player first, Player second) {
        if (first.getUniqueId().equals(second.getUniqueId())) return true;
        UUID firstOwner = findShadowTeamOwner(first.getUniqueId());
        UUID secondOwner = findShadowTeamOwner(second.getUniqueId());
        if (firstOwner != null || secondOwner != null) {
            return firstOwner != null && firstOwner.equals(secondOwner);
        }
        org.bukkit.scoreboard.Team firstTeam = first.getScoreboard().getEntryTeam(first.getName());
        org.bukkit.scoreboard.Team secondTeam = second.getScoreboard().getEntryTeam(second.getName());
        return firstTeam != null && firstTeam.equals(secondTeam);
    }

    private void loadShadowTeams() {
        org.bukkit.configuration.ConfigurationSection section =
                plugin.getConfig().getConfigurationSection("shadow-harvester-teams");
        if (section == null) return;
        for (String ownerText : section.getKeys(false)) {
            try {
                UUID ownerId = UUID.fromString(ownerText);
                java.util.Set<UUID> members = new java.util.HashSet<>();
                for (String memberText : section.getStringList(ownerText)) {
                    try { members.add(UUID.fromString(memberText)); }
                    catch (IllegalArgumentException ignored) { }
                }
                members.remove(ownerId);
                if (!members.isEmpty()) shadowTeams.put(ownerId, members);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    private void saveShadowTeams() {
        plugin.getConfig().set("shadow-harvester-teams", null);
        for (Map.Entry<UUID, java.util.Set<UUID>> entry : shadowTeams.entrySet()) {
            java.util.List<String> members = entry.getValue().stream().map(UUID::toString).sorted().toList();
            plugin.getConfig().set("shadow-harvester-teams." + entry.getKey(), members);
        }
        plugin.saveConfig();
    }

    private UUID findShadowTeamOwner(UUID playerId) {
        if (shadowTeams.containsKey(playerId)) return playerId;
        for (Map.Entry<UUID, java.util.Set<UUID>> entry : shadowTeams.entrySet()) {
            if (entry.getValue().contains(playerId)) return entry.getKey();
        }
        return null;
    }

    @EventHandler
    public void onShadowHarvesterPlayerInteract(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Player target)) return;
        Player actor = event.getPlayer();
        UUID actorId = actor.getUniqueId();
        UUID targetId = target.getUniqueId();

        PendingTeamInvite pending = pendingTeamInvites.get(actorId);
        if (pending != null && pending.ownerId.equals(targetId)) {
            event.setCancelled(true);
            if (System.currentTimeMillis() > pending.expiresAt) {
                pendingTeamInvites.remove(actorId);
                actor.sendMessage(ChatColor.GRAY + "That Shadow Harvester team invitation has expired.");
                return;
            }
            java.util.Set<UUID> members = shadowTeams.computeIfAbsent(targetId, ignored -> new java.util.HashSet<>());
            if (findShadowTeamOwner(actorId) != null) {
                pendingTeamInvites.remove(actorId);
                actor.sendMessage(ChatColor.RED + "You are already in a Shadow Harvester team.");
                return;
            }
            if (members.size() >= 4) {
                pendingTeamInvites.remove(actorId);
                actor.sendMessage(ChatColor.RED + "That Shadow Harvester team is full.");
                return;
            }
            members.add(actorId);
            pendingTeamInvites.remove(actorId);
            saveShadowTeams();
            actor.sendMessage(ChatColor.DARK_PURPLE + "You joined " + target.getName() + "'s Shadow Harvester team.");
            target.sendMessage(ChatColor.LIGHT_PURPLE + actor.getName() + " joined your team.");
            actor.playSound(actor.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
            target.playSound(target.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
            return;
        }

        if (!isShadowHarvester(actor.getInventory().getItemInMainHand())) return;
        event.setCancelled(true);
        if (actorId.equals(targetId)) return;

        UUID actorTeam = findShadowTeamOwner(actorId);
        if (actor.isSneaking()) {
            if (!actorId.equals(actorTeam)) {
                actor.sendMessage(ChatColor.GRAY + "Only the team holder can remove teammates.");
                return;
            }
            java.util.Set<UUID> members = shadowTeams.get(actorId);
            if (members == null || !members.remove(targetId)) {
                actor.sendMessage(ChatColor.GRAY + target.getName() + " is not on your team.");
                return;
            }
            if (members.isEmpty()) shadowTeams.remove(actorId);
            saveShadowTeams();
            actor.sendMessage(ChatColor.DARK_PURPLE + "Removed " + target.getName() + " from your team.");
            target.sendMessage(ChatColor.RED + "You were removed from " + actor.getName() + "'s Shadow Harvester team.");
            return;
        }

        if (actorTeam != null && !actorTeam.equals(actorId)) {
            actor.sendMessage(ChatColor.RED + "Only the team holder can invite players.");
            return;
        }
        if (findShadowTeamOwner(targetId) != null) {
            actor.sendMessage(ChatColor.RED + target.getName() + " is already in a Shadow Harvester team.");
            return;
        }
        java.util.Set<UUID> members = shadowTeams.get(actorId);
        if (members != null && members.size() >= 4) {
            actor.sendMessage(ChatColor.RED + "Your Shadow Harvester team is full (4 teammates maximum).");
            return;
        }
        pendingTeamInvites.put(targetId, new PendingTeamInvite(actorId, System.currentTimeMillis() + 30_000L));
        actor.sendMessage(ChatColor.LIGHT_PURPLE + "Team invitation sent to " + target.getName() + ".");
        target.sendMessage(ChatColor.DARK_PURPLE + actor.getName()
                + " invited you to their Shadow Harvester team. Right-click them while holding anything to accept (30 seconds).");
        target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
    }

    private void abyssalCleave(Player holder) {
        UUID id = holder.getUniqueId();
        long now = System.currentTimeMillis();
        long readyAt = abyssalCleaveCooldowns.getOrDefault(id, 0L);
        if (now < readyAt) {
            holder.sendMessage(ChatColor.DARK_PURPLE + "Abyssal Cleave is recharging for "
                    + Math.max(1, (readyAt - now + 999) / 1000) + "s.");
            return;
        }
        abyssalCleaveCooldowns.put(id, now + 90_000L);
        Location center = holder.getLocation().clone();
        World world = holder.getWorld();
        world.playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.4f, 0.65f);
        world.playSound(center, Sound.ENTITY_WITHER_SHOOT, 1.0f, 0.7f);

        Vector facing = holder.getLocation().getDirection().setY(0).normalize();
        if (facing.lengthSquared() < 0.001) facing = new Vector(0, 0, 1);
        Vector side = new Vector(-facing.getZ(), 0, facing.getX());
        Location slashCenter = center.clone().add(facing.clone().multiply(5.0)).add(0, 1.2, 0);
        for (int i = 0; i <= 36; i++) {
            double angle = Math.PI * i / 36.0;
            Vector offset = side.clone().multiply(Math.cos(angle) * 7.0)
                    .setY(Math.sin(angle) * 5.0);
            Location point = slashCenter.clone().add(offset);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, point, 5, 0.12, 0.12, 0.12, 0,
                    new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.3f));
            world.spawnParticle(Particle.SMOKE, point, 2, 0.15, 0.15, 0.15, 0.01);
        }

        for (Player victim : world.getPlayers()) {
            if (victim.equals(holder) || isSameScoreboardTeam(holder, victim)
                    || victim.getLocation().distanceSquared(center) > 400.0) continue;
            victim.damage(20.0, holder);
            victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1, true, false, true));
            Location hit = victim.getLocation().add(0, 1, 0);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, hit, 35, 0.8, 0.8, 0.8, 0.03,
                    new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.1f));
            world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
        }
        holder.sendMessage(ChatColor.DARK_PURPLE + "ABYSSAL CLEAVE!");
    }

    private void spawnCloneBurst(Location location) {
        location.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, location.clone().add(0, 1, 0),
                36, 0.45, 0.8, 0.45, 0.02,
                new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.0f));
        location.getWorld().spawnParticle(Particle.SMOKE, location, 18, 0.35, 0.25, 0.35, 0.03);
    }

    private void removeClones(UUID ownerId) {
        java.util.List<UUID> ids = activeClones.remove(ownerId);
        if (ids == null) return;
        for (UUID id : ids) {
            org.bukkit.entity.Entity entity = Bukkit.getEntity(id);
            if (entity != null && entity.isValid()) entity.remove();
        }
    }

    private void activateEternalHarvest(Player player) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long readyAt = eternalHarvestCooldowns.getOrDefault(id, 0L);
        if (now < readyAt) {
            player.sendMessage(ChatColor.DARK_PURPLE + "Eternal Harvest is recharging for "
                    + Math.max(1, (readyAt - now + 999) / 1000) + "s.");
            return;
        }
        eternalHarvestCooldowns.put(id, now + ETERNAL_HARVEST_COOLDOWN_MS);
        eternalHarvestActiveUntil.put(id, now + 10_000L);
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 200, 2, true, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 1, true, false, true));
        player.sendMessage(ChatColor.DARK_PURPLE + "ETERNAL HARVEST ACTIVATED!");
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.7f);
        new BukkitRunnable() {
            @Override public void run() {
                eternalHarvestActiveUntil.remove(id);
                Player holder = Bukkit.getPlayer(id);
                if (holder != null && holder.isOnline()) {
                    holder.sendMessage(ChatColor.DARK_PURPLE + "Eternal Harvest has ended.");
                }
            }
        }.runTaskLater(plugin, 200L);
    }

    private boolean isEternalHarvestActive(UUID id) {
        return eternalHarvestActiveUntil.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    @EventHandler
    public void onEternalHarvestHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Zombie clone && event.getEntity() instanceof Player cloneVictim) {
            UUID cloneOwnerId = findCloneOwner(clone.getUniqueId());
            Player cloneOwner = cloneOwnerId == null ? null : Bukkit.getPlayer(cloneOwnerId);
            if (cloneOwner != null && isEternalHarvestActive(cloneOwnerId)
                    && !isSameScoreboardTeam(cloneOwner, cloneVictim)) {
                Location hit = cloneVictim.getLocation();
                hit.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, hit, 12,
                        0.45, 0.5, 0.45, 0.02,
                        new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 0.9f));
                UUID ownerId = cloneOwner.getUniqueId();
                if (shadowWaveGuard.add(ownerId)) {
                    for (Player nearby : hit.getWorld().getPlayers()) {
                        if (nearby.equals(cloneVictim) || nearby.equals(cloneOwner)
                                || isSameScoreboardTeam(cloneOwner, nearby)
                                || nearby.getLocation().distanceSquared(hit) > 6.25) continue;
                        nearby.damage(1.0, cloneOwner);
                    }
                    Bukkit.getScheduler().runTaskLater(plugin, () -> shadowWaveGuard.remove(ownerId), 1L);
                }
            }
            return;
        }
        if (!(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof Player victim)
                || !isShadowHarvester(attacker.getInventory().getItemInMainHand())
                || !isEternalHarvestActive(attacker.getUniqueId())
                || isSameScoreboardTeam(attacker, victim)) return;

        UUID attackerId = attacker.getUniqueId();
        if (!shadowWaveGuard.add(attackerId)) return;
        attacker.setHealth(Math.min(attacker.getAttribute(Attribute.MAX_HEALTH).getValue(),
                attacker.getHealth() + 2.0));
        Location center = victim.getLocation();
        center.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, center, 28,
                1.0, 0.8, 1.0, 0.05,
                new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.0f));
        center.getWorld().playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 0.55f);
        for (Player nearby : center.getWorld().getPlayers()) {
            if (nearby.equals(victim) || nearby.equals(attacker) || isSameScoreboardTeam(attacker, nearby)
                    || nearby.getLocation().distanceSquared(center) > 16.0) continue;
            nearby.damage(2.0, attacker);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> shadowWaveGuard.remove(attackerId), 1L);
    }

    @EventHandler
    public void onEternalHarvestKill(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || !isEternalHarvestActive(killer.getUniqueId())
                || !isShadowHarvester(killer.getInventory().getItemInMainHand())) return;
        Location center = victim.getLocation();
        center.getWorld().playSound(center, Sound.ENTITY_WITHER_DEATH, 0.8f, 0.75f);
        center.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, center, 90,
                1.3, 1.0, 1.3, 0.08,
                new Particle.DustTransition(Color.fromRGB(145, 35, 255), Color.BLACK, 1.2f));
        for (Player nearby : center.getWorld().getPlayers()) {
            if (nearby.equals(killer) || isSameScoreboardTeam(killer, nearby)
                    || nearby.getLocation().distanceSquared(center) > 36.0) continue;
            nearby.damage(6.0, killer);
        }
    }

    private boolean isShadowHarvester(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        NamespacedKey key = new NamespacedKey(plugin, "collectible_id");
        return "shadow_harvester".equals(item.getItemMeta().getPersistentDataContainer()
                .get(key, PersistentDataType.STRING));
    }

    /*
     * The datapack's Shadow Harvester uses End Rods during its movement and
     * red-to-black dust at the stopping point. Keep those signature effects.
     */
    private void teleportToLook(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();
        double teleportRange = getTeleportRange(player);
        RayTraceResult hit = player.getWorld().rayTraceBlocks(eye, direction, teleportRange,
                FluidCollisionMode.NEVER, true);

        Location destination;
        if (hit != null && hit.getHitBlock() != null) {
            Block block = hit.getHitBlock();
            BlockFace face = hit.getHitBlockFace() == null ? BlockFace.UP : hit.getHitBlockFace();
            destination = findSafeSpot(block.getRelative(face).getLocation());
            if (destination == null) destination = findSafeSpot(block.getLocation().add(0, 1, 0));
        } else {
            destination = findSafeSpot(eye.clone().add(direction.clone().multiply(teleportRange)));
        }

        if (destination == null) {
            player.sendMessage(ChatColor.DARK_PURPLE + "There is no safe place to teleport where you are looking.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
            return;
        }

        Location from = player.getLocation();
        Location to = destination.setDirection(direction);
        from.getWorld().playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.15f);
        player.setFallDistance(0);
        player.teleport(to);
        player.setFallDistance(0);

        // Keep the departure effect at the old location.
        from.getWorld().spawnParticle(Particle.END_ROD, from.clone().add(0, 1, 0),
                180, 0.5, 1.0, 1.0, 0.12);
        to.getWorld().playSound(to, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.0f, 1.0f);

        // Send arrival particles directly to the teleported player after the destination
        // chunk has had time to load. World-wide particles sent on the teleport tick can
        // arrive before the client has loaded the far-away destination.
        new BukkitRunnable() {
            private int bursts;
            @Override public void run() {
                if (!player.isOnline() || !player.getWorld().equals(to.getWorld()) || bursts++ >= 6) {
                    cancel();
                    return;
                }
                // Use the player's live post-teleport position, not the old destination
                // snapshot, so the effect still renders after long-distance chunk changes.
                Location effect = player.getLocation().add(0, 1, 0);
                player.spawnParticle(Particle.END_ROD, effect, 220, 0.65, 1.0, 0.65, 0.14);
                player.spawnParticle(Particle.DUST_COLOR_TRANSITION, effect, 260,
                        0.65, 1.0, 0.65, 0.02,
                        new Particle.DustTransition(Color.fromRGB(255, 0, 0), Color.BLACK, 1.0f));
            }
        }.runTaskTimer(plugin, 5L, 3L);
    }

    private double getTeleportRange(Player player) {
        // Use the smaller of the client's render distance and the chunks sent by the server.
        int clientChunks = Math.max(2, player.getClientViewDistance());
        int serverChunks = player.getSendViewDistance();
        if (serverChunks < 2) serverChunks = player.getWorld().getViewDistance();
        if (serverChunks < 2) serverChunks = Bukkit.getViewDistance();

        return Math.max(32.0, Math.min(clientChunks, serverChunks) * 16.0);
    }

    private Location findSafeSpot(Location anchor) {
        World world = anchor.getWorld();
        if (world == null) return null;
        int baseX = anchor.getBlockX();
        int baseY = anchor.getBlockY();
        int baseZ = anchor.getBlockZ();

        for (int radius = 0; radius <= 3; radius++) {
            for (int dy = 2; dy >= -3; dy--) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (radius > 0 && Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        int x = baseX + dx, y = baseY + dy, z = baseZ + dz;
                        if (y <= world.getMinHeight() || y + 1 >= world.getMaxHeight()) continue;
                        Block feet = world.getBlockAt(x, y, z);
                        Block head = world.getBlockAt(x, y + 1, z);
                        Block floor = world.getBlockAt(x, y - 1, z);
                        if (feet.isPassable() && head.isPassable() && floor.getType().isSolid()
                                && !feet.isLiquid() && !head.isLiquid()) {
                            return new Location(world, x + 0.5, y, z + 0.5);
                        }
                    }
                }
            }
        }
        return null;
    }

    private void throwWeapon(Player player, ItemStack held) {
        if (thrownWeapons.values().stream().anyMatch(state -> state.ownerId.equals(player.getUniqueId()))) {
            player.sendMessage(ChatColor.GRAY + "Your Shadow Harvester is already thrown.");
            return;
        }

        int originalSlot = player.getInventory().getHeldItemSlot();
        ItemStack weapon = held.clone();
        player.getInventory().setItemInMainHand(new ItemStack(Material.AIR));

        // The normal artifact passive task cannot see the weapon while it is an ItemDisplay.
        // Extend the existing artifact buffs so throwing the weapon does not make them expire.
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.STRENGTH, 1200, 0, true, false, true));
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 1200, 0, true, false, true));
        player.addPotionEffect(new org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.SPEED, 1200, 1, true, false, true));

        Vector direction = player.getEyeLocation().getDirection().normalize();
        Location start = player.getEyeLocation().add(direction.clone().multiply(0.8));
        ItemDisplay display = player.getWorld().spawn(start, ItemDisplay.class, entity -> {
            entity.setItemStack(weapon.clone());
            entity.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.FIXED);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setPersistent(false);
            entity.setInvulnerable(true);
            entity.setGravity(false);
            entity.setInterpolationDuration(1);
            entity.setTeleportDuration(1);
        });

        UUID id = display.getUniqueId();
        ThrownWeapon state = new ThrownWeapon(player.getUniqueId(), weapon, display, originalSlot, direction);
        thrownWeapons.put(id, state);
        player.getWorld().playSound(start, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.85f);
        player.getWorld().spawnParticle(Particle.CRIT, start, 8, 0.12, 0.12, 0.12, 0.05);

        new BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                ThrownWeapon current = thrownWeapons.get(id);
                if (current == null || !display.isValid()) {
                    cancel();
                    return;
                }
                Player owner = Bukkit.getPlayer(current.ownerId);
                if (owner == null || !owner.isOnline()) {
                    finishThrow(id);
                    cancel();
                    return;
                }
                // Keep the same maximum throw range while using the faster per-tick travel speed.
                if (ticks++ >= (int) Math.ceil(THROW_RANGE / THROW_STEP)) {
                    startReturn(id);
                    cancel();
                    return;
                }

                Location previous = display.getLocation();
                Vector step = current.direction.clone().multiply(THROW_STEP);
                Location next = previous.clone().add(step);

                RayTraceResult blockHit = previous.getWorld().rayTraceBlocks(previous, current.direction,
                        THROW_STEP, FluidCollisionMode.NEVER, true);
                RayTraceResult entityHit = previous.getWorld().rayTraceEntities(previous, current.direction,
                        THROW_STEP, THROW_HITBOX, entity -> entity instanceof Player
                                && !entity.getUniqueId().equals(current.ownerId));

                if (entityHit != null && entityHit.getHitEntity() instanceof Player target) {
                    display.teleport(entityHit.getHitPosition().toLocation(previous.getWorld()));
                    spawnThrowTrail(display.getLocation());
                    target.getWorld().playSound(target.getLocation(), Sound.ITEM_TRIDENT_HIT, 1.0f, 0.8f);
                    target.getWorld().playSound(target.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.75f, 1.35f);
                    // The pull hit deals a small bonus hit of damage (one heart).
                    target.damage(2.0, owner);
                    // The hit player is tethered to the mace while it flies back to the holder.
                    startReturn(id, target);
                    cancel();
                    return;
                }
                if (blockHit != null) {
                    display.teleport(blockHit.getHitPosition().toLocation(previous.getWorld()));
                    spawnThrowTrail(display.getLocation());
                    display.getWorld().playSound(display.getLocation(), Sound.ITEM_TRIDENT_HIT_GROUND, 0.9f, 1.0f);
                    startReturn(id);
                    cancel();
                    return;
                }

                display.teleport(next);
                // Spin the actual mace in a flatter, horizontal boomerang-like plane.
                animateBoomerang(display, ticks);
                spawnThrowTrail(next);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void animateBoomerang(ItemDisplay display, int spinTick) {
        float spin = spinTick * 0.78f;
        float flatTilt = (float) Math.toRadians(78.0);
        display.setTransformation(new Transformation(
                new Vector3f(0.0f, 0.0f, 0.0f),
                new AxisAngle4f(spin, 0.0f, 1.0f, 0.0f),
                new Vector3f(1.18f, 1.18f, 1.18f),
                new AxisAngle4f(flatTilt, 1.0f, 0.0f, 0.0f)
        ));
    }

    private void startReturn(UUID id) {
        startReturn(id, null);
    }

    private void startReturn(UUID id, Player draggedPlayer) {
        ThrownWeapon state = thrownWeapons.get(id);
        if (state == null || state.returning) return;

        Player owner = Bukkit.getPlayer(state.ownerId);
        if (owner == null || !owner.isOnline() || !owner.getWorld().equals(state.display.getWorld())) {
            finishThrow(id);
            return;
        }

        state.returning = true;
        Location returnStart = state.display.getLocation().clone();
        final int returnDuration = Math.max(14,
                Math.min(32, (int) Math.ceil(returnStart.distance(owner.getLocation()) / 1.6)));
        Vector sideVector = new Vector(-state.direction.getZ(), 0.0, state.direction.getX());
        final Vector side = sideVector.lengthSquared() < 1.0E-6
                ? new Vector(1.0, 0.0, 0.0)
                : sideVector.normalize();

        new BukkitRunnable() {
            private int returnTick;

            @Override
            public void run() {
                ThrownWeapon current = thrownWeapons.get(id);
                if (current == null) {
                    cancel();
                    return;
                }
                Player holder = Bukkit.getPlayer(current.ownerId);
                if (holder == null || !holder.isOnline()
                        || !holder.getWorld().equals(current.display.getWorld())
                        || !current.display.isValid()) {
                    finishThrow(id);
                    cancel();
                    return;
                }

                returnTick++;
                double progress = Math.min(1.0, returnTick / (double) returnDuration);

                Vector facing = holder.getLocation().getDirection().clone();
                facing.setY(0.0);
                if (facing.lengthSquared() > 1.0E-6) facing.normalize().multiply(0.45);
                Location catchPoint = holder.getLocation().clone().add(facing).add(0.0, 1.2, 0.0);

                Vector travel = catchPoint.toVector().subtract(returnStart.toVector()).multiply(progress);
                double arc = Math.sin(Math.PI * progress);
                Location point = returnStart.clone().add(travel)
                        .add(side.clone().multiply(arc * 1.1))
                        .add(0.0, arc * 0.35, 0.0);

                current.display.teleport(point);
                animateBoomerang(current.display, 40 + returnTick);
                spawnThrowTrail(point);

                // Keep the player tethered to the returning mace horizontally,
                // but anchor the pull height to the holder so targets above the
                // holder are pulled DOWN toward them instead of following the mace upward.
                boolean playerStillBeingDragged = draggedPlayer != null && draggedPlayer.isOnline()
                        && draggedPlayer.getWorld().equals(holder.getWorld());
                if (playerStillBeingDragged) {
                    Location dragPoint = point.clone();
                    dragPoint.setY(holder.getLocation().getY() + 0.55);

                    Vector toMace = dragPoint.toVector().subtract(draggedPlayer.getLocation().toVector());
                    double distanceToMace = toMace.length();
                    if (distanceToMace > 0.65) {
                        double pullSpeed = Math.min(1.8, 0.55 + distanceToMace * 0.18);
                        draggedPlayer.setVelocity(toMace.normalize().multiply(pullSpeed));
                    }
                    spawnThrowTrail(draggedPlayer.getLocation().add(0.0, 1.0, 0.0));
                }

                // Don't return the weapon until the dragged player reaches the holder.
                boolean playerCaughtUp = !playerStillBeingDragged
                        || draggedPlayer.getLocation().distanceSquared(holder.getLocation()) <= 2.25;
                if (progress >= 1.0 && (playerCaughtUp || returnTick >= returnDuration + 35)) {
                    finishThrow(id);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnThrowTrail(Location location) {
        location.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, location, 3,
                0.08, 0.08, 0.08, 0.0,
                new Particle.DustTransition(Color.fromRGB(255, 0, 0), Color.BLACK, 0.9f));
    }

    private void spawnHarvesterBurst(Location center, int count) {
        center.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, center, count,
                0.5, 1.0, 0.5, 0.5,
                new Particle.DustTransition(Color.fromRGB(255, 0, 0), Color.BLACK, 1.0f));
    }

    private boolean hasShadowHarvester(Player player) {
        // Keep the passive effect active wherever the artifact is stored in the player's inventory.
        for (ItemStack item : player.getInventory().getContents()) {
            if (isShadowHarvester(item)) return true;
        }
        if (isShadowHarvester(player.getInventory().getItemInOffHand())) return true;
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (isShadowHarvester(armor)) return true;
        }

        // The weapon is temporarily removed from the inventory while its throw animation is active.
        UUID playerId = player.getUniqueId();
        return thrownWeapons.values().stream().anyMatch(state -> state.ownerId.equals(playerId));
    }

    /*
     * The datapack draws the holder's signature red-to-black dust ring on
     * the ground every five ticks, only while grounded and not invisible.
     */
    private void startPassiveParticles() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!hasShadowHarvester(player)) continue;
                if (player.isInvisible() || !player.isOnGround()) continue;
                Location base = player.getLocation();
                for (int i = 0; i < 32; i++) {
                    double angle = (Math.PI * 2.0 * i) / 32.0;
                    Location point = base.clone().add(Math.cos(angle), 0.1, Math.sin(angle));
                    point.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, point, 1,
                            0, 0, 0, 0,
                            new Particle.DustTransition(Color.fromRGB(255, 0, 0), Color.BLACK, 1.0f));
                }
            }
            // The datapack also gives dropped Shadow Harvester items their own red/black dust.
            for (World world : Bukkit.getWorlds()) {
                for (Item dropped : world.getEntitiesByClass(Item.class)) {
                    if (!isShadowHarvester(dropped.getItemStack())) continue;
                    world.spawnParticle(Particle.DUST_COLOR_TRANSITION, dropped.getLocation(), 5,
                            0.3, 0.3, 0.3, 1.0,
                            new Particle.DustTransition(Color.fromRGB(255, 0, 0), Color.BLACK, 1.0f));
                }
            }
        }, 5L, 5L);
    }

    private void finishThrow(UUID id) {
        ThrownWeapon state = thrownWeapons.remove(id);
        if (state == null) return;
        if (state.display.isValid()) state.display.remove();

        Player owner = Bukkit.getPlayer(state.ownerId);
        if (owner == null || !owner.isOnline()) {
            state.display.getWorld().dropItemNaturally(state.display.getLocation(), state.weapon);
            return;
        }

        int slot = state.originalSlot;
        ItemStack existing = owner.getInventory().getItem(slot);
        if (existing == null || existing.getType().isAir()) owner.getInventory().setItem(slot, state.weapon);
        else {
            Map<Integer, ItemStack> overflow = owner.getInventory().addItem(state.weapon);
            overflow.values().forEach(left -> owner.getWorld().dropItemNaturally(owner.getLocation(), left));
        }
        owner.playSound(owner.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.9f, 1.0f);
    }

    @EventHandler
    public void onHolderQuit(PlayerQuitEvent event) {
        UUID ownerId = event.getPlayer().getUniqueId();
        removeClones(ownerId);
        eternalHarvestActiveUntil.remove(ownerId);
        pendingTeamInvites.entrySet().removeIf(entry -> entry.getKey().equals(ownerId) || entry.getValue().ownerId.equals(ownerId));
        for (Map.Entry<UUID, ThrownWeapon> entry : new HashMap<>(thrownWeapons).entrySet()) {
            if (entry.getValue().ownerId.equals(ownerId)) finishThrow(entry.getKey());
        }
    }

    private static final class PendingTeamInvite {
        private final UUID ownerId;
        private final long expiresAt;
        private PendingTeamInvite(UUID ownerId, long expiresAt) {
            this.ownerId = ownerId;
            this.expiresAt = expiresAt;
        }
    }

    private static final class ThrownWeapon {
        private final UUID ownerId;
        private final ItemStack weapon;
        private final ItemDisplay display;
        private final int originalSlot;
        private final Vector direction;
        private boolean returning;

        private ThrownWeapon(UUID ownerId, ItemStack weapon, ItemDisplay display, int originalSlot, Vector direction) {
            this.ownerId = ownerId;
            this.weapon = weapon;
            this.display = display;
            this.originalSlot = originalSlot;
            this.direction = direction.clone();
        }
    }
}
