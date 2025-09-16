package club.nankai.mc.sumireko.data;

import club.nankai.mc.sumireko.SumirekoPlugin;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Handles all data persistence for the plugin
 */
public class DataManager {

    private final SumirekoPlugin plugin;
    private final File dataFolder;
    private final File regionsFile;
    private final File playerModesFile;
    private final File playerRegionCooldownsFile;
    private final File playerCameraCooldownsFile;
    private final Gson gson;

    public DataManager(SumirekoPlugin plugin) {
        this.plugin = plugin;
        this.dataFolder = plugin.getDataFolder();
        this.regionsFile = new File(dataFolder, "regions.json");
        this.playerModesFile = new File(dataFolder, "player_modes.json");
        this.playerRegionCooldownsFile = new File(dataFolder, "player_region_cooldowns.json");
        this.playerCameraCooldownsFile = new File(dataFolder, "player_camera_cooldowns.json");

        // Initialize Gson with pretty printing and null serialization
        this.gson = new GsonBuilder()
                .setPrettyPrinting()
                .serializeNulls()
                .create();

        // Create data folder if it doesn't exist
        if (!dataFolder.exists()) {
            boolean created = dataFolder.mkdirs();
            if (created) {
                plugin.getLogger().info("Created data folder: " + dataFolder.getAbsolutePath());
            } else {
                plugin.getLogger().severe("Failed to create data folder: " + dataFolder.getAbsolutePath());
            }
        }

        // Check folder permissions
        if (!dataFolder.canWrite()) {
            plugin.getLogger().severe("Data folder is not writable: " + dataFolder.getAbsolutePath());
        }
    }

    /**
     * Load all data from files
     */
    public void loadAllData() {
        loadRegions();
        loadPlayerModes();
        loadPlayerRegionCooldowns();
        loadPlayerCameraCooldowns();
    }

    /**
     * Save all data to files
     */
    public void saveAllData() {
        saveRegions();
        savePlayerModes();
        savePlayerRegionCooldowns();
        savePlayerCameraCooldowns();
    }

