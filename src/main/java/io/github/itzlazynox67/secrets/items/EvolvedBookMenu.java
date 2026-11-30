package io.github.itzlazynox67.secrets.items;

import io.github.itzlazynox67.secrets.SecretsPlugin;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

public final class EvolvedBookMenu implements Listener {
    private final SecretsPlugin plugin;
    private final NamespacedKey artifactKey;
    private final NamespacedKey evolvedKey;

    public EvolvedBookMenu(SecretsPlugin plugin) {
        this.plugin = plugin;
        this.artifactKey = new NamespacedKey(plugin, "artifact_id");
        this.evolvedKey = new NamespacedKey(plugin, "artifact_evolved");
    }

    @EventHandler
    public void onBookUse(PlayerInteractEvent event) {
        if (event.getHand() == null || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()) return;
        var data = item.getItemMeta().getPersistentDataContainer();
        if (!"secrets_of_death".equals(data.get(artifactKey, PersistentDataType.STRING))
                || !Byte.valueOf((byte) 1).equals(data.get(evolvedKey, PersistentDataType.BYTE))) return;
        event.setCancelled(true);
        open(event.getPlayer(), 0);
    }

    private void open(Player player, int page) {
        BookPageHolder holder = new BookPageHolder(page);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                ChatColor.DARK_GRAY + "Secrets of Death " + ChatColor.GRAY + "(" + (page + 1) + "/5)");
        holder.inventory = inventory;

        ItemStack background = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, background);

        switch (page) {
            case 0 -> {
                add(inventory, 10, "TNT", "tnt", "Explosive artifact item.");
                add(inventory, 12, "Flint and Steel", "flint_and_steel", "Claim the flint and steel.");
                add(inventory, 14, "Fireworks", "fireworks", "Claim the fireworks.");
                add(inventory, 16, "Explosion Protection Gift", "explosion_gift", "Claim the protection gift.");
            }
            case 1 -> {
                add(inventory, 10, "Spear", "eclipse", "Claim the spear.");
                add(inventory, 12, "Mace", "deaths_embrace", "Claim the mace.");
                add(inventory, 14, "Death's Helmet", "death_helmet", "Claim the helmet.");
                add(inventory, 16, "Death's Chestplate", "death_chestplate", "Claim the chestplate.");
                add(inventory, 20, "Death's Leggings", "death_leggings", "Claim the leggings.");
                add(inventory, 24, "Death's Boots", "death_boots", "Claim the boots.");
            }
            case 2 -> {
                add(inventory, 10, "TNT Minecarts", "tnt_minecart", "Claim TNT minecarts.");
                add(inventory, 12, "Railroads", "rails", "Claim railroad items.");
                add(inventory, 14, "Blastforge Pickaxe", "blastforge", "Claim Blastforge.");
                add(inventory, 16, "Hellfire", "hellfire", "Claim Hellfire.");
                add(inventory, 20, "Deadlock Axe", "deadlock", "Claim Deadlock.");
                add(inventory, 22, "Phoenix Wings", "phoenix_wings", "Claim Phoenix Wings.");
                add(inventory, 24, "Immortality", "enchanted_totem", "Claim Immortality.");
            }
            case 3 -> {
                addInfo(inventory, 20, "Destination", "Configured destination coordinates are shown in the original book.");
                addAction(inventory, 24, Material.REDSTONE, "REVOKE", "/artifacts revoke", "Open the protection revocation menu.");
            }
            case 4 -> {
                addAction(inventory, 22, Material.NETHER_STAR, "BLOOD MOON", "/artifacts claim bloodmoon",
                        "Activate the evolved ability. Costs one life and has a 30-day cooldown.");
            }
            default -> { }
        }

        if (page > 0) inventory.setItem(45, item(Material.ARROW, ChatColor.WHITE + "Previous page", List.of(ChatColor.GRAY + "Go back one page.")));
        inventory.setItem(49, item(Material.BARRIER, ChatColor.DARK_RED + "Close", List.of(ChatColor.GRAY + "Close this book.")));
        if (page < 4) inventory.setItem(53, item(Material.ARROW, ChatColor.WHITE + "Next page", List.of(ChatColor.GRAY + "Turn to the next page.")));
        player.openInventory(inventory);
        player.playSound(player.getLocation(), org.bukkit.Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.0f);
    }

    private void add(Inventory inventory, int slot, String name, String id, String description) {
        addAction(inventory, slot, Material.PAPER, name, "/artifacts claim " + id, description);
    }

    private void addInfo(Inventory inventory, int slot, String name, String description) {
        inventory.setItem(slot, item(Material.WRITABLE_BOOK, ChatColor.WHITE + name, List.of(ChatColor.GRAY + description)));
    }

    private void addAction(Inventory inventory, int slot, Material material, String name, String command, String description) {
        inventory.setItem(slot, item(material, ChatColor.WHITE + name,
                List.of(ChatColor.GRAY + description, ChatColor.DARK_GRAY + "Click to select")));
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        stack.setItemMeta(meta);
        return stack;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof BookPageHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getView().getTopInventory()) return;
        int slot = event.getRawSlot();
        if (slot == 49) {
            player.closeInventory();
            return;
        }
        if (slot == 45 && holder.page > 0) {
            open(player, holder.page - 1);
            return;
        }
        if (slot == 53 && holder.page < 4) {
            open(player, holder.page + 1);
            return;
        }
        String command = switch (holder.page) {
            case 0 -> switch (slot) {
                case 10 -> "artifacts claim tnt";
                case 12 -> "artifacts claim flint_and_steel";
                case 14 -> "artifacts claim fireworks";
                case 16 -> "artifacts claim explosion_gift";
                default -> null;
            };
            case 1 -> switch (slot) {
                case 10 -> "artifacts claim eclipse";
                case 12 -> "artifacts claim deaths_embrace";
                case 14 -> "artifacts claim death_helmet";
                case 16 -> "artifacts claim death_chestplate";
                case 20 -> "artifacts claim death_leggings";
                case 24 -> "artifacts claim death_boots";
                default -> null;
            };
            case 2 -> switch (slot) {
                case 10 -> "artifacts claim tnt_minecart";
                case 12 -> "artifacts claim rails";
                case 14 -> "artifacts claim blastforge";
                case 16 -> "artifacts claim hellfire";
                case 20 -> "artifacts claim deadlock";
                case 22 -> "artifacts claim phoenix_wings";
                case 24 -> "artifacts claim enchanted_totem";
                default -> null;
            };
            case 3 -> slot == 24 ? "artifacts revoke" : null;
            case 4 -> slot == 22 ? "artifacts claim bloodmoon" : null;
            default -> null;
        };
        if (command != null) {
            player.closeInventory();
            player.performCommand(command);
        }
    }

    private static final class BookPageHolder implements InventoryHolder {
        private final int page;
        private Inventory inventory;
        private BookPageHolder(int page) { this.page = page; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
