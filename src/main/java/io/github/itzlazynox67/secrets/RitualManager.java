package io.github.itzlazynox67.secrets;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/** Persists the operator-selected location for the Secrets of Death evolution ritual. */
public final class RitualManager implements CommandExecutor {
    private final SecretsPlugin plugin;

    public RitualManager(SecretsPlugin plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§cOnly operators can manage the evolution ritual.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            Location location = getRitualLocation();
            if (location == null) {
                sender.sendMessage("§eThe Secrets of Death ritual has not been placed. Stand at the desired location and run /ritual set.");
            } else {
                sender.sendMessage("§aRitual location: §f" + location.getWorld().getName() + " "
                        + location.getBlockX() + " " + location.getBlockY() + " " + location.getBlockZ());
            }
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("§cRun /ritual set in-game at the desired location.");
                    return true;
                }
                Location location = player.getLocation().getBlock().getLocation();
                plugin.getConfig().set("ritual.placed", true);
                plugin.getConfig().set("ritual.location.world", location.getWorld().getName());
                plugin.getConfig().set("ritual.location.x", location.getBlockX());
                plugin.getConfig().set("ritual.location.y", location.getBlockY());
                plugin.getConfig().set("ritual.location.z", location.getBlockZ());
                plugin.saveConfig();
                player.sendMessage("§aSaved the Secrets of Death ritual location. It persists through restarts.");
            }
            case "remove" -> {
                plugin.getConfig().set("ritual.placed", false);
                plugin.saveConfig();
                sender.sendMessage("§eRemoved the saved ritual location. Existing blocks are not changed.");
            }
            default -> sender.sendMessage("§cUsage: /ritual <set|status|remove>");
        }
        return true;
    }

    public Location getRitualLocation() {
        if (!plugin.getConfig().getBoolean("ritual.placed", false)) return null;
        String name = plugin.getConfig().getString("ritual.location.world");
        World world = name == null ? null : Bukkit.getWorld(name);
        if (world == null) return null;
        return new Location(world, plugin.getConfig().getInt("ritual.location.x"),
                plugin.getConfig().getInt("ritual.location.y"), plugin.getConfig().getInt("ritual.location.z"));
    }
}
