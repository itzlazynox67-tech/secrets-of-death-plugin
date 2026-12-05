package io.github.itzlazynox67.secrets.commands;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

public final class DeathSoundsCommand implements CommandExecutor, TabCompleter {
    private final SecretsPlugin plugin;

    public DeathSoundsCommand(SecretsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("secrets.deathsounds.admin")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }
        if (args.length != 1 || !(args[0].equalsIgnoreCase("on") || args[0].equalsIgnoreCase("off"))) {
            sender.sendMessage(ChatColor.YELLOW + "Usage: /deathsounds <on|off>");
            return true;
        }

        boolean enabled = args[0].equalsIgnoreCase("on");
        boolean current = plugin.getConfig().getBoolean("death-sounds.enabled", true);
        if (current == enabled) {
            sender.sendMessage(ChatColor.YELLOW + "Custom death sounds are already " + (enabled ? "on." : "off."));
            return true;
        }

        plugin.getConfig().set("death-sounds.enabled", enabled);
        plugin.saveConfig();
        BukkitBroadcast.broadcast(enabled
                ? ChatColor.GREEN + "Custom death sounds have been enabled."
                : ChatColor.RED + "Custom death sounds have been disabled.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("secrets.deathsounds.admin")) return List.of();
        if (args.length == 1) return List.of("on", "off");
        return List.of();
    }

    private static final class BukkitBroadcast {
        private static void broadcast(String message) {
            org.bukkit.Bukkit.broadcastMessage(message);
        }
    }
}
