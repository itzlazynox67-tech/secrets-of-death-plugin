package io.github.itzlazynox67.secrets;

import io.github.itzlazynox67.secrets.commands.ArtifactCommand;
import io.github.itzlazynox67.secrets.commands.DeathSoundsCommand;
import io.github.itzlazynox67.secrets.commands.BanHammerCommand;
import io.github.itzlazynox67.secrets.items.ArtifactRegistry;
import io.github.itzlazynox67.secrets.items.BanHammerListener;
import io.github.itzlazynox67.secrets.items.EnchantedTotemListener;
import io.github.itzlazynox67.secrets.items.ArtifactAbilityListener;
import io.github.itzlazynox67.secrets.items.SilenceAbilityListener;
import io.github.itzlazynox67.secrets.items.SilenceTrustShardListener;
import io.github.itzlazynox67.secrets.items.ShadowHarvesterAbilityListener;
import io.github.itzlazynox67.secrets.items.ExplosionProtectionManager;
import io.github.itzlazynox67.secrets.items.ProtectionRevokeMenu;
import io.github.itzlazynox67.secrets.items.CollectionMenu;
import io.github.itzlazynox67.secrets.items.MidasAbilityListener;
import io.github.itzlazynox67.secrets.items.SpeedDemonAbilityListener;
import io.github.itzlazynox67.secrets.items.MasterKeyAbilityListener;
import io.github.itzlazynox67.secrets.items.ChampionBladeAbilityListener;
import io.github.itzlazynox67.secrets.items.TarnishSwordAbilityListener;
import io.github.itzlazynox67.secrets.items.PoseidonsWrathAbilityListener;
import io.github.itzlazynox67.secrets.items.PoseidonTrustShardListener;
import io.github.itzlazynox67.secrets.items.MidasBlessingManager;
import io.github.itzlazynox67.secrets.items.MidasBlessingRevokeMenu;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class SecretsPlugin extends JavaPlugin {
    private ArtifactRegistry artifactRegistry;
    private ExplosionProtectionManager protectionManager;
    private ArtifactAbilityListener artifactAbilityListener;
    private SilenceAbilityListener silenceAbilityListener;
    private MidasAbilityListener midasAbilityListener;
    private SpeedDemonAbilityListener speedDemonAbilityListener;
    private MasterKeyAbilityListener masterKeyAbilityListener;
    private PoseidonsWrathAbilityListener poseidonsWrathAbilityListener;
    private ShadowHarvesterAbilityListener shadowHarvesterAbilityListener;
    private TarnishSwordAbilityListener tarnishSwordAbilityListener;
    private MidasBlessingManager midasBlessingManager;
    private MidasBlessingRevokeMenu midasBlessingRevokeMenu;
    private LifeManager lifeManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.lifeManager = new LifeManager(this);
        LifeManager lifeManager = this.lifeManager;
        getServer().getPluginManager().registerEvents(lifeManager, this);
        PluginCommand livesCommand = getCommand("lives");
        if (livesCommand != null) { livesCommand.setExecutor(lifeManager); livesCommand.setTabCompleter(lifeManager); }
        PluginCommand banHammerCommand = getCommand("banhammer");
        if (banHammerCommand != null) banHammerCommand.setExecutor(new BanHammerCommand(this));
        PluginCommand deathSoundsCommand = getCommand("deathsounds");
        if (deathSoundsCommand != null) {
            DeathSoundsCommand deathSoundsHandler = new DeathSoundsCommand(this);
            deathSoundsCommand.setExecutor(deathSoundsHandler);
            deathSoundsCommand.setTabCompleter(deathSoundsHandler);
        }
        getServer().getPluginManager().registerEvents(new EnchantedTotemListener(this), this);
        getServer().getPluginManager().registerEvents(new BanHammerListener(this), this);
        this.artifactRegistry = new ArtifactRegistry(this);
        this.protectionManager = new ExplosionProtectionManager(this);
        getServer().getPluginManager().registerEvents(protectionManager, this);
        getServer().getPluginManager().registerEvents(new ProtectionRevokeMenu(this), this);
        this.midasBlessingManager = new MidasBlessingManager(this);
        getServer().getPluginManager().registerEvents(midasBlessingManager, this);
        this.midasBlessingRevokeMenu = new MidasBlessingRevokeMenu(this);
        getServer().getPluginManager().registerEvents(midasBlessingRevokeMenu, this);
        this.midasAbilityListener = new MidasAbilityListener(this);
        getServer().getPluginManager().registerEvents(midasAbilityListener, this);
        this.speedDemonAbilityListener = new SpeedDemonAbilityListener(this);
        getServer().getPluginManager().registerEvents(speedDemonAbilityListener, this);
        this.masterKeyAbilityListener = new MasterKeyAbilityListener(this);
        getServer().getPluginManager().registerEvents(new ChampionBladeAbilityListener(this), this);
        this.tarnishSwordAbilityListener = new TarnishSwordAbilityListener(this);
        getServer().getPluginManager().registerEvents(tarnishSwordAbilityListener, this);
        this.poseidonsWrathAbilityListener = new PoseidonsWrathAbilityListener(this);
        getServer().getPluginManager().registerEvents(poseidonsWrathAbilityListener, this);
        getServer().getPluginManager().registerEvents(new PoseidonTrustShardListener(this), this);
        getServer().getPluginManager().registerEvents(masterKeyAbilityListener, this);
        this.artifactAbilityListener = new ArtifactAbilityListener(this);
        getServer().getPluginManager().registerEvents(new SilenceTrustShardListener(this), this);
        this.silenceAbilityListener = new SilenceAbilityListener(this);
        this.shadowHarvesterAbilityListener = new ShadowHarvesterAbilityListener(this);
        getServer().getPluginManager().registerEvents(artifactAbilityListener, this);
        getServer().getPluginManager().registerEvents(silenceAbilityListener, this);
        getServer().getPluginManager().registerEvents(shadowHarvesterAbilityListener, this);
        CollectionMenu collectionMenu = new CollectionMenu(this);
        getServer().getPluginManager().registerEvents(collectionMenu, this);
        PluginCommand command = getCommand("artifacts");
        if (command == null) {
            getLogger().severe("Command 'artifacts' is missing from plugin.yml. Disabling plugin.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        ArtifactCommand handler = new ArtifactCommand(this, artifactRegistry);
        command.setExecutor(handler);
        command.setTabCompleter(handler);
        getLogger().info("Artifacts enabled. Registered " + artifactRegistry.getDefinitions().size() + " collectible items.");
    }

    @Override
    public void onDisable() {
    }


    public boolean resetArtifactCooldowns(org.bukkit.entity.Player player, String artifactId) {
        if ("midas".equalsIgnoreCase(artifactId)) {
            return midasAbilityListener != null && midasAbilityListener.resetCooldowns(player);
        }
        if ("speed_demon".equalsIgnoreCase(artifactId)) {
            return speedDemonAbilityListener != null && speedDemonAbilityListener.resetCooldowns(player);
        }
        if ("master_key".equalsIgnoreCase(artifactId)) {
            return masterKeyAbilityListener != null && masterKeyAbilityListener.resetCooldowns(player);
        }
        if ("poseidons_wrath".equalsIgnoreCase(artifactId)) {
            return poseidonsWrathAbilityListener != null && poseidonsWrathAbilityListener.resetCooldowns(player);
        }
        if ("shadow_harvester".equalsIgnoreCase(artifactId)) {
            return shadowHarvesterAbilityListener != null && shadowHarvesterAbilityListener.resetCooldowns(player);
        }
        if ("tarnish_sword".equalsIgnoreCase(artifactId)) {
            return tarnishSwordAbilityListener != null && tarnishSwordAbilityListener.resetCooldowns(player);
        }
        if ("silence".equalsIgnoreCase(artifactId)) {
            return silenceAbilityListener != null && silenceAbilityListener.resetCooldowns(player, artifactId);
        }
        return artifactAbilityListener != null && artifactAbilityListener.resetCooldowns(player, artifactId);
    }

    public ExplosionProtectionManager getProtectionManager() { return protectionManager; }
    public LifeManager getLifeManager() { return lifeManager; }
    public MidasBlessingManager getMidasBlessingManager() { return midasBlessingManager; }
    public MidasBlessingRevokeMenu getMidasBlessingRevokeMenu() { return midasBlessingRevokeMenu; }
    public ArtifactRegistry getArtifactRegistry() { return artifactRegistry; }

    public void reloadPluginConfiguration() {
        reloadConfig();
        getLogger().info("Configuration reloaded.");
    }
}
