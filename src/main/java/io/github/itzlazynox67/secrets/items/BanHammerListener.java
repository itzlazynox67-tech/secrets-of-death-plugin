package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class BanHammerListener implements Listener {
    private final SecretsPlugin plugin;
    private final NamespacedKey artifactIdKey;
    private final Map<UUID, UUID> lastBanHammerHit = new HashMap<>();
    private final Set<UUID> pendingFakeQuit = new HashSet<>();
    private final Set<UUID> pendingSpectator = new HashSet<>();

    public BanHammerListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.artifactIdKey = new NamespacedKey(plugin, "collectible_id");
    }

    private boolean isBanHammer(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        return "ban_hammer".equals(item.getItemMeta().getPersistentDataContainer()
                .get(artifactIdKey, PersistentDataType.STRING));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerHit(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim) || !(event.getDamager() instanceof Player attacker)) return;
        if (isBanHammer(attacker.getInventory().getItemInMainHand())) {
            lastBanHammerHit.put(victim.getUniqueId(), attacker.getUniqueId());
        } else {
            lastBanHammerHit.remove(victim.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        UUID attackerId = lastBanHammerHit.remove(victim.getUniqueId());
        Player killer = victim.getKiller();
        if (attackerId == null || killer == null || !attackerId.equals(killer.getUniqueId())) return;

        event.setDeathMessage(null);
        Bukkit.broadcastMessage(ChatColor.YELLOW + victim.getName() + " left the game");

        if (victim.isOp()) {
            pendingSpectator.add(victim.getUniqueId());
            return;
        }

        pendingFakeQuit.add(victim.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (victim.isOnline()) {
                victim.kickPlayer(ChatColor.DARK_RED + "The Ban Hammer has removed you from this server.");
            } else {
                pendingFakeQuit.remove(victim.getUniqueId());
            }
        });
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (!pendingSpectator.remove(playerId)) return;
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) player.setGameMode(GameMode.SPECTATOR);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (pendingFakeQuit.remove(playerId)) event.setQuitMessage(null);
        lastBanHammerHit.remove(playerId);
        pendingSpectator.remove(playerId);
    }
}
