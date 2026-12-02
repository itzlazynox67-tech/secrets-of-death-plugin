package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;
import java.util.UUID;

public final class PoseidonTrustShardListener implements Listener {
    private final SecretsPlugin plugin;
    private final NamespacedKey shardKey;
    private final NamespacedKey ownerKey;

    public PoseidonTrustShardListener(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.shardKey = new NamespacedKey(plugin, "poseidon_trust_shard");
        this.ownerKey = new NamespacedKey(plugin, "poseidon_trust_owner");
    }

    public static void giveShard(SecretsPlugin plugin, Player holder) {
        NamespacedKey shardKey = new NamespacedKey(plugin, "poseidon_trust_shard");
        NamespacedKey ownerKey = new NamespacedKey(plugin, "poseidon_trust_owner");
        for (ItemStack item : holder.getInventory().getContents()) {
            if (isShard(item, shardKey, ownerKey, holder.getUniqueId())) {
                holder.sendMessage(ChatColor.AQUA + "Poseidon's Wrath: You already have a Trust Shard.");
                return;
            }
        }
        ItemStack shard = new ItemStack(Material.ECHO_SHARD);
        ItemMeta meta = shard.getItemMeta();
        meta.setDisplayName(ChatColor.BLUE + "" + ChatColor.BOLD + "Poseidon's Trust Shard");
        meta.setLore(List.of(
                ChatColor.GRAY + "A gift from the wielder of Poseidon's Wrath.",
                ChatColor.AQUA + "Right-click a player to make them trusted.",
                ChatColor.DARK_GRAY + "Single use"
        ));
        meta.getPersistentDataContainer().set(shardKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, holder.getUniqueId().toString());
        shard.setItemMeta(meta);
        var leftovers = holder.getInventory().addItem(shard);
        leftovers.values().forEach(item -> holder.getWorld().dropItemNaturally(holder.getLocation(), item));
        holder.sendMessage(ChatColor.AQUA + "Poseidon's Wrath: You received a Trust Shard. Right-click someone with it to grant them immunity to your abilities.");
    }

    private static boolean isShard(ItemStack item, NamespacedKey shardKey, NamespacedKey ownerKey, UUID owner) {
        if (item == null || item.getType() != Material.ECHO_SHARD || !item.hasItemMeta()) return false;
        var pdc = item.getItemMeta().getPersistentDataContainer();
        String storedOwner = pdc.get(ownerKey, PersistentDataType.STRING);
        return pdc.has(shardKey, PersistentDataType.BYTE) && owner.toString().equals(storedOwner);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerUseShard(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Player target)) return;
        Player giver = event.getPlayer();
        ItemStack item = giver.getInventory().getItem(event.getHand());
        if (item == null || item.getType() != Material.ECHO_SHARD || !item.hasItemMeta()
                || !item.getItemMeta().getPersistentDataContainer().has(shardKey, PersistentDataType.BYTE)) return;

        String ownerText = item.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
        UUID owner;
        try {
            owner = UUID.fromString(ownerText);
        } catch (RuntimeException ex) {
            giver.sendMessage(ChatColor.RED + "This Poseidon's Trust Shard is invalid.");
            event.setCancelled(true);
            return;
        }
        if (target.getUniqueId().equals(owner)) {
            giver.sendMessage(ChatColor.RED + "You cannot use the Trust Shard on its owner.");
            event.setCancelled(true);
            return;
        }

        String path = "poseidons_wrath.trusted." + owner + "." + target.getUniqueId();
        if (plugin.getConfig().getBoolean(path, false)) {
            giver.sendMessage(ChatColor.YELLOW + target.getName() + " is already trusted by this Poseidon's Wrath holder.");
            event.setCancelled(true);
            return;
        }
        plugin.getConfig().set(path, true);
        plugin.saveConfig();
        item.setAmount(item.getAmount() - 1);
        giver.sendMessage(ChatColor.GREEN + target.getName() + " is now immune to all abilities from this Poseidon's Wrath holder.");
        target.sendMessage(ChatColor.AQUA + "You have been trusted by a Poseidon's Wrath holder. Their abilities will not affect you.");
        event.setCancelled(true);
    }
}
