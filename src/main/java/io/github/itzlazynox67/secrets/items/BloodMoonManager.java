package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.LifeManager;
import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Display;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

/**
 * BLOOD MOON: deliberately conservative, resumable block processing.
 * It never force-loads chunks and limits block mutations per server tick.
 */
public final class BloodMoonManager {
    private static final long COOLDOWN_MS = 30L * 24L * 60L * 60L * 1000L;
    private final SecretsPlugin plugin;
    private final LifeManager lives;
    private final NamespacedKey collectibleKey;
    private final NamespacedKey unlockedKey;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private boolean active;
    private DescentTask descentTask;
    private SlowDestructionTask destructionTask;

    public BloodMoonManager(SecretsPlugin plugin, LifeManager lives) {
        this.plugin = plugin;
        this.lives = lives;
        this.collectibleKey = new NamespacedKey(plugin, "collectible_id");
        this.unlockedKey = new NamespacedKey(plugin, "bloodmoon_unlocked");
        for (String key : plugin.getConfig().getConfigurationSection("bloodmoon.cooldowns") == null
                ? Collections.<String>emptySet()
                : plugin.getConfig().getConfigurationSection("bloodmoon.cooldowns").getKeys(false)) {
            try { cooldowns.put(UUID.fromString(key), plugin.getConfig().getLong("bloodmoon.cooldowns." + key)); }
            catch (IllegalArgumentException ignored) {}
        }
    }

    public boolean isUnlockedBook(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        var pdc = item.getItemMeta().getPersistentDataContainer();
        return "book".equals(pdc.get(collectibleKey, PersistentDataType.STRING))
                && pdc.getOrDefault(unlockedKey, PersistentDataType.BYTE, (byte) 0) == (byte) 1;
    }

    public boolean activate(Player caster) {
        if (active) {
            caster.sendMessage(ChatColor.RED + "A BLOOD MOON is already active.");
            return false;
        }
        if (!hasUnlockedBook(caster)) {
            caster.sendMessage(ChatColor.RED + "You need the evolved Secrets book with BLOOD MOON unlocked.");
            return false;
        }
        long now = System.currentTimeMillis();
        long readyAt = cooldowns.getOrDefault(caster.getUniqueId(), 0L);
        if (now < readyAt) {
            long days = Math.max(1, (readyAt - now + 86_399_999L) / 86_400_000L);
            caster.sendMessage(ChatColor.RED + "BLOOD MOON cooldown: " + days + " day(s) remaining.");
            return false;
        }
        if (!lives.takeLife(caster)) {
            caster.sendMessage(ChatColor.RED + "You need at least one life available to activate BLOOD MOON.");
            return false;
        }

        cooldowns.put(caster.getUniqueId(), now + COOLDOWN_MS);
        saveCooldowns();
        active = true;
        Location impact = caster.getLocation().getBlock().getLocation().add(0.5, 0, 0.5);
        Bukkit.broadcastMessage(ChatColor.DARK_RED + "" + ChatColor.BOLD + "A BLOOD MOON has been summoned!");
        descentTask = new DescentTask(impact, caster.getUniqueId());
        descentTask.runTaskTimer(plugin, 1L, 2L);
        return true;
    }

    private boolean hasUnlockedBook(Player player) {
        for (ItemStack item : player.getInventory().getContents()) if (isUnlockedBook(item)) return true;
        for (ItemStack item : player.getInventory().getArmorContents()) if (isUnlockedBook(item)) return true;
        return isUnlockedBook(player.getInventory().getItemInOffHand());
    }

    public boolean stop() {
        if (!active) return false;
        active = false;
        if (descentTask != null) {
            descentTask.cancel();
            descentTask.removeSphere();
            descentTask = null;
        }
        if (destructionTask != null) {
            destructionTask.cancel();
            destructionTask = null;
        }
        Bukkit.broadcastMessage(ChatColor.GOLD + "BLOOD MOON was stopped by an operator. No further damage or block changes will occur.");
        return true;
    }

    public void resetCooldown(UUID playerId) {
        cooldowns.remove(playerId);
        saveCooldowns();
    }

    public String cooldownText(UUID playerId) {
        long left = cooldowns.getOrDefault(playerId, 0L) - System.currentTimeMillis();
        if (left <= 0) return "Ready";
        long days = left / 86_400_000L;
        long hours = (left % 86_400_000L) / 3_600_000L;
        return days + "d " + hours + "h";
    }

    private void saveCooldowns() {
        plugin.getConfig().set("bloodmoon.cooldowns", null);
        for (Map.Entry<UUID, Long> entry : cooldowns.entrySet())
            plugin.getConfig().set("bloodmoon.cooldowns." + entry.getKey(), entry.getValue());
        plugin.saveConfig();
    }

