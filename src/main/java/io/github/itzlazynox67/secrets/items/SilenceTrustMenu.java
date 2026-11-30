package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import java.util.*;

public final class SilenceTrustMenu implements Listener {
    private static final int PLAYER_SLOTS = 45;
    private final SecretsPlugin plugin;
    public SilenceTrustMenu(SecretsPlugin plugin) { this.plugin = plugin; }

    public void open(Player viewer) {
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54, ChatColor.DARK_AQUA + "Silence | Trusted Players");
        holder.inventory = inventory;
        LinkedHashSet<UUID> targets = new LinkedHashSet<>();
        for (Player online : Bukkit.getOnlinePlayers()) if (!online.equals(viewer)) targets.add(online.getUniqueId());
        String path = "silence.trusted." + viewer.getUniqueId();
        var section = plugin.getConfig().getConfigurationSection(path);
        if (section != null) for (String key : section.getKeys(false)) {
            try { targets.add(UUID.fromString(key)); }
            catch (IllegalArgumentException ignored) { plugin.getLogger().warning("Ignoring invalid Silence trusted-player UUID: " + key); }
        }
        int slot = 0;
        for (UUID id : targets) {
            if (slot >= PLAYER_SLOTS) break;
            OfflinePlayer target = Bukkit.getOfflinePlayer(id);
            String name = target.getName() == null ? id.toString() : target.getName();
            boolean trusted = plugin.getConfig().getBoolean(path + "." + id, false);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (meta != null) {
                meta.setOwningPlayer(target);
                meta.setDisplayName((trusted ? ChatColor.GREEN : ChatColor.YELLOW) + name);
                meta.setLore(List.of(ChatColor.GRAY + (target.isOnline() ? "Online" : "Offline"),
                    trusted ? ChatColor.GREEN + "Trusted — immune to Silence" : ChatColor.RED + "Not trusted",
                    ChatColor.YELLOW + "Click to " + (trusted ? "remove trust" : "trust this player")));
                head.setItemMeta(meta);
            }
            inventory.setItem(slot, head);
            holder.targetsBySlot.put(slot++, id);
        }
        if (slot == 0) {
            ItemStack empty = new ItemStack(Material.BARRIER);
            var meta = empty.getItemMeta();
            if (meta != null) { meta.setDisplayName(ChatColor.RED + "No other players found"); empty.setItemMeta(meta); }
            inventory.setItem(22, empty);
        }
        ItemStack info = new ItemStack(Material.ECHO_SHARD);
        var infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.setDisplayName(ChatColor.AQUA + "Silence Trust List");
            infoMeta.setLore(List.of(ChatColor.GRAY + "Click a player to toggle immunity.",
                ChatColor.GRAY + "Green = trusted; yellow = not trusted.",
                ChatColor.GRAY + "Your choices are saved permanently."));
            info.setItemMeta(infoMeta);
        }
        inventory.setItem(49, info);
        viewer.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player viewer)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) return;
        UUID targetId = holder.targetsBySlot.get(slot);
        if (targetId == null) return;
        String path = "silence.trusted." + viewer.getUniqueId() + "." + targetId;
        boolean trusted = plugin.getConfig().getBoolean(path, false);
        plugin.getConfig().set(path, trusted ? null : true);
        plugin.saveConfig();
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetId);
        String name = target.getName() == null ? targetId.toString() : target.getName();
        viewer.sendMessage(trusted ? ChatColor.RED + "Removed Silence immunity from " + name + "."
            : ChatColor.GREEN + name + " is now trusted and immune to all Silence abilities.");
        Player online = Bukkit.getPlayer(targetId);
        if (online != null) online.sendMessage(trusted ? ChatColor.RED + "Your trusted status against Silence was removed."
            : ChatColor.GREEN + "You are now trusted and immune to all Silence abilities.");
        open(viewer);
    }

    private static final class MenuHolder implements InventoryHolder {
        private final Map<Integer, UUID> targetsBySlot = new HashMap<>();
        private Inventory inventory;
        @Override public Inventory getInventory() { return inventory; }
    }
}
