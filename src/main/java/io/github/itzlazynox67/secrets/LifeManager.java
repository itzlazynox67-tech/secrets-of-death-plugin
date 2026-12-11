package io.github.itzlazynox67.secrets;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.*;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import java.util.*;

public final class LifeManager implements Listener, CommandExecutor, TabCompleter {
    private static final int STARTING_LIVES = 5;
    private final JavaPlugin plugin;
    private final Map<UUID, Integer> lives = new HashMap<>();
    private final Set<UUID> makers = new HashSet<>();
    private final Map<UUID, Location> makerRespawns = new HashMap<>();
    private final Map<UUID, String> scoreboardEntries = new HashMap<>();
    private Objective objective;
    private boolean livesEnabled;

    public LifeManager(JavaPlugin plugin) {
        this.plugin = plugin;
        FileConfiguration cfg = plugin.getConfig();
        livesEnabled = cfg.getBoolean("life-system.enabled", true);
        for (String key : cfg.getConfigurationSection("life-system.lives") == null
                ? Collections.<String>emptySet() : cfg.getConfigurationSection("life-system.lives").getKeys(false)) {
            try { lives.put(UUID.fromString(key), cfg.getInt("life-system.lives." + key, STARTING_LIVES)); }
            catch (IllegalArgumentException ignored) {}
        }
        for (String key : cfg.getStringList("life-system.makers")) {
            try { makers.add(UUID.fromString(key)); } catch (IllegalArgumentException ignored) {}
        }
        if (cfg.isConfigurationSection("life-system.scoreboard-entries")) {
            for (String key : cfg.getConfigurationSection("life-system.scoreboard-entries").getKeys(false)) {
                try {
                    scoreboardEntries.put(UUID.fromString(key), cfg.getString("life-system.scoreboard-entries." + key));
                } catch (IllegalArgumentException ignored) {}
            }
        }
        setupObjective();
        Bukkit.getOnlinePlayers().forEach(this::initializePlayer);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            Bukkit.getOnlinePlayers().forEach(this::updateDisplay);
            updateNonPlayerEntries();
        }, 20L, 20L);
    }

    private void setupObjective() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        objective = board.getObjective("secrets_lives");
        if (objective == null) objective = board.registerNewObjective("secrets_lives", "dummy", "");
        objective.displayName(Component.empty());
        if (livesEnabled) objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
        else board.clearSlot(DisplaySlot.BELOW_NAME);
        for (Team team : new ArrayList<>(board.getTeams())) {
            if (team.getPrefix() != null && team.getPrefix().contains("❤")) team.unregister();
        }
    }

    private void initializePlayer(Player player) {
        lives.putIfAbsent(player.getUniqueId(), STARTING_LIVES);
        updateDisplay(player);
        save();
    }

    /**
     * Also scan loaded worlds for player entities that are not on Bukkit's
     * online-player list. NPC plugins that expose NPCs as Bukkit Player
     * entities are handled here without depending on a particular NPC plugin.
     */
    private void updateNonPlayerEntries() {
        if (!livesEnabled) return;
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (Player npc : world.getEntitiesByClass(Player.class)) {
                if (Bukkit.getPlayer(npc.getUniqueId()) == null) {
                    updateDisplay(npc);
                }
            }
        }

        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Set<String> onlineNames = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) onlineNames.add(player.getName());

        Set<String> entries = new HashSet<>(board.getEntries());
        for (Team team : board.getTeams()) entries.addAll(team.getEntries());

        for (String entry : entries) {
            if (onlineNames.contains(entry)) continue;

            UUID trackedId = null;
            for (Map.Entry<UUID, String> tracked : scoreboardEntries.entrySet()) {
                if (entry.equals(tracked.getValue())) {
                    trackedId = tracked.getKey();
                    break;
                }
            }

            Score score = objective.getScore(entry);
            if (trackedId != null && makers.contains(trackedId)) {
                score.setScore(0);
                score.numberFormat(NumberFormat.fixed(
                        Component.text("❤ INF", TextColor.color(0x000000))));
                continue;
            }

            int value = trackedId == null ? STARTING_LIVES : getLives(trackedId);
            int heartColor = switch (value) {
                case 5 -> 0xFF5555;
                case 4 -> 0xFFAA00;
                case 3 -> 0xFFFF55;
                case 2 -> 0xAAAAAA;
                default -> 0x555555;
            };
            score.setScore(value);
            score.numberFormat(NumberFormat.fixed(
                    Component.text("❤ " + value, TextColor.color(heartColor))));
        }
    }

    private void updateDisplay(Player player) {
        if (!livesEnabled) return;
        String entry = player.getName();
        UUID id = player.getUniqueId();
        boolean newLivesEntry = lives.putIfAbsent(id, STARTING_LIVES) == null;
        String previousEntry = scoreboardEntries.put(id, entry);
        if (previousEntry != null && !previousEntry.equals(entry)
                && !scoreboardEntries.containsValue(previousEntry)) {
            Bukkit.getScoreboardManager().getMainScoreboard().resetScores(previousEntry);
        }
        if (newLivesEntry || !Objects.equals(previousEntry, entry)) save();
        Score score = objective.getScore(entry);

        if (makers.contains(id)) {
            score.setScore(0);
            score.numberFormat(NumberFormat.fixed(
                    Component.text("❤ INF", TextColor.color(0x000000))));
            return;
        }

        int value = getLives(id);
        int heartColor = switch (value) {
            case 5 -> 0xFF5555;
            case 4 -> 0xFFAA00;
            case 3 -> 0xFFFF55;
            case 2 -> 0xAAAAAA;
            default -> 0x555555;
        };
        score.setScore(value);
        score.numberFormat(NumberFormat.fixed(
                Component.text("❤ " + value, TextColor.color(heartColor))));
    }

    private void save() {
        for (Map.Entry<UUID, Integer> entry : lives.entrySet())
            plugin.getConfig().set("life-system.lives." + entry.getKey(), entry.getValue());
        List<String> makerIds = makers.stream().map(UUID::toString).toList();
        plugin.getConfig().set("life-system.makers", makerIds);
        for (Map.Entry<UUID, String> entry : scoreboardEntries.entrySet()) {
            plugin.getConfig().set("life-system.scoreboard-entries." + entry.getKey(), entry.getValue());
        }
        plugin.saveConfig();
    }

    public boolean setLivesEnabled(boolean enabled) {
        if (livesEnabled == enabled) return false;
        livesEnabled = enabled;
        plugin.getConfig().set("life-system.enabled", livesEnabled);
        plugin.saveConfig();
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        if (livesEnabled) {
            objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
            Bukkit.getOnlinePlayers().forEach(this::updateDisplay);
            updateNonPlayerEntries();
        } else {
            board.clearSlot(DisplaySlot.BELOW_NAME);
        }
        return true;
    }

    public int getLives(UUID id) { return lives.getOrDefault(id, STARTING_LIVES); }
    public boolean isMaker(UUID id) { return makers.contains(id); }

    /** Consume one life for an artifact activation; Makers have infinite lives. */
    public boolean takeLife(Player player) {
        if (!livesEnabled) return true;
        UUID id = player.getUniqueId();
        if (makers.contains(id)) return true;
        int current = getLives(id);
        if (current <= 0) return false;
        int remaining = current - 1;
        lives.put(id, remaining);
        save();
        updateDisplay(player);
        player.sendMessage("§c❤ §fYou have §e" + remaining + "§f lives remaining.");
        return true;
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { initializePlayer(event.getPlayer()); }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (!livesEnabled) return;
        Player player = event.getEntity();
        UUID id = player.getUniqueId();
        if (makers.contains(id)) {
            event.setKeepInventory(true);
            event.getDrops().clear();
            event.setKeepLevel(true);
            event.setDroppedExp(0);
            makerRespawns.put(id, player.getLocation().clone());
            return;
        }
        int currentLives = getLives(id);
        if (currentLives == 1 && plugin.getConfig().getBoolean("death-sounds.enabled", true)) {
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WITHER_DEATH, 1.0f, 0.65f);
        }
        int remaining = Math.max(0, currentLives - 1);
        lives.put(id, remaining);
        save();
        updateDisplay(player);
        if (remaining == 0) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!player.isOnline()) return;
                if (player.isOp()) {
                    player.setGameMode(GameMode.SPECTATOR);
                    player.sendMessage("§cYou have used all 5 lives. You are now a spectator.");
                } else {
                    player.kickPlayer("§cYou have run out of lives.");
                }
            });
        } else {
            player.sendMessage("§c❤ §fYou have §e" + remaining + "§f lives remaining.");
        }
    }

    @EventHandler public void onRespawn(PlayerRespawnEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Location location = makerRespawns.remove(id);
        if (makers.contains(id) && location != null) event.setRespawnLocation(location);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = event.getPlayer();
            if (player.isOnline()) updateDisplay(player);
        });
    }

    private Player getEditablePlayerTarget(CommandSender sender, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            // Some NPC plugins expose NPCs as Player entities in the world
            // without registering them as online players. Resolve those too.
            for (org.bukkit.World world : Bukkit.getWorlds()) {
                for (Player candidate : world.getEntitiesByClass(Player.class)) {
                    if (candidate.getName().equalsIgnoreCase(name)) {
                        target = candidate;
                        break;
                    }
                }
                if (target != null) break;
            }
        }
        if (target == null) sender.sendMessage("§cPlayer or NPC must be loaded.");
        return target;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && (args[0].equalsIgnoreCase("off") || args[0].equalsIgnoreCase("on"))) {
            if (!sender.hasPermission("secrets.lives.admin")) {
                sender.sendMessage("§cYou do not have permission.");
                return true;
            }
            boolean enable = args[0].equalsIgnoreCase("on");
            if (!setLivesEnabled(enable)) {
                sender.sendMessage(enable ? "§eThe lives system is already on." : "§eThe lives system is already off.");
                return true;
            }
            sender.sendMessage(enable ? "§aThe lives system is now on."
                    : "§cThe lives system is now off. Saved lives have been preserved.");
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Usage: /lives <player>"); return true; }
            UUID id = p.getUniqueId();
            sender.sendMessage(makers.contains(id) ? "§d∞ §fMaker — Infinite Lives" : "§c❤ §fLives: §e" + getLives(id) + "/5");
            return true;
        }
        if ((args[0].equalsIgnoreCase("randomnpcs") || args[0].equalsIgnoreCase("randomallnpcs"))
                && args.length == 1) {
            if (!sender.hasPermission("secrets.lives.admin")) {
                sender.sendMessage("§cYou do not have permission.");
                return true;
            }
            Set<UUID> changed = new HashSet<>();
            int skippedMakers = 0;
            for (org.bukkit.World world : Bukkit.getWorlds()) {
                for (Player npc : world.getEntitiesByClass(Player.class)) {
                    UUID id = npc.getUniqueId();
                    if (Bukkit.getPlayer(id) != null || !changed.add(id)) continue;
                    if (makers.contains(id)) {
                        skippedMakers++;
                        continue;
                    }
                    int result = java.util.concurrent.ThreadLocalRandom.current()
                            .nextInt(1, STARTING_LIVES + 1);
                    lives.put(id, result);
                    updateDisplay(npc);
                }
            }
            save();
            int updated = changed.size() - skippedMakers;
            sender.sendMessage("§aRandomized lives for " + updated + " loaded NPC(s) (1–5)."
                    + (skippedMakers > 0 ? " §dSkipped " + skippedMakers + " Maker NPC(s)." : ""));
            return true;
        }
        if (args[0].equalsIgnoreCase("random") && (args.length == 1 || args.length == 2)) {
            Player target;
            if (args.length == 1) {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("§cUsage: /lives random <player> from console.");
                    return true;
                }
                target = player;
            } else {
                if (!sender.hasPermission("secrets.lives.admin")) {
                    sender.sendMessage("§cYou do not have permission.");
                    return true;
                }
                target = getEditablePlayerTarget(sender, args[1]);
                if (target == null) return true;
            }
            UUID id = target.getUniqueId();
            if (makers.contains(id)) {
                sender.sendMessage("§d" + target.getName() + " is a Maker and already has infinite lives.");
                return true;
            }
            int result = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, STARTING_LIVES + 1);
            lives.put(id, result);
            save();
            updateDisplay(target);
            if (result > 0 && target.getGameMode() == GameMode.SPECTATOR) target.setGameMode(GameMode.SURVIVAL);
            sender.sendMessage("§c❤ §f" + target.getName() + "'s random lives result: §e" + result + "/5");
            if (target != sender) target.sendMessage("§c❤ §fYour random lives result: §e" + result + "/5");
            return true;
        }
        if (args.length == 1 && !args[0].equalsIgnoreCase("maker") && !args[0].equalsIgnoreCase("unmaker")) {
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) { sender.sendMessage("§cPlayer must be online."); return true; }
            sender.sendMessage(makers.contains(target.getUniqueId()) ? target.getName() + ": Maker (∞)" : target.getName() + ": " + getLives(target.getUniqueId()) + " lives");
            return true;
        }
        if (!sender.hasPermission("secrets.lives.admin")) { sender.sendMessage("§cYou do not have permission."); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if ((action.equals("maker") || action.equals("unmaker")) && args.length == 2) {
            Player target = getEditablePlayerTarget(sender, args[1]);
            if (target == null) return true;
            UUID id = target.getUniqueId();
            if (action.equals("maker")) {
                makers.add(id);
                target.setGameMode(GameMode.SURVIVAL);
                sender.sendMessage("§d" + target.getName() + " is now a Maker.");
                target.sendMessage("§dYou have been given Maker status. You have infinite lives.");
            } else {
                makers.remove(id);
                lives.putIfAbsent(id, STARTING_LIVES);
                sender.sendMessage("§eMaker status removed from " + target.getName() + ".");
                target.sendMessage("§eYour Maker status has been removed. Normal lives now apply.");
            }
            save(); updateDisplay(target); return true;
        }
        if (args.length == 3 && (action.equals("set") || action.equals("add") || action.equals("remove"))) {
            Player target = getEditablePlayerTarget(sender, args[1]);
            if (target == null) return true;
            int amount;
            try { amount = Integer.parseInt(args[2]); } catch (NumberFormatException ex) { sender.sendMessage("§cAmount must be a number."); return true; }
            if (amount < 0) { sender.sendMessage("§cAmount cannot be negative."); return true; }
            UUID id = target.getUniqueId();
            int result = action.equals("set") ? amount : action.equals("add") ? getLives(id) + amount : Math.max(0, getLives(id) - amount);
            lives.put(id, result); save(); updateDisplay(target);
            sender.sendMessage("§a" + target.getName() + " now has " + result + " lives.");
            target.sendMessage("§c❤ §fYour lives have been set to §e" + result + "§f.");
            if (result > 0 && target.getGameMode() == GameMode.SPECTATOR) target.setGameMode(GameMode.SURVIVAL);
            return true;
        }
        sender.sendMessage("§e/lives on|off | /lives [player] | /lives random [player] | /lives randomnpcs | /lives set|add|remove <player> <amount> | /lives maker|unmaker <player>");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return Arrays.asList("on", "off", "random", "randomnpcs", "set", "add", "remove", "maker", "unmaker");
        if (args.length == 2) return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        return Collections.emptyList();
    }
}
