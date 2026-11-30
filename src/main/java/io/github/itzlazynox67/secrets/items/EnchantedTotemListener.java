package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.Particle;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class EnchantedTotemListener implements Listener {
    private final SecretsPlugin plugin;
    private final NamespacedKey artifactIdKey;

    public EnchantedTotemListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.artifactIdKey = new NamespacedKey(plugin, "collectible_id");
        startImmortalityParticles();
    }

    private void startImmortalityParticles() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                if (!isEnchantedTotem(player.getInventory().getItemInOffHand())) continue;
                Location center = player.getLocation().add(0, 1.0, 0);
                player.getWorld().spawnParticle(Particle.DUST, center, 3, 0.28, 0.42, 0.28, 0,
                        new Particle.DustOptions(Color.fromRGB(190, 120, 255), 1.15f));
                player.getWorld().spawnParticle(Particle.END_ROD, center, 1, 0.22, 0.35, 0.22, 0.005);
            }
        }, 10L, 10L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.getHand() != EquipmentSlot.OFF_HAND) return;

        ItemStack usedTotem = player.getInventory().getItemInOffHand();
        if (!isEnchantedTotem(usedTotem)) return;

        // Vanilla consumes the totem after this event. Save its exact item data
        // now, then restore it on the next tick after vanilla finishes.
        ItemStack copy = usedTotem.clone();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;

            ItemStack offhand = player.getInventory().getItemInOffHand();
            if (offhand == null || offhand.getType().isAir()) {
                player.getInventory().setItemInOffHand(copy);
                player.updateInventory();
                player.sendMessage("§5Your Enchanted Totem returns to your offhand.");
                return;
            }

            // Never overwrite another item if the player changed their offhand
            // during the resurrection animation.
            var leftovers = player.getInventory().addItem(copy);
            leftovers.values().forEach(item ->
                    player.getWorld().dropItemNaturally(player.getLocation(), item));
            player.sendMessage("§5Your Enchanted Totem returned to your inventory. Put it back in your offhand to keep its protection.");
        });
    }

    private boolean isEnchantedTotem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        String id = item.getItemMeta().getPersistentDataContainer()
                .get(artifactIdKey, PersistentDataType.STRING);
        return "enchanted_totem".equals(id);
    }
}
