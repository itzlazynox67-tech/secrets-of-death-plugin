package io.github.itzlazynox67.secrets;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDeathEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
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
    private final Map<UUID, String> npcBaseNames = new HashMap<>();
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
        if (cfg.getConfigurationSection("life-system.npc-lives") != null) {
            for (String key : cfg.getConfigurationSection("life-system.npc-lives").getKeys(false)) {
                try { lives.put(UUID.fromString(key), cfg.getInt("life-system.npc-lives." + key, STARTING_LIVES)); }
                catch (IllegalArgumentException ignored) {}
            }
        }
        if (cfg.getConfigurationSection("life-system.npc-names") != null) {
            for (String key : cfg.getConfigurationSection("life-system.npc-names").getKeys(false)) {
                try { npcBaseNames.put(UUID.fromString(key), cfg.getString("life-system.npc-names." + key, "NPC")); }
                catch (IllegalArgumentException ignored) {}
            }
        }
        for (String key : cfg.getStringList("life-system.makers")) {
            try { makers.add(UUID.fromString(key)); } catch (IllegalArgumentException ignored) {}
        }
        setupObjective();
        Bukkit.getOnlinePlayers().forEach(this::initializePlayer);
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

    private void updateDisplay(Player player) {
        if (!livesEnabled) return;
        String entry = player.getName();
        UUID id = player.getUniqueId();
        Score score = objective.getScore(entry);

        // Paper's per-score fixed number format renders custom text in the
        // vanilla below-name slot while preserving a numeric score internally.
        if (makers.contains(id)) {
            score.setScore(0);
            score.numberFormat(NumberFormat.fixed(
                    Component.text("❤ INF", TextColor.color(0x000000))));
            return;
        }

        int value = getLives(id);
        int heartColor = switch (value) {
            case 5 -> 0xFF5555; // red
            case 4 -> 0xFFAA00; // orange
            case 3 -> 0xFFFF55; // yellow
            case 2 -> 0xAAAAAA; // gray
            default -> 0x555555; // dark gray at one life or fewer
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
        for (Map.Entry<UUID, Integer> entry : lives.entrySet())
            if (npcBaseNames.containsKey(entry.getKey())) plugin.getConfig().set("life-system.npc-lives." + entry.getKey(), entry.getValue());
        for (Map.Entry<UUID, String> entry : npcBaseNames.entrySet())
            plugin.getConfig().set("life-system.npc-names." + entry.getKey(), entry.getValue());
        plugin.saveConfig();
    }

    // Cross-plugin NPC detection for server-side NPC entities.
    // Supports player-like NPCs, common NPC metadata conventions, and scoreboard tags.
    // Packet-only NPCs cannot be discovered through Bukkit's entity API.
    private boolean isNpc(Entity entity) {
        if (entity == null || entity instanceof Player && Bukkit.getPlayer(entity.getUniqueId()) != null) return false;
        if (entity instanceof org.bukkit.entity.HumanEntity) return Bukkit.getPlayer(entity.getUniqueId()) == null;

        for (String key : List.of("NPC", "npc", "CitizensNPC", "ZNPC", "ZNPCs", "FancyNpcs", "FancyNPC")) {
            if (entity.hasMetadata(key)) return true;
        }
        for (String tag : entity.getScoreboardTags()) {
            String normalized = tag.toLowerCase(Locale.ROOT);
            if (normalized.equals("npc") || normalized.startsWith("npc:")
                    || normalized.equals("citizens") || normalized.startsWith("citizens:")) return true;
        }
        return false;
    }

    private Entity findNpc(String name) {
        for (org.bukkit.World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!isNpc(entity)) continue;
                String custom = entity.customName() == null ? "" : PlainTextComponentSerializer.plainText().serialize(entity.customName());
                if (entity.getName().equalsIgnoreCase(name) || custom.equalsIgnoreCase(name)
                        || entity.getUniqueId().toString().equalsIgnoreCase(name)
                        || entity.getUniqueId().toString().startsWith(name)) return entity;
            }
        }
        return null;
    }

    private int npcLives(Entity entity) {
        return lives.computeIfAbsent(entity.getUniqueId(), ignored -> STARTING_LIVES);
    }

    private void updateNpcDisplay(Entity entity) {
        if (!isNpc(entity)) return;
        UUID id = entity.getUniqueId();
        String base = npcBaseNames.computeIfAbsent(id, ignored -> entity.customName() == null
                ? entity.getName() : PlainTextComponentSerializer.plainText().serialize(entity.customName()));

        if (!livesEnabled) {
            entity.customName(null);
            return;
        }

        // NPCs do not pass through updateDisplay(Player), so explicitly set
        // their below-name scoreboard entry instead of leaving its default 0.
        int value = makers.contains(id) ? 0 : npcLives(entity);
        Score npcScore = objective.getScore(entity.getName());
        npcScore.setScore(value);
        if (makers.contains(id)) {
            npcScore.numberFormat(NumberFormat.fixed(
                    Component.text("❤ INF", TextColor.color(0x000000))));
            entity.customName(Component.text("∞ " + base));
        } else {
            int heartColor = switch (value) {
                case 5 -> 0xFF5555;
                case 4 -> 0xFFAA00;
                case 3 -> 0xFFFF55;
                case 2 -> 0xAAAAAA;
                default -> 0x555555;
            };
            npcScore.numberFormat(NumberFormat.fixed(
                    Component.text("❤ " + value, TextColor.color(heartColor))));
            entity.customName(Component.text("❤ " + value + " " + base));
        }
        entity.setCustomNameVisible(true);
    }

    private void setNpcLives(Entity entity, int amount) {
        lives.put(entity.getUniqueId(), Math.max(0, amount));
        updateNpcDisplay(entity);
        save();
        if (amount <= 0) Bukkit.getScheduler().runTask(plugin, entity::remove);
    }

    private int randomizeNpcs(Collection<org.bukkit.World> worlds) {
        int count = 0;
        Random random = new Random();
        for (org.bukkit.World world : worlds) {
            for (Entity entity : world.getEntities()) {
                if (!isNpc(entity) || makers.contains(entity.getUniqueId())) continue;
                lives.put(entity.getUniqueId(), 1 + random.nextInt(5));
                updateNpcDisplay(entity);
                count++;
            }
        }
        save();
        return count;
    }

    private void handleNpcDeath(EntityDeathEvent event) {
        Entity entity = event.getEntity();
        if (!isNpc(entity) || !livesEnabled) return;
        UUID id = entity.getUniqueId();
        event.getDrops().clear();
        event.setDroppedExp(0);
        if (makers.contains(id)) return;
        int remaining = Math.max(0, npcLives(entity) - 1);
        lives.put(id, remaining);
        save();
        if (remaining <= 0) {
            Bukkit.getScheduler().runTask(plugin, entity::remove);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onNpcEntityDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Player)) handleNpcDeath(event);
    }

    public boolean setLivesEnabled(boolean enabled) {
        if (livesEnabled == enabled) return false;
        livesEnabled = enabled;
        plugin.getConfig().set("life-system.enabled", enabled);
        plugin.saveConfig();
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        if (enabled) {
            objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
            Bukkit.getOnlinePlayers().forEach(this::updateDisplay);
            for (org.bukkit.World world : Bukkit.getWorlds())
                for (Entity entity : world.getEntities()) if (isNpc(entity)) updateNpcDisplay(entity);
        } else {
            board.clearSlot(DisplaySlot.BELOW_NAME);
            for (org.bukkit.World world : Bukkit.getWorlds())
                for (Entity entity : world.getEntities()) if (isNpc(entity)) updateNpcDisplay(entity);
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
        if (isNpc(player)) { handleNpcDeath(event); return; }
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
        if (currentLives == 1) {
            // Distinct final-life death cue, audible around the death location.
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

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player p)) { sender.sendMessage("Usage: /lives <player>"); return true; }
            UUID id = p.getUniqueId();
            sender.sendMessage(makers.contains(id) ? "§d∞ §fMaker — Infinite Lives" : "§c❤ §fLives: §e" + getLives(id) + "/5");
            return true;
        }
        if (args.length == 1 && !args[0].equalsIgnoreCase("maker") && !args[0].equalsIgnoreCase("unmaker")
                && !args[0].equalsIgnoreCase("randomnpcs") && !args[0].equalsIgnoreCase("randomallnpcs")) {
            Player target = Bukkit.getPlayerExact(args[0]);
            if (target != null) {
                sender.sendMessage(makers.contains(target.getUniqueId()) ? target.getName() + ": Maker (∞)" : target.getName() + ": " + getLives(target.getUniqueId()) + " lives");
                return true;
            }
            Entity npc = findNpc(args[0]);
            if (npc != null) {
                sender.sendMessage(npc.getName() + ": " + (makers.contains(npc.getUniqueId()) ? "Maker (∞)" : npcLives(npc) + " lives"));
                updateNpcDisplay(npc);
                return true;
            }
            sender.sendMessage("§cNo online player or loaded NPC found with that name.");
            return true;
        }
        if (args.length == 1 && (args[0].equalsIgnoreCase("randomnpcs") || args[0].equalsIgnoreCase("randomallnpcs"))) {
            if (!sender.hasPermission("secrets.lives.admin")) { sender.sendMessage("§cYou don't have permission."); return true; }
            Collection<org.bukkit.World> worlds = args[0].equalsIgnoreCase("randomallnpcs")
                    ? Bukkit.getWorlds() : sender instanceof Player p ? List.of(p.getWorld()) : Bukkit.getWorlds();
            int count = randomizeNpcs(worlds);
            sender.sendMessage("§aRandomized lives for " + count + " loaded NPCs.");
            return true;
        }
        if (!sender.hasPermission("secrets.lives.admin")) { sender.sendMessage("§cYou don't have permission."); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if ((action.equals("maker") || action.equals("unmaker")) && args.length == 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target != null) {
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
            Entity npc = findNpc(args[1]);
            if (npc == null) { sender.sendMessage("§cNo online player or loaded NPC found with that name."); return true; }
            UUID id = npc.getUniqueId();
            if (action.equals("maker")) {
                makers.add(id);
                sender.sendMessage("§dNPC " + npc.getName() + " is now a Maker with infinite lives.");
            } else {
                makers.remove(id);
                lives.putIfAbsent(id, STARTING_LIVES);
                sender.sendMessage("§eMaker status removed from NPC " + npc.getName() + ".");
            }
            save(); updateNpcDisplay(npc); return true;
        }
        if (args.length == 2 && action.equals("random")) {
            Player playerTarget = Bukkit.getPlayerExact(args[1]);
            int amount = 1 + new Random().nextInt(STARTING_LIVES);
            if (playerTarget != null) {
                lives.put(playerTarget.getUniqueId(), amount); save(); updateDisplay(playerTarget);
                sender.sendMessage("§aRandomized " + playerTarget.getName() + " to " + amount + " lives.");
                return true;
            }
            Entity npcTarget = findNpc(args[1]);
            if (npcTarget == null) { sender.sendMessage("§cNo online player or loaded NPC found with that name."); return true; }
            setNpcLives(npcTarget, amount);
            sender.sendMessage("§aRandomized NPC " + npcTarget.getName() + " to " + amount + " lives.");
            return true;
        }
        if (args.length == 3 && (action.equals("set") || action.equals("add") || action.equals("remove"))) {
            int amount;
            try { amount = Integer.parseInt(args[2]); } catch (NumberFormatException ex) { sender.sendMessage("§cAmount must be a number."); return true; }
            if (amount < 0) { sender.sendMessage("§cAmount cannot be negative."); return true; }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target != null) {
                UUID id = target.getUniqueId();
                int result = action.equals("set") ? amount : action.equals("add") ? getLives(id) + amount : Math.max(0, getLives(id) - amount);
                lives.put(id, result); save(); updateDisplay(target);
                sender.sendMessage("§a" + target.getName() + " now has " + result + " lives.");
                target.sendMessage("§c❤ §fYour lives have been set to §e" + result + "§f.");
                if (result > 0 && target.getGameMode() == GameMode.SPECTATOR) target.setGameMode(GameMode.SURVIVAL);
                return true;
            }
            Entity npc = findNpc(args[1]);
            if (npc == null) { sender.sendMessage("§cNo online player or loaded NPC found with that name."); return true; }
            int current = npcLives(npc);
            int result = action.equals("set") ? amount : action.equals("add") ? current + amount : Math.max(0, current - amount);
            setNpcLives(npc, result);
            sender.sendMessage("§aNPC " + npc.getName() + " now has " + result + " lives.");
            return true;
        }
        sender.sendMessage("§e/lives [player|npc] | /lives set|add|remove <player|npc> <amount> | /lives randomnpcs | /lives randomallnpcs | /lives maker|unmaker <player>");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return Arrays.asList("set", "add", "remove", "random", "maker", "unmaker", "randomnpcs", "randomallnpcs");
        if (args.length == 2) {
            List<String> names = new ArrayList<>(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            for (org.bukkit.World world : Bukkit.getWorlds()) for (Entity entity : world.getEntities())
                if (isNpc(entity)) names.add(entity.getName());
            return names;
        }
        return Collections.emptyList();
    }
}
