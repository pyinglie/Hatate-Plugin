package club.nankai.mc.sumireko.managers;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.data.Region;
import club.nankai.mc.sumireko.data.PlayerSelection;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages regions and player selections with persistent cooldown support
 */
public class RegionManager {

    private final SumirekoPlugin plugin;
    private final Map<String, Region> regions;
    private final Map<UUID, PlayerSelection> playerSelections;
    private final Map<UUID, String> playerLastRegion;

    // Player region entry cooldown records - supports persistent storage
    // Structure: player UUID -> (region name -> entry timestamp)
    private final Map<UUID, Map<String, Long>> playerRegionCooldowns;

    public RegionManager(SumirekoPlugin plugin) {
        this.plugin = plugin;
        this.regions = new ConcurrentHashMap<>();
        this.playerSelections = new ConcurrentHashMap<>();
        this.playerLastRegion = new ConcurrentHashMap<>();
        this.playerRegionCooldowns = new ConcurrentHashMap<>();

        // Start the periodic cooldown cleanup task
        startCooldownCleanupTask();
    }

    /**
     * Start a scheduled task to periodically clean up expired cooldown records
     */
    private void startCooldownCleanupTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                cleanupExpiredCooldowns();
            }
        }.runTaskTimerAsynchronously(plugin, 20 * 60 * 10, 20 * 60 * 10); // Clean up expired records every 10 minutes
    }

    /**
     * Remove expired cooldown records (only clears entries that are long expired)
     */
    private void cleanupExpiredCooldowns() {
        if (!plugin.getConfig().getBoolean("regions.enable_cooldown", true)) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        long cooldownDuration = plugin.getConfig().getLong("regions.enter_cooldown", 300) * 1000L;

        int removedCount = 0;

        Iterator<Map.Entry<UUID, Map<String, Long>>> playerIterator = playerRegionCooldowns.entrySet().iterator();
        while (playerIterator.hasNext()) {
            Map.Entry<UUID, Map<String, Long>> playerEntry = playerIterator.next();
            Map<String, Long> regionCooldowns = playerEntry.getValue();

            Iterator<Map.Entry<String, Long>> regionIterator = regionCooldowns.entrySet().iterator();
            while (regionIterator.hasNext()) {
                Map.Entry<String, Long> regionEntry = regionIterator.next();
                // Only remove records that have been expired for a grace period (e.g., 2x cooldown after expiration)
                if (currentTime - regionEntry.getValue() > cooldownDuration * 2) {
                    regionIterator.remove();
                    removedCount++;
                }
            }

            // If all region cooldowns for a player are expired, remove that player's record
            if (regionCooldowns.isEmpty()) {
                playerIterator.remove();
            }
        }

        if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false) && removedCount > 0) {
            plugin.getLogger().info("Cleaned up " + removedCount + " expired region cooldown records");
        }

        // After cleanup, save cooldown data asynchronously if any records were removed
        if (removedCount > 0) {
            savePlayerRegionCooldownsAsync();
        }
    }

    /**
     * Give selection tool to player
     */
    public void giveSelectionTool(Player player) {
        String toolMaterial = plugin.getConfig().getString("regions.selection_tool", "WOODEN_AXE");
        Material material;

        try {
            material = Material.valueOf(toolMaterial.toUpperCase());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid selection tool material: " + toolMaterial + ", using WOODEN_AXE");
            material = Material.WOODEN_AXE;
        }

        ItemStack tool = new ItemStack(material);
        ItemMeta meta = tool.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§b§l[Sumireko] 区域选择工具");
            meta.setLore(Arrays.asList(
                    "§7Left-click to set position 1",
                    "§7Right-click to set position 2",
                    "§7Use /airegion set <name> to create a region"
            ));
            tool.setItemMeta(meta);
        }

        player.getInventory().addItem(tool);

        String message = plugin.getConfig().getString("regions.messages.tool_given",
                "&a[Sumireko] 已给予你区域选择工具");
        player.sendMessage(message.replace("&", "§"));
    }

    /**
     * Set position 1 for player selection
     */
    public void setPosition1(Player player, Location location) {
        PlayerSelection selection = playerSelections.computeIfAbsent(player.getUniqueId(), k -> new PlayerSelection());
        selection.setPos1(location);

        String message = plugin.getConfig().getString("regions.messages.pos1_set",
                        "&a[Sumireko] 位置1已设置: &f{x}, {y}, {z}")
                .replace("{x}", String.valueOf(location.getBlockX()))
                .replace("{y}", String.valueOf(location.getBlockY()))
                .replace("{z}", String.valueOf(location.getBlockZ()))
                .replace("&", "§");

        player.sendMessage(message);

        if (plugin.getConfig().getBoolean("debug.enabled", false)) {
            plugin.getLogger().info("Player " + player.getName() + " set position 1: " +
                    location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ());
        }
    }

    /**
     * Set position 2 for player selection
     */
    public void setPosition2(Player player, Location location) {
        PlayerSelection selection = playerSelections.computeIfAbsent(player.getUniqueId(), k -> new PlayerSelection());
        selection.setPos2(location);

        String message = plugin.getConfig().getString("regions.messages.pos2_set",
                        "&a[Sumireko] 位置2已设置: &f{x}, {y}, {z}")
                .replace("{x}", String.valueOf(location.getBlockX()))
                .replace("{y}", String.valueOf(location.getBlockY()))
                .replace("{z}", String.valueOf(location.getBlockZ()))
                .replace("&", "§");

        player.sendMessage(message);

        if (plugin.getConfig().getBoolean("debug.enabled", false)) {
            plugin.getLogger().info("Player " + player.getName() + " set position 2: " +
                    location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ());
        }
    }

    /**
     * Create a new region
     */
    public boolean createRegion(Player player, String regionName) {
        // Check if region already exists
        if (regions.containsKey(regionName.toLowerCase())) {
            String message = plugin.getConfig().getString("regions.messages.region_exists",
                            "&c[Sumireko] 区域 &f{name} &c已存在")
                    .replace("{name}", regionName)
                    .replace("&", "§");
            player.sendMessage(message);
            return false;
        }

        // Check if player has complete selection
        PlayerSelection selection = playerSelections.get(player.getUniqueId());
        if (selection == null || !selection.isComplete()) {
            String message = plugin.getConfig().getString("regions.messages.selection_incomplete",
                            "&c[Sumireko] 请先选择两个位置点")
                    .replace("&", "§");
            player.sendMessage(message);
            return false;
        }

        // Check if selection is valid
        if (!selection.isValid()) {
            player.sendMessage("§c[Sumireko] 选择的两个位置必须在同一个世界中！");
            return false;
        }

        // Get default question
        String defaultQuestion = plugin.getConfig().getString("regions.default_question",
                "这是一个特殊区域，请为进入的玩家介绍这里的特色。");

        // Create region
        Region region = new Region(
                regionName,
                selection.getPos1().getWorld().getName(),
                selection.getPos1(),
                selection.getPos2(),
                defaultQuestion,
                player.getName()
        );

        regions.put(regionName.toLowerCase(), region);

        // Clear player's selection after creating the region
        playerSelections.remove(player.getUniqueId());

        String message = plugin.getConfig().getString("regions.messages.region_created",
                        "&a[Sumireko] 区域 &f{name} &a创建成功")
                .replace("{name}", regionName)
                .replace("&", "§");
        player.sendMessage(message);

        plugin.getLogger().info("Region '" + regionName + "' created by " + player.getName() +
                " with volume " + region.getVolume() + " blocks");

        // Save regions immediately
        saveRegionsAsync();

        return true;
    }

    /**
     * Bind question to a region
     */
    public boolean bindRegionQuestion(Player player, String regionName, String question) {
        Region region = regions.get(regionName.toLowerCase());
        if (region == null) {
            String message = plugin.getConfig().getString("regions.messages.region_not_found",
                            "&c[Sumireko] 区域 &f{name} &c不存在")
                    .replace("{name}", regionName)
                    .replace("&", "§");
            player.sendMessage(message);
            return false;
        }

        region.setQuestion(question);

        String message = plugin.getConfig().getString("regions.messages.region_bound",
                        "&a[Sumireko] 区域 &f{name} &a已绑定问题")
                .replace("{name}", regionName)
                .replace("&", "§");
        player.sendMessage(message);

        plugin.getLogger().info("Region '" + regionName + "' question updated by " + player.getName());

        // Save regions immediately
        saveRegionsAsync();

        return true;
    }

    /**
     * Remove a region
     */
    public boolean removeRegion(Player player, String regionName) {
        Region region = regions.remove(regionName.toLowerCase());
        if (region == null) {
            String message = plugin.getConfig().getString("regions.messages.region_not_found",
                            "&c[Sumireko] 区域 &f{name} &c不存在")
                    .replace("{name}", regionName)
                    .replace("&", "§");
            player.sendMessage(message);
            return false;
        }

        // Clear all cooldown records associated with this region
        clearRegionCooldowns(regionName);

        player.sendMessage("§a[Sumireko] 区域 §f" + regionName + " §a已删除");
        plugin.getLogger().info("Region '" + regionName + "' removed by " + player.getName());

        // Save regions and cooldowns immediately
        saveRegionsAsync();
        savePlayerRegionCooldownsAsync();

        return true;
    }

    /**
     * Save regions asynchronously
     */
    private void saveRegionsAsync() {
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    plugin.getDataManager().saveRegions();
                    if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                        plugin.getLogger().info("Regions saved successfully (async)");
                    }
                } catch (Exception e) {
                    plugin.getLogger().severe("Failed to save regions: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }.runTaskAsynchronously(plugin);
    }

    /**
     * Save player region cooldowns asynchronously
     */
    private void savePlayerRegionCooldownsAsync() {
        new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    plugin.getDataManager().savePlayerRegionCooldowns();
                    if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false)) {
                        plugin.getLogger().info("Player region cooldowns saved successfully (async)");
                    }
                } catch (Exception e) {
                    plugin.getLogger().severe("Failed to save player region cooldowns: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        }.runTaskAsynchronously(plugin);
    }

    /**
     * Get region at location
     */
    public Region getRegionAt(Location location) {
        for (Region region : regions.values()) {
            if (region.contains(location)) {
                return region;
            }
        }
        return null;
    }

    /**
     * Check if player entered a new region with cooldown support
     * Each player's cooldown is tracked independently; going offline does not pause cooldown time
     */
    public Region checkRegionChange(Player player, Location newLocation) {
        Region currentRegion = getRegionAt(newLocation);
        String lastRegionName = playerLastRegion.get(player.getUniqueId());
        UUID playerId = player.getUniqueId();

        // If player is in a region and it's different from last region
        if (currentRegion != null) {
            String currentRegionName = currentRegion.getName();

            if (!currentRegionName.equals(lastRegionName)) {
                playerLastRegion.put(playerId, currentRegionName);

                // Check whether the player is on cooldown for entering this region
                if (isPlayerRegionCooldownActive(player, currentRegionName)) {
                    // Player is still on cooldown for this region; do not trigger AI message
                    if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false)) {
                        plugin.getLogger().info("Player " + player.getName() + " entered region " +
                                currentRegionName + " but personal cooldown is active");
                    }

                    // Optional: send cooldown notification to player
                    if (plugin.getConfig().getBoolean("regions.show_cooldown_message", false)) {
                        long remainingTime = getPlayerRemainingCooldownTime(player, currentRegionName);
                        String cooldownMessage = plugin.getConfig().getString("regions.messages.region_cooldown_active",
                                        "&7[Sumireko] 区域 &f{name} &7进入冷却中，剩余 &f{time} &7秒")
                                .replace("{name}", currentRegionName)
                                .replace("{time}", String.valueOf(remainingTime))
                                .replace("&", "§");
                        player.sendMessage(cooldownMessage);
                    }

                    return null; // do not trigger AI message
                }

                // Record the time this player entered the region and trigger AI message
                recordPlayerRegionEnter(player, currentRegionName);
                return currentRegion;
            }
        } else {
            // Player left all regions
            if (lastRegionName != null) {
                playerLastRegion.remove(playerId);
            }
        }

        return null;
    }

    /**
     * Check whether a specific player's entry into a region is on cooldown
     */
    private boolean isPlayerRegionCooldownActive(Player player, String regionName) {
        if (!plugin.getConfig().getBoolean("regions.enable_cooldown", true)) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        Map<String, Long> regionCooldowns = playerRegionCooldowns.get(playerId);

        if (regionCooldowns == null) {
            return false;
        }

        Long lastEnterTime = regionCooldowns.get(regionName.toLowerCase());
        if (lastEnterTime == null) {
            return false;
        }

        long cooldownDuration = plugin.getConfig().getLong("regions.enter_cooldown", 300) * 1000L; // converted to milliseconds
        long currentTime = System.currentTimeMillis();

        boolean isActive = (currentTime - lastEnterTime) < cooldownDuration;

        if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false)) {
            plugin.getLogger().info("Cooldown check for player " + player.getName() +
                    " in region " + regionName + ": " +
                    "lastEnter=" + lastEnterTime +
                    ", current=" + currentTime +
                    ", duration=" + cooldownDuration +
                    ", active=" + isActive);
        }

        return isActive;
    }

    /**
     * Get remaining cooldown time for a player in a region (seconds)
     */
    private long getPlayerRemainingCooldownTime(Player player, String regionName) {
        UUID playerId = player.getUniqueId();
        Map<String, Long> regionCooldowns = playerRegionCooldowns.get(playerId);

        if (regionCooldowns == null) {
            return 0;
        }

        Long lastEnterTime = regionCooldowns.get(regionName.toLowerCase());
        if (lastEnterTime == null) {
            return 0;
        }

        long cooldownDuration = plugin.getConfig().getLong("regions.enter_cooldown", 300) * 1000L;
        long currentTime = System.currentTimeMillis();
        long remainingTime = cooldownDuration - (currentTime - lastEnterTime);

        return Math.max(0, remainingTime / 1000L); // converted to seconds
    }

    /**
     * Record the time a player entered a region
     */
    private void recordPlayerRegionEnter(Player player, String regionName) {
        if (!plugin.getConfig().getBoolean("regions.enable_cooldown", true)) {
            return;
        }

        UUID playerId = player.getUniqueId();
        long currentTime = System.currentTimeMillis();

        playerRegionCooldowns.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>())
                .put(regionName.toLowerCase(), currentTime);

        if (plugin.getConfig().getBoolean("debug.log_region_cooldowns", false)) {
            plugin.getLogger().info("Recorded region enter for player " + player.getName() +
                    " in region " + regionName + " at timestamp " + currentTime);
        }

        // Save cooldown data asynchronously
        savePlayerRegionCooldownsAsync();
    }

    /**
     * Clear a player's region cooldown records (admin command)
     */
    public void clearPlayerCooldowns(UUID playerId) {
        playerRegionCooldowns.remove(playerId);
        savePlayerRegionCooldownsAsync();
    }

    /**
     * Clear all cooldown records for a specific region (admin command)
     */
    public void clearRegionCooldowns(String regionName) {
        for (Map<String, Long> regionCooldowns : playerRegionCooldowns.values()) {
            regionCooldowns.remove(regionName.toLowerCase());
        }
        savePlayerRegionCooldownsAsync();
    }

    /**
     * Get cooldown state information (for debugging)
     */
    public Map<UUID, Map<String, Long>> getCooldownInfo() {
        return new HashMap<>(playerRegionCooldowns);
    }

    /**
     * Load player region cooldowns (called from DataManager)
     */
    public void loadPlayerRegionCooldowns(Map<UUID, Map<String, Long>> loadedCooldowns) {
        playerRegionCooldowns.clear();
        if (loadedCooldowns != null) {
            for (Map.Entry<UUID, Map<String, Long>> entry : loadedCooldowns.entrySet()) {
                playerRegionCooldowns.put(entry.getKey(), new ConcurrentHashMap<>(entry.getValue()));
            }
        }
        plugin.getLogger().info("Loaded region cooldowns for " + playerRegionCooldowns.size() + " players");
    }

    /**
     * Get player region cooldowns for saving (used by DataManager)
     */
    public Map<UUID, Map<String, Long>> getPlayerRegionCooldownsForSaving() {
        Map<UUID, Map<String, Long>> result = new HashMap<>();
        for (Map.Entry<UUID, Map<String, Long>> entry : playerRegionCooldowns.entrySet()) {
            result.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        return result;
    }

    /**
     * Get all regions
     */
    public Collection<Region> getAllRegions() {
        return new ArrayList<>(regions.values());
    }

    /**
     * Get region by name
     */
    public Region getRegion(String name) {
        return regions.get(name.toLowerCase());
    }

    /**
     * Get player selection
     */
    public PlayerSelection getPlayerSelection(UUID playerId) {
        return playerSelections.get(playerId);
    }

    /**
     * Clear player selection
     */
    public void clearPlayerSelection(UUID playerId) {
        playerSelections.remove(playerId);
    }

    /**
     * Load regions from data manager
     */
    public void loadRegions(Map<String, Region> loadedRegions) {
        regions.clear();
        if (loadedRegions != null) {
            regions.putAll(loadedRegions);
        }
        plugin.getLogger().info("Loaded " + regions.size() + " regions");
    }

    /**
     * Get regions for saving
     */
    public Map<String, Region> getRegionsForSaving() {
        return new HashMap<>(regions);
    }

    /**
     * Clear player data when they leave
     * Note: do not clear cooldown records so that cooldowns remain effective when the player next logs in (going offline does not pause cooldowns)
     */
    public void onPlayerQuit(UUID playerId) {
        playerSelections.remove(playerId);
        playerLastRegion.remove(playerId);
        // do not clear playerRegionCooldowns here; keep cooldowns persistent
    }

    /**
     * Save region data asynchronously
     */
    public void saveRegions() {
        saveRegionsAsync();
    }

    /**
     * Save cooldown data asynchronously
     */
    public void savePlayerRegionCooldowns() {
        savePlayerRegionCooldownsAsync();
    }
}
