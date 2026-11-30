package io.github.itzlazynox67.secrets;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/**
 * Lightweight, per-player ritual trials. All objectives run in a small radius
 * around the configured ritual; no arena/world generation is required.
 */
public final class RitualTrialController implements Listener {
    private static final String ARTIFACT = "secrets_of_death";
    private static final int RADIUS = 16;
    private static final int ENDURANCE_SECONDS = 60;
    private final SecretsPlugin plugin;
    private final NamespacedKey trialMobKey;
    private final Map<UUID, Run> active = new HashMap<>();

    private static final String[] NAMES = {
            "Trial of Blood", "Trial of Endurance", "Trial of Sacrifice",
            "Trial of Darkness", "Trial of the Warden"
    };

    private static final class Run {
        final int number;
        final Location altar;
        final Set<UUID> mobs = new HashSet<>();
        BukkitTask task;
        int elapsed;
        int wave;
        int remaining;
        int offerings;
        int cues;
        boolean cueOpen;
        Run(int number, Location altar) { this.number = number; this.altar = altar.clone(); }
    }

    public RitualTrialController(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.trialMobKey = new NamespacedKey(plugin, "ritual_trial_mob");
    }

    @EventHandler(ignoreCancelled = true)
    public void onRitualInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Location altar = plugin.getRitualManager().getRitualLocation();
        if (altar == null || !altar.getWorld().equals(block.getWorld())
                || altar.distanceSquared(block.getLocation()) > 25) return;
        Player player = event.getPlayer();
        if (!"IN_TRIALS".equals(plugin.getConfig().getString("ritual.sessions."
                + player.getUniqueId() + ".state", "NONE"))) return;
        if (active.containsKey(player.getUniqueId())) {
            player.sendMessage("§dYour ritual trial is already active. Stay within " + RADIUS + " blocks.");
            return;
        }
        int next = nextTrial(player.getUniqueId());
        if (next == 0) {
            player.sendMessage("§aAll five trials are already complete. Offer your returned book to evolve it.");
            return;
        }
        begin(player, next, altar);
    }

    private int nextTrial(UUID id) {
        for (int i = 1; i <= 5; i++)
            if (!plugin.getTrialProgressManager().isComplete(id, ARTIFACT, i)) return i;
        return 0;
    }

    private void begin(Player player, int number, Location altar) {
        Run run = new Run(number, altar);
        active.put(player.getUniqueId(), run);
        player.sendTitle("§5" + NAMES[number - 1], "§7The ritual has begun", 10, 50, 10);
        player.sendMessage("§5§l" + NAMES[number - 1]);
        player.sendMessage("§7Progress: §f" + plugin.getTrialProgressManager()
                .getCompletedCount(player.getUniqueId(), ARTIFACT) + "/5 trials complete.");
        switch (number) {
            case 1 -> startBlood(player, run);
            case 2 -> startEndurance(player, run);
            case 3 -> {
                player.sendMessage("§7Offer §b3 Diamonds §7and §f2 Netherite Scraps §7at the ritual.");
                player.sendMessage("§8Drop the items within 5 blocks of the ritual.");
            }
            case 4 -> {
                player.sendMessage("§7Three cues will appear. Press sneak while each §cHIDE§7 cue is active.");
                openDarknessCue(player, run);
            }
            case 5 -> startWarden(player, run);
            default -> fail(player, "Unknown trial.");
        }
    }

    private void startBlood(Player player, Run run) {
        player.sendMessage("§7Defeat all three waves of ritual guardians.");
        spawnBloodWave(player, run);
    }

    private void spawnBloodWave(Player player, Run run) {
        if (!isCurrent(player, run)) return;
        run.wave++;
        if (run.wave > 3) { succeed(player, run); return; }
        run.remaining = 3;
        player.sendMessage("§cBlood wave " + run.wave + "/3 §7— " + run.remaining + " guardians.");
        EntityType[] types = run.wave == 1
                ? new EntityType[]{EntityType.ZOMBIE, EntityType.ZOMBIE, EntityType.SKELETON}
                : run.wave == 2
                ? new EntityType[]{EntityType.HUSK, EntityType.SPIDER, EntityType.SKELETON}
                : new EntityType[]{EntityType.ZOMBIE, EntityType.SPIDER, EntityType.HUSK};
        for (EntityType type : types) {
            Location spawn = safeSpawn(run.altar, 7 + (int)(Math.random() * 6));
            Entity entity = run.altar.getWorld().spawnEntity(spawn, type);
            tag(entity);
            run.mobs.add(entity.getUniqueId());
            if (entity instanceof Mob mob) mob.setTarget(player);
        }
    }

    private void startEndurance(Player player, Run run) {
        player.sendMessage("§7Remain within §f" + RADIUS + " blocks §7of the ritual for §f60 seconds§7.");
        run.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!isCurrent(player, run)) return;
            if (!inside(player, run.altar, RADIUS)) { fail(player, "You left the ritual boundary. The trial has reset."); return; }
            run.elapsed++;
            int left = ENDURANCE_SECONDS - run.elapsed;
            player.sendActionBar("§5Trial of Endurance §8| §f" + left + "s remaining");
            if (left <= 0) succeed(player, run);
        }, 20L, 20L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOffering(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        Run run = active.get(player.getUniqueId());
        if (run == null || run.number != 3 || !isCurrent(player, run)) return;
        Item dropped = event.getItemDrop();
        if (dropped.getWorld() != run.altar.getWorld()
                || dropped.getLocation().distanceSquared(run.altar) > 25) return;
        Material type = dropped.getItemStack().getType();
        int required = type == Material.DIAMOND ? 3 : type == Material.NETHERITE_SCRAP ? 2 : 0;
        if (required == 0) return;
        int needed = required - (type == Material.DIAMOND ? run.offerings / 1 : run.offerings);
        // Keep the two offering types distinct so one material cannot substitute for the other.
        String key = type == Material.DIAMOND ? "diamonds" : "scraps";
        int current = type == Material.DIAMOND ? run.elapsed : run.wave;
        int amountNeeded = required - current;
        if (amountNeeded <= 0) return;
        int accepted = Math.min(amountNeeded, dropped.getItemStack().getAmount());
        if (type == Material.DIAMOND) run.elapsed += accepted; else run.wave += accepted;
        int remaining = dropped.getItemStack().getAmount() - accepted;
        if (remaining <= 0) dropped.remove();
        else dropped.setItemStack(new ItemStack(type, remaining));
        player.sendMessage("§7Ritual offering: §f" + (type == Material.DIAMOND ? run.elapsed + "/3 Diamonds" : run.wave + "/2 Netherite Scraps"));
        if (run.elapsed >= 3 && run.wave >= 2) succeed(player, run);
    }

    private void openDarknessCue(Player player, Run run) {
        if (!isCurrent(player, run)) return;
        run.cueOpen = true;
        run.elapsed = 0;
        player.sendTitle("§8DARKNESS", "§cHIDE — SNEAK NOW", 0, 45, 5);
        player.playSound(player.getLocation(), Sound.BLOCK_SCULK_SENSOR_CLICKING, 0.8f, 0.7f);
        run.task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isCurrent(player, run)) return;
            if (run.cueOpen) { fail(player, "You missed a darkness cue. Try the trial again."); return; }
            if (run.cues >= 3) { succeed(player, run); return; }
            Bukkit.getScheduler().runTaskLater(plugin, () -> openDarknessCue(player, run), 30L);
        }, 60L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        Run run = active.get(event.getPlayer().getUniqueId());
        if (run == null || run.number != 4 || !run.cueOpen) return;
        run.cueOpen = false;
        run.cues++;
        event.getPlayer().sendMessage("§aDarkness cue " + run.cues + "/3 answered.");
        event.getPlayer().playSound(event.getPlayer().getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
    }

    private void startWarden(Player player, Run run) {
        player.sendMessage("§7Defeat both Wardens inside the ritual boundary.");
        run.remaining = 2;
        for (int i = 0; i < 2; i++) {
            Location spawn = safeSpawn(run.altar, 9);
            Warden warden = (Warden) run.altar.getWorld().spawnEntity(spawn, EntityType.WARDEN);
            warden.setCustomName("§5Warden " + (i + 1) + " of the Echo");
            warden.setCustomNameVisible(true);
            warden.setPersistent(false);
            tag(warden);
            run.mobs.add(warden.getUniqueId());
            warden.setTarget(player);
        }
    }

    @EventHandler
    public void onTrialMobDeath(EntityDeathEvent event) {
        if (!event.getEntity().getPersistentDataContainer().has(trialMobKey, PersistentDataType.BYTE)) return;
        UUID mobId = event.getEntity().getUniqueId();
        for (Map.Entry<UUID, Run> entry : new ArrayList<>(active.entrySet())) {
            Run run = entry.getValue();
            if (!run.mobs.remove(mobId)) continue;
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) { active.remove(entry.getKey()); return; }
            if (run.number == 1) {
                run.remaining--;
                player.sendActionBar("§cBlood wave " + run.wave + "/3 §8| §f" + run.remaining + " remaining");
                if (run.remaining <= 0) Bukkit.getScheduler().runTaskLater(plugin, () -> spawnBloodWave(player, run), 30L);
            } else if (run.number == 5) {
                run.remaining--;
                player.sendActionBar("§5Warden trial §8| §f" + Math.max(0, run.remaining) + " Wardens remaining");
                if (run.remaining <= 0) succeed(player, run);
            }
            return;
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        Run run = active.get(event.getPlayer().getUniqueId());
        if (run == null || run.number == 3 || run.number == 2) return;
        if (!inside(event.getPlayer(), run.altar, RADIUS)) fail(event.getPlayer(), "You left the ritual boundary. The trial has reset.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Run run = active.remove(event.getPlayer().getUniqueId());
        if (run != null) cleanup(run);
    }

    @EventHandler
    public void onDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        Player player = event.getEntity();
        Run run = active.remove(player.getUniqueId());
        if (run != null) cleanup(run);
    }

    private void tag(Entity entity) {
        entity.getPersistentDataContainer().set(trialMobKey, PersistentDataType.BYTE, (byte)1);
    }

    private Location safeSpawn(Location center, int radius) {
        double angle = Math.random() * Math.PI * 2;
        int x = center.getBlockX() + (int)Math.round(Math.cos(angle) * radius);
        int z = center.getBlockZ() + (int)Math.round(Math.sin(angle) * radius);
        World world = center.getWorld();
        int y = world.getHighestBlockYAt(x, z) + 1;
        return new Location(world, x + 0.5, y, z + 0.5);
    }

    private boolean inside(Player player, Location center, int radius) {
        return player.getWorld().equals(center.getWorld())
                && player.getLocation().distanceSquared(center) <= radius * radius;
    }

    private boolean isCurrent(Player player, Run run) {
        return player != null && player.isOnline() && active.get(player.getUniqueId()) == run;
    }

    private void succeed(Player player, Run run) {
        if (!isCurrent(player, run)) return;
        cleanup(run);
        active.remove(player.getUniqueId());
        plugin.getTrialProgressManager().completeTrial(player.getUniqueId(), ARTIFACT, run.number);
        int done = plugin.getTrialProgressManager().getCompletedCount(player.getUniqueId(), ARTIFACT);
        player.sendMessage("§a§l" + NAMES[run.number - 1] + " COMPLETE!");
        player.sendMessage("§5Ritual progress: §f" + done + "/5");
        if (done < 5) player.sendMessage("§7Right-click the ritual again to begin the next trial.");
        else player.sendTitle("§d§lALL FIVE TRIALS COMPLETE", "§7The ritual returns your artifact book", 10, 80, 20);
    }

    private void fail(Player player, String reason) {
        Run run = active.remove(player.getUniqueId());
        if (run == null) return;
        cleanup(run);
        player.sendMessage("§c" + reason);
        player.sendMessage("§7Your completed trials remain saved. Right-click the ritual to retry.");
    }

    private void cleanup(Run run) {
        if (run.task != null) run.task.cancel();
        for (UUID id : run.mobs) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && entity.isValid()) entity.remove();
        }
        run.mobs.clear();
    }
}
