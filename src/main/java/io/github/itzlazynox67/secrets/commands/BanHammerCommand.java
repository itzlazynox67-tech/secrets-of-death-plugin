package io.github.itzlazynox67.secrets.commands;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public final class BanHammerCommand implements CommandExecutor {
    private final SecretsPlugin plugin;

    public BanHammerCommand(SecretsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("secrets.banhammer.admin")) {
            sender.sendMessage(ChatColor.RED + "You do not have permission.");
            return true;
        }

        Player target;
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(ChatColor.RED + "Usage: /banhammer <player>");
                return true;
            }
            target = player;
        } else if (args.length == 1) {
            target = plugin.getServer().getPlayerExact(args[0]);
            if (target == null) {
                sender.sendMessage(ChatColor.RED + "That player is not online.");
                return true;
            }
        } else {
            sender.sendMessage(ChatColor.YELLOW + "Usage: /banhammer [player]");
            return true;
        }

        ItemStack hammer = plugin.getArtifactRegistry().createItem("ban_hammer");
        if (hammer == null) {
            sender.sendMessage(ChatColor.RED + "Ban Hammer could not be created.");
            return true;
        }

        target.getInventory().addItem(hammer).values()
                .forEach(leftover -> target.getWorld().dropItemNaturally(target.getLocation(), leftover));
        sender.sendMessage(ChatColor.GREEN + "Gave Ban Hammer to " + target.getName() + ".");
        if (!target.equals(sender)) {
            target.sendMessage(ChatColor.GREEN + "You received the Ban Hammer.");
        }
        return true;
    }
}
