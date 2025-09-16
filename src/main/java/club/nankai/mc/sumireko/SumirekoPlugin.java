package club.nankai.mc.sumireko;

import club.nankai.mc.sumireko.commands.AIRegionCommand;
import club.nankai.mc.sumireko.commands.PublicModeCommand;
import club.nankai.mc.sumireko.data.DataManager;
import club.nankai.mc.sumireko.listeners.CameraListener;
import club.nankai.mc.sumireko.listeners.ChatListener;
import club.nankai.mc.sumireko.listeners.PlayerListener;
import club.nankai.mc.sumireko.listeners.RegionListener;
import club.nankai.mc.sumireko.managers.AIManager;
import club.nankai.mc.sumireko.managers.CameraManager;
import club.nankai.mc.sumireko.managers.RegionManager;
import club.nankai.mc.sumireko.managers.PlayerModeManager;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Sumireko Plugin Main Class
 *
 * A comprehensive AI region plugin for Spigot that integrates AI models
 * with Minecraft regions to enhance player interaction experience.
 *
 * @author zhao-xiyuan
 * @version 1.0.0
 */
public class SumirekoPlugin extends JavaPlugin {

    private static SumirekoPlugin instance;

    private DataManager dataManager;
    private AIManager aiManager;
    private RegionManager regionManager;
    private PlayerModeManager playerModeManager;
    private CameraManager cameraManager;

    @Override
    public void onEnable() {
        instance = this;

        // Save default config
        saveDefaultConfig();

        // Initialize managers
        initializeManagers();

        // Register commands
        registerCommands();

        // Register listeners
        registerListeners();

        // Start auto-save task
        dataManager.scheduleAutoSave();

        getLogger().info("Sumireko Plugin has been enabled!");
        getLogger().info("Author: zhao-xiyuan");
        getLogger().info("Version: " + getDescription().getVersion());
        getLogger().info("Region cooldown feature: " +
                (getConfig().getBoolean("regions.enable_cooldown", true) ? "enabled" : "disabled"));
        getLogger().info("Camera feature: " +
                (getConfig().getBoolean("camera.enabled", true) ? "enabled" : "disabled"));
    }

    @Override
    public void onDisable() {
        // Save all data before shutdown
        if (dataManager != null) {
            dataManager.saveAllData();
        }

        // Shutdown AI manager
        if (aiManager != null) {
            aiManager.shutdown();
        }

        getLogger().info("Sumireko Plugin has been disabled!");
    }

    private void initializeManagers() {
        try {
            // Initialize data manager first
            dataManager = new DataManager(this);

            // Initialize other managers
            aiManager = new AIManager(this);
            regionManager = new RegionManager(this);
            playerModeManager = new PlayerModeManager(this);
            cameraManager = new CameraManager(this);

            // Load data
            dataManager.loadAllData();

            getLogger().info("All managers initialized successfully!");
        } catch (Exception e) {
            getLogger().severe("Failed to initialize managers: " + e.getMessage());
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    private void registerCommands() {
        try {
            // Register airegion command
            AIRegionCommand aiRegionCommand = new AIRegionCommand(this);
            getCommand("airegion").setExecutor(aiRegionCommand);
            getCommand("airegion").setTabCompleter(aiRegionCommand);

            // Register publicmode command
            PublicModeCommand publicModeCommand = new PublicModeCommand(this);
            getCommand("publicmode").setExecutor(publicModeCommand);

            getLogger().info("Commands registered successfully!");
        } catch (Exception e) {
            getLogger().severe("Failed to register commands: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private void registerListeners() {
        try {
            getServer().getPluginManager().registerEvents(new ChatListener(this), this);
            getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
            getServer().getPluginManager().registerEvents(new RegionListener(this), this);
            getServer().getPluginManager().registerEvents(new CameraListener(this), this);

            getLogger().info("Event listeners registered successfully!");
        } catch (Exception e) {
            getLogger().severe("Failed to register listeners: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void reloadPluginConfig() {
        reloadConfig();

        // Reinitialize managers with new config
        if (aiManager != null) {
            aiManager.reloadConfig();
        }

        getLogger().info("Configuration reloaded!");
    }

    // Getters for managers
    public static SumirekoPlugin getInstance() {
        return instance;
    }

    public DataManager getDataManager() {
        return dataManager;
    }

    public AIManager getAIManager() {
        return aiManager;
    }

    public RegionManager getRegionManager() {
        return regionManager;
    }

    public PlayerModeManager getPlayerModeManager() {
        return playerModeManager;
    }

    public CameraManager getCameraManager() {
        return cameraManager;
    }
}