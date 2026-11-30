package io.github.itzlazynox67.secrets;

import io.github.itzlazynox67.secrets.items.ArtifactDefinition;
import io.github.itzlazynox67.secrets.items.SecretsBookFactory;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import java.util.Locale;
import java.util.UUID;

public final class RitualManager implements CommandExecutor, Listener {
    private static final String ARTIFACT="secrets_of_death", WORLD_NAME="evolution_trials";
    private final SecretsPlugin plugin;
    public RitualManager(SecretsPlugin plugin){this.plugin=plugin;}

    @Override public boolean onCommand(@NotNull CommandSender sender,@NotNull Command command,@NotNull String label,@NotNull String[] args){
        if(!sender.isOp()){sender.sendMessage("§cOnly operators can manage the ritual.");return true;}
        if(args.length==0||args[0].equalsIgnoreCase("status")){
            Location l=getRitualLocation();sender.sendMessage(l==null?"§eNo ritual placed. Stand at the center and run /ritual set.":"§aRitual: §f"+l.getWorld().getName()+" "+l.getBlockX()+" "+l.getBlockY()+" "+l.getBlockZ());return true;
        }
        switch(args[0].toLowerCase(Locale.ROOT)){
            case "set"->{if(!(sender instanceof Player p)){sender.sendMessage("§cRun this in-game.");return true;}Location l=p.getLocation().getBlock().getLocation();plugin.getConfig().set("ritual.placed",true);plugin.getConfig().set("ritual.location.world",l.getWorld().getName());plugin.getConfig().set("ritual.location.x",l.getBlockX());plugin.getConfig().set("ritual.location.y",l.getBlockY());plugin.getConfig().set("ritual.location.z",l.getBlockZ());plugin.saveConfig();p.sendMessage("§aRitual saved. Drop the Secrets book within 5 blocks to offer it.");}
            case "remove"->{plugin.getConfig().set("ritual.placed",false);plugin.saveConfig();sender.sendMessage("§eRitual location removed; blocks untouched.");}
            case "return"->{if(args.length!=2){sender.sendMessage("§cUsage: /ritual return <player>");return true;}Player p=Bukkit.getPlayerExact(args[1]);if(p==null){sender.sendMessage("§cPlayer must be online.");return true;}recover(p);sender.sendMessage("§aEscrow recovery attempted.");}
            default->sender.sendMessage("§cUsage: /ritual <set|status|remove|return>");
        }return true;
    }
    @EventHandler(ignoreCancelled=true) public void onOffer(PlayerDropItemEvent e){
        Item entity=e.getItemDrop();ItemStack item=entity.getItemStack();if(!isBook(item))return;Location altar=getRitualLocation();
        if(altar==null||!altar.getWorld().equals(entity.getWorld())||altar.distanceSquared(entity.getLocation())>25)return;
        Player p=e.getPlayer();String path=path(p.getUniqueId());String state=plugin.getConfig().getString(path+".state","NONE");
        if(state.equals("NONE")){
            if(isEvolved(item)){p.sendMessage("§cThis artifact is already evolved.");return;}Location back=p.getLocation();
            plugin.getConfig().set(path+".book",item.clone());plugin.getConfig().set(path+".return.world",back.getWorld().getName());
            plugin.getConfig().set(path+".return.x",back.getX());plugin.getConfig().set(path+".return.y",back.getY());plugin.getConfig().set(path+".return.z",back.getZ());
            plugin.getConfig().set(path+".return.yaw",back.getYaw());plugin.getConfig().set(path+".return.pitch",back.getPitch());plugin.getConfig().set(path+".state","IN_TRIALS");plugin.saveConfig();
            entity.remove();p.sendMessage("§5The ritual accepts your book and safely stores it. You are being sent to the Evolution Grounds.");sendToTrials(p);return;
        }
        if(state.equals("IN_TRIALS")){p.sendMessage("§cYour book is already held by the ritual. Complete all five trials first.");return;}
        if(state.equals("READY")||state.equals("RETURNED")){
            if(isEvolved(item)){p.sendMessage("§cThis artifact has already evolved.");return;}
            if(plugin.getTrialProgressManager().getCompletedCount(p.getUniqueId(),ARTIFACT)<5){p.sendMessage("§cAll five trials must be complete.");return;}
            ArtifactDefinition def=plugin.getArtifactRegistry().get("book");if(def==null){p.sendMessage("§cEvolution unavailable; your book was not consumed.");return;}
            entity.remove();ItemStack evolved=SecretsBookFactory.createEvolved(plugin,def);plugin.getConfig().set(path,null);plugin.saveConfig();give(p,evolved);
            p.sendMessage("§d§lSECRETS OF DEATH HAS EVOLVED! §5BLOOD MOON is unlocked.");p.playSound(p.getLocation(),Sound.UI_TOAST_CHALLENGE_COMPLETE,1f,0.7f);
        }
    }
    private void sendToTrials(Player p){
        World w=Bukkit.getWorld(WORLD_NAME);if(w==null)w=new WorldCreator(WORLD_NAME).environment(World.Environment.NORMAL).type(WorldType.FLAT).generateStructures(false).createWorld();
        if(w==null){p.sendMessage("§cTrial world failed to load. Book is safe; use /ritual return "+p.getName()+".");return;}
        if(w.getBlockAt(0,79,0).getType()==Material.AIR)for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++)w.getBlockAt(x,79,z).setType(Material.DEEPSLATE_BRICKS,false);
        w.getBlockAt(0,80,0).setType(Material.AIR,false);w.getBlockAt(0,81,0).setType(Material.AIR,false);w.setSpawnLocation(0,81,0);p.teleportAsync(new Location(w,0.5,81,0.5));
        p.sendMessage("§eEvolution Grounds loaded. Trial arenas/objectives are not installed yet; an operator can record verified completions with /trial complete.");
    }
    public void onTrialProgressChanged(UUID id){
        String path=path(id);if(!"IN_TRIALS".equals(plugin.getConfig().getString(path+".state")))return;
        if(plugin.getTrialProgressManager().getCompletedCount(id,ARTIFACT)<5)return;plugin.getConfig().set(path+".state","READY");plugin.saveConfig();Player p=Bukkit.getPlayer(id);if(p!=null)returnBook(id,p);
    }
    @EventHandler public void onJoin(PlayerJoinEvent e){
        Player p=e.getPlayer();String path=path(p.getUniqueId());
        if("IN_TRIALS".equals(plugin.getConfig().getString(path+".state"))&&plugin.getTrialProgressManager().getCompletedCount(p.getUniqueId(),ARTIFACT)==5){plugin.getConfig().set(path+".state","READY");plugin.saveConfig();}
        if("READY".equals(plugin.getConfig().getString(path+".state")))returnBook(p.getUniqueId(),p);
    }
    private void returnBook(UUID id,Player p){
        String path=path(id);ItemStack book=plugin.getConfig().getItemStack(path+".book");if(book==null){p.sendMessage("§cEscrow record missing. Ask an operator to run /ritual return "+p.getName()+".");return;}
        Location back=returnLocation(path);plugin.getConfig().set(path+".state","RETURNED");plugin.getConfig().set(path+".book",null);plugin.saveConfig();give(p,book);if(back!=null)p.teleportAsync(back);p.sendMessage("§aAll five trials complete. Your original book is returned. Offer it again to evolve.");
    }
    private void recover(Player p){String path=path(p.getUniqueId());ItemStack book=plugin.getConfig().getItemStack(path+".book");if(book==null){p.sendMessage("§eNo stored book found.");return;}plugin.getConfig().set(path,null);plugin.saveConfig();give(p,book);p.sendMessage("§aYour original book was recovered.");}
    private Location returnLocation(String path){String n=plugin.getConfig().getString(path+".return.world");World w=n==null?null:Bukkit.getWorld(n);if(w==null)return null;return new Location(w,plugin.getConfig().getDouble(path+".return.x"),plugin.getConfig().getDouble(path+".return.y"),plugin.getConfig().getDouble(path+".return.z"),(float)plugin.getConfig().getDouble(path+".return.yaw"),(float)plugin.getConfig().getDouble(path+".return.pitch"));}
    private void give(Player p,ItemStack item){plugin.getServer().getScheduler().runTask(plugin,()->{var rest=p.getInventory().addItem(item);rest.values().forEach(i->p.getWorld().dropItemNaturally(p.getLocation(),i));});}
    private boolean isBook(ItemStack i){return i!=null&&i.getType()==Material.WRITTEN_BOOK&&i.hasItemMeta()&&ARTIFACT.equals(i.getItemMeta().getPersistentDataContainer().get(new NamespacedKey(plugin,"artifact_id"),PersistentDataType.STRING));}
    private boolean isEvolved(ItemStack i){return i.getItemMeta().getPersistentDataContainer().getOrDefault(new NamespacedKey(plugin,"artifact_evolved"),PersistentDataType.BYTE,(byte)0)==(byte)1;}
    private String path(UUID id){return "ritual.sessions."+id;}
    public Location getRitualLocation(){if(!plugin.getConfig().getBoolean("ritual.placed",false))return null;String n=plugin.getConfig().getString("ritual.location.world");World w=n==null?null:Bukkit.getWorld(n);if(w==null)return null;return new Location(w,plugin.getConfig().getInt("ritual.location.x"),plugin.getConfig().getInt("ritual.location.y"),plugin.getConfig().getInt("ritual.location.z"));}
}