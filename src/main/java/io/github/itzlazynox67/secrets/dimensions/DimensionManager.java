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
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.world.ChunkLoadEvent;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.scheduler.BukkitTask;

import java.util.Random;

public final class DimensionManager implements Listener {
    private static final String DISGRACE_NAME = "disgrace_wilds";
    private static final String HONORED_NAME = "honored_realm";
    private static final int HONORED_EXIT_Y = -40;
    private static final int DIMENSION_SPAWN_Y = 80;

    private final SecretsPlugin plugin;
    private World overworld;
    private World disgrace;
    private World honored;
    private BukkitTask wardenTask;
    private int disgracePortalY = 80;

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

        disgrace = createDimensionWorld(DISGRACE_NAME, DimensionChunkGenerator.Type.DISGRACE);
        honored = createDimensionWorld(HONORED_NAME, DimensionChunkGenerator.Type.HONORED);
        configureWorld(disgrace, true);
        configureWorld(honored, false);
        disgrace.getChunkAt(0, 0).load();
        disgrace.setSpawnLocation(0, disgrace.getHighestBlockYAt(0, 0) + 2, 0);
        buildDisgracePortal();
        DimensionChunkGenerator.SpawnPoint honoredSpawn = DimensionChunkGenerator.nearestHonoredSpawn(0, 0);
        honored.getChunkAt(honoredSpawn.x() >> 4, honoredSpawn.z() >> 4).load();
        honored.setSpawnLocation(honoredSpawn.x(), honored.getHighestBlockYAt(honoredSpawn.x(), honoredSpawn.z()) + 2, honoredSpawn.z());

