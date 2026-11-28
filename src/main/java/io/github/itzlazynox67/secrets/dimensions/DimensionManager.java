package io.github.itzlazynox67.secrets.dimensions;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.Component;

import java.util.Random;

public final class DimensionManager implements Listener {
    private static final String DISGRACE_NAME = "disgrace";
    private static final String HONORED_NAME = "honored";
    private static final int HONORED_TRIGGER_Y = 300;
    private static final int HONORED_EXIT_Y = 55;
    private static final int DIMENSION_SPAWN_Y = 80;

    private final SecretsPlugin plugin;
    private World overworld;
    private World disgrace;
    private World honored;
    private BukkitTask wardenTask;

    public DimensionManager(SecretsPlugin plugin) {
        this.plugin = plugin;
    }

    public void enable() {
        overworld = Bukkit.getWorlds().stream()
                .filter(w -> w.getEnvironment() == World.Environment.NORMAL)
                .findFirst().orElse(Bukkit.getWorld("world"));
        if (overworld == null) {
            plugin.getLogger().severe("Could not find the main Overworld; dimensions were not enabled.");
            return;
        }

        disgrace = createVoidWorld(DISGRACE_NAME);
        honored = createVoidWorld(HONORED_NAME);
        configureWorld(disgrace, true);
        configureWorld(honored, false);
        createDisgraceGround(new Location(disgrace, 0, DIMENSION_SPAWN_Y, 0));
        buildDisgracePortal();
        buildHonoredIslands();

        Bukkit.getPluginManager().registerEvents(this, plugin);
        wardenTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            trySpawnWardens();
            applyDisgraceDarkness();
        }, 200L, 100L);
        plugin.getLogger().info("Disgrace and Honored dimensions enabled.");
    }

    public void disable() {
        if (wardenTask != null) wardenTask.cancel();
    }

    private World createVoidWorld(String name) {
        World existing = Bukkit.getWorld(name);
        if (existing != null) return existing;
        WorldCreator creator = new WorldCreator(name);
        creator.environment(World.Environment.NORMAL);
        creator.generator(new VoidGenerator());
        creator.generateStructures(false);
        World world = Bukkit.createWorld(creator);
        if (world == null) throw new IllegalStateException("Could not create dimension world: " + name);
        return world;
    }

    private void configureWorld(World world, boolean dark) {
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setTime(dark ? 18000L : 6000L);
        world.setStorm(false);
        world.setThundering(false);
        world.setDifficulty(dark ? Difficulty.HARD : Difficulty.NORMAL);
        world.setSpawnLocation(0, DIMENSION_SPAWN_Y, 0);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        Player player = event.getPlayer();
        Location to = event.getTo();
        World world = player.getWorld();

        // Show dimension-relative coordinates so the worlds feel far below/above the Overworld.
        if (world.equals(disgrace) || world.equals(honored)) {
            showDimensionCoordinates(player, to);
        }

        if (world.equals(overworld)) {
            // Falling below the Overworld's legal floor simulates passing beneath bedrock.
            if (to.getY() <= overworld.getMinHeight() + 1) {
                Location arrival = new Location(disgrace, to.getX(), DIMENSION_SPAWN_Y, to.getZ(),
                        to.getYaw(), to.getPitch());
                createDisgraceGround(arrival);
                player.teleport(arrival);
                player.sendMessage(ChatColor.DARK_GRAY + "You have fallen into Disgrace.");
                return;
            }

            // The trigger is deliberately below the build ceiling so it works on standard Paper.
            if (to.getY() >= HONORED_TRIGGER_Y) {
                Location arrival = new Location(honored, to.getX(), DIMENSION_SPAWN_Y, to.getZ(),
                        to.getYaw(), to.getPitch());
                createHonoredApproach(arrival);
                player.teleport(arrival);
                player.sendMessage(ChatColor.AQUA + "You have ascended into Honored.");
                return;
            }
        }

        if (world.equals(disgrace) && isInsideDisgracePortal(to)) {
            Location spawn = overworld.getSpawnLocation().clone().add(0.5, 0.2, 0.5);
            player.teleport(spawn);
            player.sendMessage(ChatColor.GRAY + "The portal returns you to the Overworld.");
            return;
        }

        // Falling off the Honored sky islands is the way back down.
        if (world.equals(honored) && to.getY() <= HONORED_EXIT_Y) {
            player.teleport(overworld.getSpawnLocation().clone().add(0.5, 1.0, 0.5));
            player.sendMessage(ChatColor.AQUA + "You descend back into the Overworld.");
        }

        // Keep players safe if they somehow fall below either dimension's world floor.
        if ((world.equals(disgrace) || world.equals(honored)) && to.getY() <= world.getMinHeight() + 4) {
            Location safe = world.equals(disgrace)
                    ? new Location(disgrace, to.getX(), DIMENSION_SPAWN_Y, to.getZ())
                    : new Location(honored, to.getX(), DIMENSION_SPAWN_Y, to.getZ());
            player.teleport(safe);
        }
    }

    private void showDimensionCoordinates(Player player, Location location) {
        int displayedY;
        String dimension;
        if (location.getWorld().equals(disgrace)) {
            // Disgrace spawn is physically at Y=74; display it as roughly Y=-120.
            displayedY = location.getBlockY() - 194;
            dimension = "Disgrace";
        } else {
            // Honored spawn is physically at Y=96; display it as Y=12,000.
            displayedY = location.getBlockY() + 11904;
            dimension = "Honored";
        }

        String coordinates = dimension + "  X: " + location.getBlockX()
                + "  Y: " + displayedY + "  Z: " + location.getBlockZ();
        player.sendActionBar(Component.text(coordinates));
    }

    @EventHandler
    public void onVoidDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID) return;
        if (event.getEntity().getWorld().equals(disgrace) || event.getEntity().getWorld().equals(honored)) {
            event.setCancelled(true);
        }
    }

    private boolean isInsideDisgracePortal(Location location) {
        if (location.getBlockY() < 80 || location.getBlockY() > 83) return false;
        return Math.abs(location.getX() - 0.5) <= 1.25
                && Math.abs(location.getZ() - 0.5) <= 1.25;
    }

    private void buildDisgracePortal() {
        // A single permanent exit portal at Disgrace spawn.
        int x = 0, y = 80, z = 0;
        Material frame = Material.CRYING_OBSIDIAN;
        for (int yy = y; yy <= y + 3; yy++) {
            disgrace.getBlockAt(x, yy, z).setType(frame, false);
            disgrace.getBlockAt(x + 2, yy, z).setType(frame, false);
        }
        for (int xx = x; xx <= x + 2; xx++) {
            disgrace.getBlockAt(xx, y, z).setType(frame, false);
            disgrace.getBlockAt(xx, y + 3, z).setType(frame, false);
        }
        disgrace.getBlockAt(x + 1, y + 1, z).setType(Material.PURPLE_STAINED_GLASS, false);
        disgrace.getBlockAt(x + 1, y + 2, z).setType(Material.PURPLE_STAINED_GLASS, false);
        for (int dx = -1; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                disgrace.getBlockAt(dx, y - 1, dz).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
            }
        }
        disgrace.getBlockAt(x + 1, y - 1, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        disgrace.getBlockAt(x, y - 1, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        disgrace.getBlockAt(x + 2, y - 1, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
        disgrace.getBlockAt(x + 1, y + 4, z).setType(Material.SOUL_LANTERN, false);
    }

    private void createDisgraceGround(Location center) {
        int cx = center.getBlockX(), cz = center.getBlockZ(), y = 72;
        Random random = new Random(((long) cx << 32) ^ cz);
        Material[] palette = {Material.DEEPSLATE, Material.COBBLED_DEEPSLATE,
                Material.POLISHED_BLACKSTONE, Material.BASALT, Material.BLACKSTONE,
                Material.TUFF, Material.SOUL_SOIL};
        for (int dx = -32; dx <= 32; dx++) {
            for (int dz = -32; dz <= 32; dz++) {
                double distance = Math.sqrt(dx * dx + dz * dz);
                if (distance > 32) continue;
                int top = y + (int) Math.round((random.nextDouble() - 0.5) * 3);
                Material topBlock = palette[random.nextInt(palette.length)];
                disgrace.getBlockAt(cx + dx, top, cz + dz).setType(topBlock, false);
                disgrace.getBlockAt(cx + dx, top - 1, cz + dz).setType(Material.DEEPSLATE, false);
                if (distance < 5) {
                    disgrace.getBlockAt(cx + dx, top + 1, cz + dz).setType(Material.AIR, false);
                }
            }
        }
        center.setY(y + 2);
        buildDisgracePortal();
    }

    private void buildHonoredIslands() {
        // Initial island group around the default entry point.
        makeIsland(honored, 0, 112, 0, 10);
        makeIsland(honored, 18, 137, 8, 7);
        makeIsland(honored, -17, 158, -9, 8);
        makeIsland(honored, 5, 184, -22, 6);
        addCherryTree(honored, 0, 113, 0);
    }

    private void createHonoredApproach(Location arrival) {
        int x = arrival.getBlockX(), z = arrival.getBlockZ();
        makeIsland(honored, x, 112, z, 10);
        makeIsland(honored, x + 18, 137, z + 8, 7);
        makeIsland(honored, x - 17, 158, z - 9, 8);
        addCherryTree(honored, x, 113, z);
        arrival.setY(96);
    }

    private void makeIsland(World world, int cx, int y, int cz, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius) continue;
                int depth = Math.max(2, (int) Math.ceil((1.0 - d / radius) * 5));
                for (int dy = 0; dy <= depth; dy++) {
                    Material material = dy == 0
                            ? (d < radius * 0.65 ? Material.GRASS_BLOCK : Material.MOSS_BLOCK)
                            : (dy == depth ? Material.CALCITE : Material.QUARTZ_BLOCK);
                    world.getBlockAt(cx + dx, y - dy, cz + dz).setType(material, false);
                }
                if (d < radius * 0.65) {
                    world.getBlockAt(cx + dx, y + 1, cz + dz).setType(Material.SHORT_GRASS, false);
                }
            }
        }
        // Small quartz highlights around the island edge.
        world.getBlockAt(cx, y + 1, cz).setType(Material.SEA_LANTERN, false);
    }

    private void addCherryTree(World world, int x, int y, int z) {
        for (int dy = 1; dy <= 4; dy++) {
            world.getBlockAt(x, y + dy, z).setType(Material.CHERRY_LOG, false);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 3; dy <= 5; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy - 4) <= 4) {
                        world.getBlockAt(x + dx, y + dy, z + dz).setType(Material.CHERRY_LEAVES, false);
                    }
                }
            }
        }
        world.getBlockAt(x, y + 5, z).setType(Material.PINK_PETALS, false);
    }

    private void applyDisgraceDarkness() {
        for (Player player : disgrace.getPlayers()) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 260, 0, false, false, false));
        }
    }

    private void trySpawnWardens() {
        if (disgrace == null) return;
        for (Player player : disgrace.getPlayers()) {
            long nearby = player.getNearbyEntities(48, 32, 48).stream()
                    .filter(e -> e.getType() == EntityType.WARDEN).count();
            if (nearby >= 2) continue;

            Random random = new Random();
            int x = player.getLocation().getBlockX() + random.nextInt(33) - 16;
            int z = player.getLocation().getBlockZ() + random.nextInt(33) - 16;
            int y = disgrace.getHighestBlockYAt(x, z) + 1;
            if (y <= disgrace.getMinHeight() || y > 100) continue;
            Block ground = disgrace.getBlockAt(x, y - 1, z);
            if (!ground.getType().isSolid() || !disgrace.getBlockAt(x, y, z).isEmpty()
                    || !disgrace.getBlockAt(x, y + 1, z).isEmpty()) continue;
            disgrace.spawnEntity(new Location(disgrace, x + 0.5, y, z + 0.5), EntityType.WARDEN);
        }
    }

    private static final class VoidGenerator extends ChunkGenerator {
        @Override
        public ChunkData generateChunkData(World world, Random random, int x, int z, BiomeGrid biome) {
            return createChunkData(world);
        }
    }
}