    /**
     * Load regions from JSON file
     */
    public void loadRegions() {
        if (!regionsFile.exists()) {
            plugin.getLogger().info("Regions file not found, starting with empty regions");
            return;
        }

        try (FileReader reader = new FileReader(regionsFile, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<Map<String, Region>>(){}.getType();
            Map<String, Region> regions = gson.fromJson(reader, type);

            if (regions == null) {
                regions = new HashMap<>();
            }

            plugin.getRegionManager().loadRegions(regions);
            plugin.getLogger().info("Successfully loaded " + regions.size() + " regions from file");

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to load regions from file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to parse regions file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Save regions to JSON file
     */
    public void saveRegions() {
        try {
            Map<String, Region> regions = plugin.getRegionManager().getRegionsForSaving();

            // Debug logging
            if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                plugin.getLogger().info("Attempting to save " + regions.size() + " regions");
                for (Map.Entry<String, Region> entry : regions.entrySet()) {
                    plugin.getLogger().info("Region: " + entry.getKey() + " -> " + entry.getValue().getName());
                }
            }

            // Create backup of existing file
            if (regionsFile.exists()) {
                File backupFile = new File(dataFolder, "regions.json.bak");
                try {
                    Files.copy(regionsFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    plugin.getLogger().warning("Failed to create backup: " + e.getMessage());
                }
            }

            // Write new file
            try (FileWriter writer = new FileWriter(regionsFile, StandardCharsets.UTF_8)) {
                String jsonString = gson.toJson(regions);
                writer.write(jsonString);
                writer.flush();

                plugin.getLogger().info("Successfully saved " + regions.size() + " regions to file: " + regionsFile.getAbsolutePath());

                // Verify file was written
                if (regionsFile.exists() && regionsFile.length() > 0) {
                    plugin.getLogger().info("File verification passed. File size: " + regionsFile.length() + " bytes");
                } else {
                    plugin.getLogger().severe("File verification failed! File may not have been written correctly.");
                }

            }

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save regions to file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Unexpected error while saving regions: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Load player modes from JSON file
     */
    public void loadPlayerModes() {
        if (!playerModesFile.exists()) {
            plugin.getLogger().info("Player modes file not found, starting with default modes");
            return;
        }

        try (FileReader reader = new FileReader(playerModesFile, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<Map<String, Boolean>>(){}.getType();
            Map<String, Boolean> playerModesRaw = gson.fromJson(reader, type);

            if (playerModesRaw == null) {
                playerModesRaw = new HashMap<>();
            }

            // Convert string UUIDs to UUID objects
            Map<UUID, Boolean> playerModes = new HashMap<>();
            for (Map.Entry<String, Boolean> entry : playerModesRaw.entrySet()) {
                try {
                    UUID playerId = UUID.fromString(entry.getKey());
                    playerModes.put(playerId, entry.getValue());
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid UUID in player modes file: " + entry.getKey());
                }
            }

            plugin.getPlayerModeManager().loadPlayerModes(playerModes);
            plugin.getLogger().info("Successfully loaded chat modes for " + playerModes.size() + " players");

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to load player modes from file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to parse player modes file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Save player modes to JSON file
     */
    public void savePlayerModes() {
        try {
            Map<UUID, Boolean> playerModes = plugin.getPlayerModeManager().getPlayerModesForSaving();

            // Convert UUID keys to strings for JSON serialization
            Map<String, Boolean> playerModesForSaving = new HashMap<>();
            for (Map.Entry<UUID, Boolean> entry : playerModes.entrySet()) {
                playerModesForSaving.put(entry.getKey().toString(), entry.getValue());
            }

            // Create backup of existing file
            if (playerModesFile.exists()) {
                File backupFile = new File(dataFolder, "player_modes.json.bak");
                try {
                    Files.copy(playerModesFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    plugin.getLogger().warning("Failed to create backup: " + e.getMessage());
                }
            }

            // Write new file
            try (FileWriter writer = new FileWriter(playerModesFile, StandardCharsets.UTF_8)) {
                gson.toJson(playerModesForSaving, writer);
                writer.flush();
                plugin.getLogger().info("Successfully saved chat modes for " + playerModes.size() + " players");
            }

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save player modes to file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Unexpected error while saving player modes: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Load player region cooldowns from JSON file
     */
    public void loadPlayerRegionCooldowns() {
        if (!playerRegionCooldownsFile.exists()) {
            plugin.getLogger().info("Player region cooldowns file not found, starting with empty cooldowns");
            return;
        }

        try (FileReader reader = new FileReader(playerRegionCooldownsFile, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<Map<String, Map<String, Long>>>(){}.getType();
            Map<String, Map<String, Long>> cooldownsRaw = gson.fromJson(reader, type);

            if (cooldownsRaw == null) {
                cooldownsRaw = new HashMap<>();
            }

            // Convert string UUIDs to UUID objects
            Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
            for (Map.Entry<String, Map<String, Long>> entry : cooldownsRaw.entrySet()) {
                try {
                    UUID playerId = UUID.fromString(entry.getKey());
                    cooldowns.put(playerId, new HashMap<>(entry.getValue()));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid UUID in player region cooldowns file: " + entry.getKey());
                }
            }

            plugin.getRegionManager().loadPlayerRegionCooldowns(cooldowns);
            plugin.getLogger().info("Successfully loaded region cooldowns for " + cooldowns.size() + " players");

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to load player region cooldowns from file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to parse player region cooldowns file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Save player region cooldowns to JSON file
     */
    public void savePlayerRegionCooldowns() {
        try {
            Map<UUID, Map<String, Long>> cooldowns = plugin.getRegionManager().getPlayerRegionCooldownsForSaving();

            // Convert UUID keys to strings for JSON serialization
            Map<String, Map<String, Long>> cooldownsForSaving = new HashMap<>();
            for (Map.Entry<UUID, Map<String, Long>> entry : cooldowns.entrySet()) {
                cooldownsForSaving.put(entry.getKey().toString(), new HashMap<>(entry.getValue()));
            }

            // Create backup of existing file
            if (playerRegionCooldownsFile.exists()) {
                File backupFile = new File(dataFolder, "player_region_cooldowns.json.bak");
                try {
                    Files.copy(playerRegionCooldownsFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    plugin.getLogger().warning("Failed to create backup: " + e.getMessage());
                }
            }

            // Write new file
            try (FileWriter writer = new FileWriter(playerRegionCooldownsFile, StandardCharsets.UTF_8)) {
                gson.toJson(cooldownsForSaving, writer);
                writer.flush();

                if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false)) {
                    plugin.getLogger().info("Successfully saved region cooldowns for " + cooldowns.size() + " players");
                }
            }

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save player region cooldowns to file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Unexpected error while saving player region cooldowns: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Load player camera cooldowns from JSON file
     */
    public void loadPlayerCameraCooldowns() {
        if (!playerCameraCooldownsFile.exists()) {
            plugin.getLogger().info("Player camera cooldowns file not found, starting with empty cooldowns");
            return;
        }

        try (FileReader reader = new FileReader(playerCameraCooldownsFile, StandardCharsets.UTF_8)) {
            Type type = new TypeToken<Map<String, Map<String, Long>>>(){}.getType();
            Map<String, Map<String, Long>> cooldownsRaw = gson.fromJson(reader, type);

            if (cooldownsRaw == null) {
                cooldownsRaw = new HashMap<>();
            }

            // Convert string UUIDs to UUID objects
            Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
            for (Map.Entry<String, Map<String, Long>> entry : cooldownsRaw.entrySet()) {
                try {
                    UUID playerId = UUID.fromString(entry.getKey());
                    cooldowns.put(playerId, new HashMap<>(entry.getValue()));
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid UUID in player camera cooldowns file: " + entry.getKey());
                }
            }

            plugin.getCameraManager().loadPlayerCameraCooldowns(cooldowns);
            plugin.getLogger().info("Successfully loaded camera cooldowns for " + cooldowns.size() + " players");

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to load player camera cooldowns from file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Failed to parse player camera cooldowns file: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Save player camera cooldowns to JSON file
     */
    public void savePlayerCameraCooldowns() {
        try {
            Map<UUID, Map<String, Long>> cooldowns = plugin.getCameraManager().getPlayerCameraCooldownsForSaving();

            // Convert UUID keys to strings for JSON serialization
            Map<String, Map<String, Long>> cooldownsForSaving = new HashMap<>();
            for (Map.Entry<UUID, Map<String, Long>> entry : cooldowns.entrySet()) {
                cooldownsForSaving.put(entry.getKey().toString(), new HashMap<>(entry.getValue()));
            }

            // Create backup of existing file
            if (playerCameraCooldownsFile.exists()) {
                File backupFile = new File(dataFolder, "player_camera_cooldowns.json.bak");
                try {
                    Files.copy(playerCameraCooldownsFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    plugin.getLogger().warning("Failed to create backup: " + e.getMessage());
                }
            }

            // Write new file
            try (FileWriter writer = new FileWriter(playerCameraCooldownsFile, StandardCharsets.UTF_8)) {
                gson.toJson(cooldownsForSaving, writer);
                writer.flush();

                if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                    plugin.getLogger().info("Successfully saved camera cooldowns for " + cooldowns.size() + " players");
                }
            }

        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save player camera cooldowns to file: " + e.getMessage());
            e.printStackTrace();
        } catch (Exception e) {
            plugin.getLogger().severe("Unexpected error while saving player camera cooldowns: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Save data with automatic scheduling
     */
    public void scheduleAutoSave() {
        plugin.getServer().getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            try {
                saveAllData();
                if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                    plugin.getLogger().info("Auto-save completed");
                }
            } catch (Exception e) {
                plugin.getLogger().severe("Auto-save failed: " + e.getMessage());
                e.printStackTrace();
            }
        }, 20 * 60 * 5, 20 * 60 * 5); // Save every 5 minutes
    }

    /**
     * Export regions to a readable format
     */
    public void exportRegions(File exportFile) throws IOException {
        Map<String, Region> regions = plugin.getRegionManager().getRegionsForSaving();

        try (FileWriter writer = new FileWriter(exportFile, StandardCharsets.UTF_8)) {
            writer.write("# Sumireko Regions Export\n");
            writer.write("# Generated on: " + new java.util.Date() + "\n");
            writer.write("# Total regions: " + regions.size() + "\n\n");

            for (Region region : regions.values()) {
                writer.write("Region: " + region.getName() + "\n");
                writer.write("  World: " + region.getWorldName() + "\n");
                writer.write("  Position 1: " + region.getMinX() + ", " + region.getMinY() + ", " + region.getMinZ() + "\n");
                writer.write("  Position 2: " + region.getMaxX() + ", " + region.getMaxY() + ", " + region.getMaxZ() + "\n");
                writer.write("  Volume: " + region.getVolume() + " blocks\n");
                writer.write("  Created by: " + region.getCreatedBy() + "\n");
                writer.write("  Created at: " + new java.util.Date(region.getCreatedTime()) + "\n");
                writer.write("  Question: " + region.getQuestion() + "\n");
                writer.write("\n");
            }
        }

        plugin.getLogger().info("Regions exported to: " + exportFile.getAbsolutePath());
    }

    /**
     * Manually trigger save (for debugging)
     */
    public void forceSave() {
        plugin.getLogger().info("Force saving all data...");
        saveAllData();
        plugin.getLogger().info("Force save completed.");
    }
}