        Bukkit.getPluginManager().registerEvents(this, plugin);
        registerRuinCommand();
        wardenTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            trySpawnWardens();
            applyDisgraceDarkness();
        }, 200L, 100L);
        plugin.getLogger().info("Disgrace and Honored dimensions enabled.");
    }

    public void disable() {
        if (wardenTask != null) wardenTask.cancel();
    }

    private World createDimensionWorld(String name, DimensionChunkGenerator.Type type) {
        World existing = Bukkit.getWorld(name);
        if (existing != null) return existing;
        WorldCreator creator = new WorldCreator(name);
        creator.environment(World.Environment.NORMAL);
        creator.generator(new DimensionChunkGenerator(type));
        creator.generateStructures(false);
        World world = Bukkit.createWorld(creator);
        if (world == null) throw new IllegalStateException("Could not create dimension world: " + name);
        return world;
    }

    private void configureWorld(World world, boolean dark) {
        world.setGameRule(GameRule.DO_MOB_SPAWNING, true);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setTime(dark ? 18000L : 6000L);
        world.setStorm(false);
        world.setThundering(false);
        world.setDifficulty(dark ? Difficulty.HARD : Difficulty.NORMAL);
        if (world.getName().equalsIgnoreCase(DISGRACE_NAME)) world.setSpawnLocation(0, DIMENSION_SPAWN_Y, 0);
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        Player player = event.getPlayer();
        Location to = event.getTo();
        World world = player.getWorld();

        if (world.equals(overworld)) {
            // Falling below the Overworld's legal floor simulates passing beneath bedrock.
            if (to.getY() <= overworld.getMinHeight() + 1) {
                Location arrival = getDisgraceArrival(to.getX(), to.getZ(), to.getYaw(), to.getPitch());
                player.teleport(arrival);
                player.sendMessage(ChatColor.DARK_GRAY + "You have fallen into Disgrace.");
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


    private void registerRuinCommand() {
        if (plugin.getCommand("ruin") == null) {
            plugin.getLogger().severe("Command 'ruin' is missing from plugin.yml.");
            return;
        }
        plugin.getCommand("ruin").setExecutor((sender, command, label, args) -> {
            if (!sender.hasPermission("secrets.admin")) {
                sender.sendMessage(ChatColor.RED + "You do not have permission to use this command.");
                return true;
            }
            if (args.length != 1 || !args[0].equalsIgnoreCase("locate")) {
                sender.sendMessage(ChatColor.YELLOW + "Usage: /ruin locate");
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "Run this command in-game to find the nearest ruin.");
                return true;
            }
            List<String> ruins = plugin.getConfig().getStringList("ancient-portal-ruins");
            if (ruins.isEmpty()) {
                player.sendMessage(ChatColor.RED + "No Ancient Portal ruins have generated yet. Explore unexplored Overworld chunks.");
                return true;
            }
            String nearest = null;
            double bestDistance = Double.MAX_VALUE;
            for (String entry : ruins) {
                String[] parts = entry.split(",");
                if (parts.length != 3) continue;
                try {
                    int x = Integer.parseInt(parts[0]);
                    int y = Integer.parseInt(parts[1]);
                    int z = Integer.parseInt(parts[2]);
                    double distance = player.getWorld().equals(overworld)
                            ? player.getLocation().distanceSquared(new Location(overworld, x, y, z))
                            : Double.MAX_VALUE;
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        nearest = entry;
                    }
                } catch (NumberFormatException ignored) {
                    // Ignore invalid saved coordinates.
                }
            }
            if (nearest == null) {
                player.sendMessage(ChatColor.RED + "No valid saved ruin coordinates were found.");
                return true;
            }
            String[] coords = nearest.split(",");
            player.sendMessage(ChatColor.DARK_PURPLE + "Nearest Ancient Portal ruin: "
                    + ChatColor.LIGHT_PURPLE + "X " + coords[0] + "  Y " + coords[1] + "  Z " + coords[2]);
            player.sendMessage(ChatColor.GRAY + "Use /tp " + coords[0] + " " + coords[1] + " " + coords[2]
                    + " to reach the chamber.");
            return true;
        });
    }

    @EventHandler
    public void onNewOverworldChunk(ChunkLoadEvent event) {
        if (!event.isNewChunk() || overworld == null || !event.getWorld().equals(overworld)) return;

        int chunkX = event.getChunk().getX();
        int chunkZ = event.getChunk().getZ();
        long seed = overworld.getSeed()
                ^ ((long) chunkX * 341873128712L)
                ^ ((long) chunkZ * 132897987541L);
        Random random = new Random(seed);
        // Very rare: roughly one ruin per 900 newly generated chunks.
        if (random.nextInt(900) != 0) return;

        int x = chunkX * 16 + 8;
        int z = chunkZ * 16 + 8;
        int surface = overworld.getHighestBlockYAt(x, z);
        if (surface < overworld.getMinHeight() + 35) return;

        int floorY = Math.max(overworld.getMinHeight() + 12,
                surface - 24 - random.nextInt(18));
        buildAncientPortalRuin(x, floorY, z);
        List<String> ruins = new ArrayList<>(plugin.getConfig().getStringList("ancient-portal-ruins"));
        String ruin = x + "," + floorY + "," + z;
        if (!ruins.contains(ruin)) {
            ruins.add(ruin);
            plugin.getConfig().set("ancient-portal-ruins", ruins);
            plugin.saveConfig();
        }
        plugin.getLogger().info("Generated a hidden Ancient Portal ruin at " + ruin);
    }

    private void buildAncientPortalRuin(int x, int y, int z) {
        // A compact 9x7x9 chamber kept entirely underground.
        Material[] wallPalette = {
                Material.DEEPSLATE_BRICKS, Material.CRACKED_DEEPSLATE_BRICKS,
                Material.COBBLED_DEEPSLATE, Material.POLISHED_BLACKSTONE_BRICKS
        };
        Random random = new Random(overworld.getSeed() ^ (x * 73428767L) ^ (z * 912931L));

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 6; dy++) {
                    boolean shell = dx == -4 || dx == 4 || dz == -4 || dz == 4 || dy == 0 || dy == 6;
                    Block block = overworld.getBlockAt(x + dx, y + dy, z + dz);
                    if (shell) {
                        Material material;
                        if (dy == 0) material = Material.POLISHED_DEEPSLATE;
                        else if (dy == 6) material = Material.DEEPSLATE_TILES;
                        else material = wallPalette[random.nextInt(wallPalette.length)];
                        block.setType(material, false);
                    } else {
                        block.setType(Material.AIR, false);
                    }
                }
            }
        }

        // Broken pillars and sculk growth make the chamber feel much older.
        for (int side : new int[]{-3, 3}) {
            overworld.getBlockAt(x + side, y + 1, z - 3).setType(Material.CHISELED_DEEPSLATE, false);
            overworld.getBlockAt(x + side, y + 2, z - 3).setType(Material.SCULK, false);
            overworld.getBlockAt(x + side, y + 1, z + 3).setType(Material.MOSSY_STONE_BRICKS, false);
        }

        // A unique, narrow arch: crying obsidian ribs, amethyst crown, and a
        // purple-glass aperture. This is deliberately not a Nether portal shape.
        for (int dy = 0; dy <= 5; dy++) {
            overworld.getBlockAt(x - 2, y + dy, z).setType(Material.CRYING_OBSIDIAN, false);
            overworld.getBlockAt(x + 2, y + dy, z).setType(Material.CRYING_OBSIDIAN, false);
        }
        for (int dx = -1; dx <= 1; dx++) {
            overworld.getBlockAt(x + dx, y + 5, z).setType(Material.AMETHYST_BLOCK, false);
            overworld.getBlockAt(x + dx, y, z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
            for (int dy = 1; dy <= 4; dy++) {
                overworld.getBlockAt(x + dx, y + dy, z).setType(Material.PURPLE_STAINED_GLASS, false);
            }
        }
        overworld.getBlockAt(x, y + 5, z - 1).setType(Material.AMETHYST_CLUSTER, false);
        overworld.getBlockAt(x, y + 5, z + 1).setType(Material.AMETHYST_CLUSTER, false);
        overworld.getBlockAt(x, y + 1, z + 2).setType(Material.AMETHYST_BLOCK, false);
        overworld.getBlockAt(x, y + 2, z + 2).setType(Material.SOUL_LANTERN, false);
        overworld.getBlockAt(x, y + 1, z - 3).setType(Material.CRYING_OBSIDIAN, false);
        overworld.getBlockAt(x, y + 1, z + 3).setType(Material.CRYING_OBSIDIAN, false);
    }

    @EventHandler
    public void onAncientPortalUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        Block clicked = event.getClickedBlock();
        if (!clicked.getWorld().equals(overworld) || clicked.getType() != Material.AMETHYST_BLOCK) return;

        // Only the pedestal directly in front of the complete portal arch activates it.
        int x = clicked.getX();
        int y = clicked.getY();
        int z = clicked.getZ() - 2;
        if (overworld.getBlockAt(x - 2, y - 1, z).getType() != Material.CRYING_OBSIDIAN
                || overworld.getBlockAt(x + 2, y - 1, z).getType() != Material.CRYING_OBSIDIAN
                || overworld.getBlockAt(x, y + 4, z).getType() != Material.AMETHYST_BLOCK
                || overworld.getBlockAt(x, y, z).getType() != Material.PURPLE_STAINED_GLASS) return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        Location arrival = getHonoredArrival(player.getLocation().getX(), player.getLocation().getZ(),
                player.getLocation().getYaw(), player.getLocation().getPitch());
        player.teleport(arrival);
        player.sendMessage(ChatColor.AQUA + "The ancient gateway carries you into Honored.");
    }

    @EventHandler
    public void onVoidDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID) return;
        if (event.getEntity().getWorld().equals(disgrace) || event.getEntity().getWorld().equals(honored)) {
            event.setCancelled(true);
        }
    }

    private boolean isInsideDisgracePortal(Location location) {
        if (location.getBlockY() < disgracePortalY || location.getBlockY() > disgracePortalY + 3) return false;
        return Math.abs(location.getX() - 0.5) <= 1.25
                && Math.abs(location.getZ() - 0.5) <= 1.25;
    }

    private void buildDisgracePortal() {
        // A single permanent exit portal at Disgrace spawn.
        int x = 0, z = 0;
        disgracePortalY = disgrace.getHighestBlockYAt(1, 0) + 1;
        int y = disgracePortalY;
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

    private Location getDisgraceArrival(double x, double z, float yaw, float pitch) {
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        disgrace.getChunkAt(blockX >> 4, blockZ >> 4).load();
        int surface = disgrace.getHighestBlockYAt(blockX, blockZ);
        return new Location(disgrace, x, surface + 2.0, z, yaw, pitch);
    }

    private Location getHonoredArrival(double x, double z, float yaw, float pitch) {
        DimensionChunkGenerator.SpawnPoint point =
                DimensionChunkGenerator.nearestHonoredSpawn((int) Math.floor(x), (int) Math.floor(z));
        honored.getChunkAt(point.x() >> 4, point.z() >> 4).load();
        int surface = honored.getHighestBlockYAt(point.x(), point.z());
        return new Location(honored, point.x() + 0.5, surface + 2.0,
                point.z() + 0.5, yaw, pitch);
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

}