    private final class DescentTask extends BukkitRunnable {
        private final Location impact;
        private final UUID casterId;
        private double height = 110.0;
        private double visualRadius = 2.0;
        private int age;
        private ItemDisplay sphereDisplay;

        private DescentTask(Location impact, UUID casterId) {
            this.impact = impact.clone();
            this.casterId = casterId;
        }

        @Override public void run() {
            World world = impact.getWorld();
            if (world == null) { removeSphere(); active = false; descentTask = null; cancel(); return; }
            age++;
            height = Math.max(2.0, height - 0.12);
            visualRadius = Math.min(50.0, visualRadius + 0.08);
            Location center = impact.clone().add(0, height, 0);

            // One textured ItemDisplay renders the entire sphere; no swarm of block/entity pieces.
            if (sphereDisplay == null || !sphereDisplay.isValid()) {
                ItemStack sphereItem = new ItemStack(Material.PAPER);
                ItemMeta sphereMeta = sphereItem.getItemMeta();
                sphereMeta.setItemModel(new NamespacedKey("modeling", "blood_moon_sphere"));
                sphereItem.setItemMeta(sphereMeta);
                sphereDisplay = world.spawn(center, ItemDisplay.class, display -> {
                    display.setItemStack(sphereItem);
                    display.setBrightness(new Display.Brightness(15, 15));
                    display.setViewRange(2.0f);
                    display.setShadowRadius(0.0f);
                    display.setShadowStrength(0.0f);
                    display.setInterpolationDuration(2);
                });
            }
            sphereDisplay.teleport(center);
            float modelScale = (float) (visualRadius / 8.0);
            sphereDisplay.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0), new Quaternionf(),
                    new Vector3f(modelScale, modelScale, modelScale), new Quaternionf()));

            // Sparse, fixed particle budget; no entity swarm and no per-tick particle storm.
            if (age % 5 == 0) {
                Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(190, 0, 22), 2.0f);
                Particle.DustOptions black = new Particle.DustOptions(Color.fromRGB(18, 0, 3), 1.6f);
                for (int i = 0; i < 24; i++) {
                    double y = Math.acos(1 - 2.0 * (i + 0.5) / 24.0);
                    double angle = Math.PI * (1 + Math.sqrt(5)) * i;
                    double x = Math.cos(angle) * Math.sin(y);
                    double z = Math.sin(angle) * Math.sin(y);
                    double sy = Math.cos(y);
                    Location p = center.clone().add(x * visualRadius, sy * visualRadius, z * visualRadius);
                    world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, i % 3 == 0 ? black : red);
                }
                world.playSound(center, Sound.BLOCK_BEACON_AMBIENT, 0.45f, 0.45f);
            }

            if (height <= 2.0) {
                cancel();
                descentTask = null;
                impact(world);
            }
        }

        private void impact(World world) {
            if (sphereDisplay != null) { sphereDisplay.remove(); sphereDisplay = null; }
            world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, 4.0f, 0.55f);
            world.spawnParticle(Particle.EXPLOSION_EMITTER, impact.clone().add(0, 1, 0), 1);
            new ExplosionVisualTask(world, impact.clone().add(0, 1, 0)).runTaskTimer(plugin, 1L, 3L);

            // Normal Bukkit damage lets Totems of Undying activate through vanilla mechanics.
            for (Player target : world.getPlayers()) {
                if (target.getLocation().distanceSquared(impact) > 200.0 * 200.0) continue;
                target.setNoDamageTicks(0);
                target.damage(2048.0);
            }

            destructionTask = new SlowDestructionTask(impact.clone());
            destructionTask.runTaskTimer(plugin, 1L, 1L);
        }

        private void removeSphere() {
            if (sphereDisplay != null) { sphereDisplay.remove(); sphereDisplay = null; }
        }
    }

    /** A large 50-block-radius visual shockwave with a strict particle budget. */
    private final class ExplosionVisualTask extends BukkitRunnable {
        private final World world;
        private final Location center;
        private int age;
        private static final int POINTS = 72;
        private ExplosionVisualTask(World world, Location center) { this.world = world; this.center = center; }
        @Override public void run() {
            age++;
            double radius = Math.min(50.0, age * 4.0);
            Particle.DustOptions crimson = new Particle.DustOptions(Color.fromRGB(210, 0, 28), 2.8f);
            Particle.DustOptions shadow = new Particle.DustOptions(Color.fromRGB(22, 0, 4), 2.2f);
            for (int i = 0; i < POINTS; i++) {
                double y = 1.0 - 2.0 * (i + 0.5) / POINTS;
                double ring = Math.sqrt(1.0 - y * y);
                double angle = Math.PI * (1.0 + Math.sqrt(5.0)) * i;
                Location point = center.clone().add(Math.cos(angle) * ring * radius, y * radius, Math.sin(angle) * ring * radius);
                world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, i % 4 == 0 ? shadow : crimson);
            }
            if (age % 3 == 0) world.spawnParticle(Particle.CLOUD, center, 8, radius * 0.12, radius * 0.04, radius * 0.12, 0.01);
            if (radius >= 50.0) cancel();
        }
    }

    private final class SlowDestructionTask extends BukkitRunnable {
        private final List<ChunkWork> chunks = new ArrayList<>();
        private int chunkIndex;
        private ChunkWork current;
        private int xIndex;
        private int zIndex;
        private int y;
        private int blocksThisTick;
        private int pauseTicks;
        private int lastPausedBatch = -1;

        private SlowDestructionTask(Location center) {
            World world = center.getWorld();
            int centerChunkX = center.getBlockX() >> 4;
            int centerChunkZ = center.getBlockZ() >> 4;
            int chunkRadius = (int) Math.ceil(200.0 / 16.0);
            for (int cx = centerChunkX - chunkRadius; cx <= centerChunkX + chunkRadius; cx++) {
                for (int cz = centerChunkZ - chunkRadius; cz <= centerChunkZ + chunkRadius; cz++) {
                    double nearestX = Math.max(cx * 16.0, Math.min(center.getX(), cx * 16.0 + 16.0));
                    double nearestZ = Math.max(cz * 16.0, Math.min(center.getZ(), cz * 16.0 + 16.0));
                    if (Math.pow(nearestX - center.getX(), 2) + Math.pow(nearestZ - center.getZ(), 2) <= 200.0 * 200.0)
                        chunks.add(new ChunkWork(cx, cz, center));
                }
            }
            chunks.sort(Comparator.comparingDouble(c -> c.distanceSquared));
            this.y = world == null ? 0 : world.getMaxHeight() - 1;
        }

        @Override public void run() {
            if (pauseTicks > 0) { pauseTicks--; return; }
            if (current == null) {
                if (chunkIndex > 0 && chunkIndex % 4 == 0 && lastPausedBatch != chunkIndex / 4) {
                    lastPausedBatch = chunkIndex / 4;
                    pauseTicks = 100;
                    return;
                }
                if (chunkIndex >= chunks.size()) {
                    active = false;
                    destructionTask = null;
                    cancel();
                    plugin.getLogger().info("BLOOD MOON destruction queue completed.");
                    return;
                }
                // At most four chunks are grouped into a batch; block work within them remains throttled.
                int batchEnd = Math.min(chunks.size(), ((chunkIndex / 4) + 1) * 4);
                if (chunkIndex >= batchEnd) { pauseTicks = 20; return; }
                current = chunks.get(chunkIndex);
                if (!current.world.isChunkLoaded(current.x, current.z)) {
                    chunkIndex++;
                    current = null;
                    return;
                }
                xIndex = 0;
                zIndex = 0;
                y = current.world.getMaxHeight() - 1;
            }

            if (!current.world.isChunkLoaded(current.x, current.z)) {
                chunkIndex++; current = null; return;
            }

            int minY = current.world.getMinHeight();
            int inspected = 0;
            // Hard cap: no more than 64 block inspections/mutations in one server tick.
            while (inspected < 64 && y >= minY) {
                inspected++;
                int bx = current.x * 16 + xIndex;
                int bz = current.z * 16 + zIndex;
                double dx = bx + 0.5 - current.centerX;
                double dz = bz + 0.5 - current.centerZ;
                if (dx * dx + dz * dz <= 200.0 * 200.0) {
                    Material type = current.world.getBlockAt(bx, y, bz).getType();
                    if (type != Material.AIR && type != Material.CAVE_AIR && type != Material.VOID_AIR
                            && type != Material.BEDROCK) {
                        current.world.getBlockAt(bx, y, bz).setType(Material.AIR, false);

                    }
                }
                y--;
                if (y < minY) {
                    y = current.world.getMaxHeight() - 1;
                    zIndex++;
                    if (zIndex >= 16) { zIndex = 0; xIndex++; }
                    if (xIndex >= 16) { chunkIndex++; current = null; break; }
                }
            }
            // Extremely conservative cadence: at most 64 inspected blocks, then 9 ticks idle.
            pauseTicks = 9;
        }
    }

    private static final class ChunkWork {
        private final int x, z;
        private final World world;
        private final double distanceSquared;
        private final double centerX, centerZ;
        private ChunkWork(int x, int z, Location center) {
            this.x = x; this.z = z; this.world = center.getWorld();
            this.centerX = center.getX(); this.centerZ = center.getZ();
            double dx = (x * 16.0 + 8.0) - centerX;
            double dz = (z * 16.0 + 8.0) - centerZ;
            this.distanceSquared = dx * dx + dz * dz;
        }
    }
}
