package io.github.itzlazynox67.secrets;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.UUID;

/**
 * Persistent per-player evolution trial progress.
 *
 * Trial-world listeners call completeTrial only after their objective checks
 * have succeeded. This class deliberately does not treat merely reaching an
 * exit as completion; the world-specific objective listeners must validate it.
 */
public final class TrialProgressManager implements CommandExecutor {
    private static final String[] TRIALS = {
            "Blood", "Endurance", "Sacrifice", "Darkness", "Warden"
    };

    private final SecretsPlugin plugin;

    public TrialProgressManager(SecretsPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isComplete(UUID playerId, String artifactId, int trialNumber) {
        validateTrial(trialNumber);
        return plugin.getConfig().getBoolean(path(playerId, artifactId, trialNumber), false);
    }

    public boolean completeTrial(UUID playerId, String artifactId, int trialNumber) {
        validateTrial(trialNumber);
        String path = path(playerId, artifactId, trialNumber);
        if (plugin.getConfig().getBoolean(path, false)) return false;
        plugin.getConfig().set(path, true);
        plugin.saveConfig();
        if (plugin.getRitualManager() != null) plugin.getRitualManager().onTrialProgressChanged(playerId);
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) {
            online.sendMessage("§8[§cArtifacts§8] §a" + TRIALS[trialNumber - 1]
                    + " trial completed for §f" + artifactId + "§a!");
        }
        return true;
    }

    public int getCompletedCount(UUID playerId, String artifactId) {
        int count = 0;
        for (int i = 1; i <= TRIALS.length; i++) {
            if (isComplete(playerId, artifactId, i)) count++;
        }
        return count;
    }

    public void reset(UUID playerId, String artifactId) {
        String base = "trials.progress." + playerId + "." + normalizeArtifact(artifactId);
        plugin.getConfig().set(base, null);
        plugin.saveConfig();
    }

    private String path(UUID playerId, String artifactId, int trialNumber) {
        return "trials.progress." + playerId + "." + normalizeArtifact(artifactId)
                + "." + trialNumber;
    }

    private String normalizeArtifact(String artifactId) {
        return artifactId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
    }

    private void validateTrial(int trialNumber) {
        if (trialNumber < 1 || trialNumber > TRIALS.length) {
            throw new IllegalArgumentException("Trial number must be between 1 and 5.");
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§cOnly operators can manage trial progress.");
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§cUsage: /trial <status|complete|reset> <player> <artifact> [number]");
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
        if (!target.hasPlayedBefore() && !target.isOnline()) {
            sender.sendMessage("§cThat player has not joined this server.");
            return true;
        }
        String artifact = normalizeArtifact(args[2]);
        if (artifact.isBlank()) {
            sender.sendMessage("§cInvalid artifact ID.");
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "status" -> {
                sender.sendMessage("§e" + target.getName() + " — " + artifact + ": §f"
                        + getCompletedCount(target.getUniqueId(), artifact) + "/5 trials complete");
                for (int i = 1; i <= TRIALS.length; i++) {
                    sender.sendMessage((isComplete(target.getUniqueId(), artifact, i) ? "§a✓ " : "§7○ ")
                            + TRIALS[i - 1]);
                }
            }
            case "complete" -> {
                if (args.length != 4) {
                    sender.sendMessage("§cUsage: /trial complete <player> <artifact> <1-5>");
                    return true;
                }
                int number = parseTrial(args[3], sender);
                if (number == -1) return true;
                boolean changed = completeTrial(target.getUniqueId(), artifact, number);
                sender.sendMessage(changed ? "§aAdmin override: trial marked complete."
                        : "§eThat trial was already complete.");
            }
            case "reset" -> {
                reset(target.getUniqueId(), artifact);
                sender.sendMessage("§aReset all five trial records for " + target.getName()
                        + " and " + artifact + ".");
            }
            default -> sender.sendMessage("§cUsage: /trial <status|complete|reset> <player> <artifact> [number]");
        }
        return true;
    }

    private int parseTrial(String raw, CommandSender sender) {
        try {
            int number = Integer.parseInt(raw);
            if (number < 1 || number > 5) throw new NumberFormatException();
            return number;
        } catch (NumberFormatException exception) {
            sender.sendMessage("§cTrial number must be between 1 and 5.");
            return -1;
        }
    }
}
