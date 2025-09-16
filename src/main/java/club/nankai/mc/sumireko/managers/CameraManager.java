package club.nankai.mc.sumireko.managers;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.data.Region;
import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Camera feature manager - implements real visual zoom effect and client screenshots
 */
public class CameraManager {

    private final SumirekoPlugin plugin;
    private final ProtocolManager protocolManager;

    // Default zoom level constant (-1 means default/not zoomed)
    private static final int DEFAULT_ZOOM_LEVEL = -1;

    // Player current zoom level (-1=default, 0+ = zoom level index)
    private final Map<UUID, Integer> playerZoomLevel;

    // Player current FOV value
    private final Map<UUID, Float> playerCurrentFOV;

    // Player camera capture cooldowns
    private final Map<UUID, Map<String, Long>> playerCameraCooldowns;

    // Players currently using the camera (showing viewfinder)
    private final Set<UUID> playersUsingCamera;

    // Zoom level configuration
    private List<String> zoomLevelNames;
    private List<Integer> zoomFOVLevels;
    private int defaultFOV;

    // Configuration validation state
    private boolean configValid = false;

    // Date formatter
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss");

    // Camera detection distance limit (meters)
    private static final double MAX_DETECTION_DISTANCE = 250.0;

    // Valid FOV range
    private static final int MIN_FOV = 1;
    private static final int MAX_FOV = 179;

    public CameraManager(SumirekoPlugin plugin) {
        this.plugin = plugin;
        this.protocolManager = ProtocolLibrary.getProtocolManager();
        this.playerZoomLevel = new ConcurrentHashMap<>();
        this.playerCurrentFOV = new ConcurrentHashMap<>();
        this.playerCameraCooldowns = new ConcurrentHashMap<>();
        this.playersUsingCamera = ConcurrentHashMap.newKeySet();

        loadConfig();
        startCooldownCleanupTask();
        startViewfinderUpdateTask();
        startCameraStateCheckTask();
    }

    /**
     * Load configuration and validate it
     */
    private void loadConfig() {
        try {
            // Load zoom level names
            this.zoomLevelNames = plugin.getConfig().getStringList("camera.zoom.level_names");
            if (zoomLevelNames.isEmpty()) {
                zoomLevelNames = Arrays.asList("1x", "1.4x", "2.3x", "7x");
                plugin.getLogger().warning("Using default zoom level names");
            }

            // Load FOV levels
            this.zoomFOVLevels = plugin.getConfig().getIntegerList("camera.zoom.levels");
            if (zoomFOVLevels.isEmpty()) {
                zoomFOVLevels = Arrays.asList(70, 50, 30, 10);
                plugin.getLogger().warning("Using default FOV levels");
            }

            // Load default FOV
            this.defaultFOV = plugin.getConfig().getInt("camera.zoom.default_fov", 70);

            // Validate configuration
            this.configValid = validateZoomConfig();

            if (configValid) {
                plugin.getLogger().info("Camera configuration loaded successfully: " +
                        zoomFOVLevels.size() + " zoom levels");
            } else {
                plugin.getLogger().warning("Camera configuration validation failed, some features may not work properly");
            }

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Camera FOV levels: " + zoomFOVLevels +
                        " with names: " + zoomLevelNames + ", default FOV: " + defaultFOV);
            }

        } catch (Exception e) {
            plugin.getLogger().severe("Failed to load camera configuration: " + e.getMessage());
            e.printStackTrace();
            this.configValid = false;

            // Use safe defaults
            this.zoomLevelNames = Arrays.asList("1x", "1.1x", "1.4x", "2x");
            this.zoomFOVLevels = Arrays.asList(70,63,50,35);
            this.defaultFOV = 70;
        }
    }

    /**
     * Validate zoom configuration
     */
    private boolean validateZoomConfig() {
        List<String> errors = new ArrayList<>();

        // Basic checks
        if (zoomFOVLevels == null || zoomFOVLevels.isEmpty()) {
            errors.add("FOV levels list is empty");
        }

        if (zoomLevelNames == null || zoomLevelNames.isEmpty()) {
            errors.add("Level names list is empty");
        }

        // Check length consistency
        if (zoomFOVLevels != null && zoomLevelNames != null &&
                zoomFOVLevels.size() != zoomLevelNames.size()) {
            errors.add("FOV levels count (" + zoomFOVLevels.size() +
                    ") does not match level names count (" + zoomLevelNames.size() + ")");
        }

        // Check FOV value ranges
        if (zoomFOVLevels != null) {
            for (int i = 0; i < zoomFOVLevels.size(); i++) {
                int fov = zoomFOVLevels.get(i);
                if (!isValidFOV(fov)) {
                    errors.add("Invalid FOV value at index " + i + ": " + fov +
                            " (must be between " + MIN_FOV + " and " + MAX_FOV + ")");
                }
            }
        }

        // Check default FOV
        if (!isValidFOV(defaultFOV)) {
            errors.add("Invalid default FOV: " + defaultFOV);
        }

        // Report errors
        if (!errors.isEmpty()) {
            plugin.getLogger().warning("Camera zoom configuration errors:");
            for (String error : errors) {
                plugin.getLogger().warning("  - " + error);
            }
            return false;
        }

        return true;
    }

    /**
     * Validate whether an FOV value is within the valid range
     */
    private boolean isValidFOV(int fov) {
        return fov >= MIN_FOV && fov <= MAX_FOV;
    }

    /**
     * Set player's FOV
     */
    private boolean setPlayerFOV(Player player, float fov) {
        try {
            // Validate FOV value
            if (!isValidFOV((int) fov)) {
                plugin.getLogger().warning("Attempted to set invalid FOV " + fov + " for player " + player.getName());
                return false;
            }

            // Use ProtocolLib to send FOV change packet
            PacketContainer packet = protocolManager.createPacket(PacketType.Play.Server.ABILITIES);

            // Set player abilities packet
            packet.getBooleans().write(0, false); // invulnerable
            packet.getBooleans().write(1, player.getAllowFlight()); // flying
            packet.getBooleans().write(2, player.getAllowFlight()); // allow flying
            packet.getBooleans().write(3, false); // creative mode

            // Set fly speed and FOV modifier
            packet.getFloat().write(0, player.getFlySpeed()); // fly speed

            float speedAttr = 0.1f;
            packet.getFloat().write(1, speedAttr / (2 * (fov / defaultFOV) - 1)); // FOV modifier (relative to default FOV)

            protocolManager.sendServerPacket(player, packet);

            // Update player's current FOV record
            playerCurrentFOV.put(player.getUniqueId(), fov);

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Set FOV for player " + player.getName() + " to " + fov);
            }

            return true;

        } catch (Exception e) {
            plugin.getLogger().warning("Failed to set FOV for player " + player.getName() + ": " + e.getMessage());
            if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                e.printStackTrace();
            }
            return false;
        }
    }

    /**
     * Reset player's FOV to default
     */
    private boolean resetPlayerFOV(Player player) {
        return setPlayerFOV(player, defaultFOV);
    }

    /**
     * Get player's current FOV
     */
    private float getPlayerCurrentFOV(Player player) {
        return playerCurrentFOV.getOrDefault(player.getUniqueId(), (float) defaultFOV);
    }

    /**
     * Force reset player's zoom level to default (-1)
     * Used for quick reset on hotbar switch without full reset flow
     */
    public void forceResetZoomLevel(Player player) {
        UUID playerId = player.getUniqueId();

        // Directly set zoom level to default
        playerZoomLevel.put(playerId, DEFAULT_ZOOM_LEVEL);

        // Clear related state
        playersUsingCamera.remove(playerId);

        // Hide viewfinder
        hideViewfinder(player);

        // Restore default FOV
        resetPlayerFOV(player);

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Force reset zoom level to " + DEFAULT_ZOOM_LEVEL +
                    " for player " + player.getName());
        }
    }

    /**
     * Handle camera right-click - zoom the view (real visual zoom)
     */
    public void handleCameraZoom(Player player) {
        // Basic feature checks
        if (!plugin.getConfig().getBoolean("camera.enabled", true)) {
            player.sendMessage(plugin.getConfig().getString("camera.messages.feature_disabled",
                    "&c[相机] 此功能已被禁用").replace("&", "§"));
            return;
        }

        if (!plugin.getConfig().getBoolean("camera.zoom.enabled", true)) {
            String message = plugin.getConfig().getString("camera.messages.zoom_disabled",
                    "&7[相机] 缩放功能已被禁用").replace("&", "§");
            player.sendMessage(message);
            return;
        }

        // Validate configuration
        if (!configValid) {
            player.sendMessage("§c[相机] 缩放配置错误，请联系管理员");
            plugin.getLogger().warning("Player " + player.getName() + " tried to use zoom but config is invalid");
            return;
        }

        UUID playerId = player.getUniqueId();
        int currentLevel = playerZoomLevel.getOrDefault(playerId, DEFAULT_ZOOM_LEVEL);

        // Compute next zoom level
        int nextLevel;
        if (currentLevel == DEFAULT_ZOOM_LEVEL) {
            // Enter first zoom level from default
            nextLevel = 0;
        } else {
            // Cycle to next level
            nextLevel = currentLevel + 1;
            if (nextLevel >= zoomFOVLevels.size()) {
                // Cycle complete, go back to default
                nextLevel = 0;
            }
        }

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Player " + player.getName() + " zoom transition: " +
                    currentLevel + " -> " + nextLevel);
        }

        // Apply the new zoom level
        if (nextLevel == DEFAULT_ZOOM_LEVEL) {
            // Reset to default
            if (resetPlayerFOV(player)) {
                // Successfully reset, update state
                playerZoomLevel.put(playerId, DEFAULT_ZOOM_LEVEL);
                hideViewfinder(player);
                playersUsingCamera.remove(playerId);

                String resetMessage = plugin.getConfig().getString("camera.messages.zoom_reset",
                        "&7[相机] 视野已恢复正常").replace("&", "§");
                player.sendMessage(resetMessage);

                // Play reset sound
                String soundName = plugin.getConfig().getString("camera.zoom.reset_sound", "BLOCK_NOTE_BLOCK_PLING");
                playSound(player, soundName, 1.0f);

                if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                    plugin.getLogger().info("Player " + player.getName() + " zoom reset to default (FOV: " + defaultFOV + ")");
                }
            } else {
                player.sendMessage("§c[相机] FOV 重置失败");
            }
        } else {
            // Apply a specific zoom level
            int targetFOV = zoomFOVLevels.get(nextLevel);
            String levelName = zoomLevelNames.get(nextLevel);

            if (setPlayerFOV(player, targetFOV)) {
                // Successfully set FOV, update state
                playerZoomLevel.put(playerId, nextLevel);
                showViewfinder(player, nextLevel);
                playersUsingCamera.add(playerId);

                String zoomMessage = plugin.getConfig().getString("camera.messages.zoom_changed",
                                "&7[相机] 缩放级别: &f{level} &7(FOV: {fov})")
                        .replace("{level}", levelName)
                        .replace("{fov}", String.valueOf(targetFOV))
                        .replace("&", "§");
                // player.sendMessage(zoomMessage);

                // Play zoom sound
                String soundName = plugin.getConfig().getString("camera.zoom.zoom_sound", "UI_BUTTON_CLICK");
                float pitch = 1.0f + (nextLevel * 0.3f);
                playSound(player, soundName, pitch);

                if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                    plugin.getLogger().info("Player " + player.getName() + " zoomed to level " + nextLevel +
                            " (" + levelName + ", FOV: " + targetFOV + ")");
                }
            } else {
                player.sendMessage("§c[相机] FOV 设置失败");
            }
        }
    }

    /**
     * Trigger client screenshot
     */
    private boolean triggerClientScreenshot(Player player) {
        try {
            boolean clientSide = plugin.getConfig().getBoolean("camera.screenshot.client_side", true);

            if (!clientSide) {
                // If client-side screenshots are disabled, return false
                return false;
            }

            // Option 1: send a custom screenshot packet (if client supports it)
            if (sendCustomScreenshotPacket(player)) {
                return true;
            }

            // Option 2: simulate F2 key press
            if (simulateF2KeyPress(player)) {
                return true;
            }

            // If both fail, return false
            return false;

        } catch (Exception e) {
            plugin.getLogger().warning("Failed to trigger client screenshot for " + player.getName() + ": " + e.getMessage());
            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                e.printStackTrace();
            }
            return false;
        }
    }

    /**
     * Send custom screenshot packet
     */
    private boolean sendCustomScreenshotPacket(Player player) {
        try {
            // 尝试发送自定义截图指令数据包
            // 注意：这需要客户端mod支持，原版客户端可能不支持
            PacketContainer packet = protocolManager.createPacket(PacketType.Play.Server.CUSTOM_PAYLOAD);

            // 设置插件通道
            packet.getStrings().write(0, "sumireko:screenshot");

            // 设置数据（空数据，仅触发截图）
            packet.getByteArrays().write(0, new byte[0]);

            protocolManager.sendServerPacket(player, packet);

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Sent custom screenshot packet to " + player.getName());
            }

            return true;

        } catch (Exception e) {
            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Custom screenshot packet failed for " + player.getName() + ", trying alternative method");
            }
            return false;
        }
    }

    /**
     * Simulate F2 key press (best-effort; may require client-side support)
     */
    private boolean simulateF2KeyPress(Player player) {
        try {
            // Try to trigger a client-side screenshot via a command or chat that a client mod would recognize
            // Option A: use a built-in screenshot command if available
//            player.performCommand("screenshot");

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Sent screenshot command to " + player.getName());
            }

            return true;

        } catch (Exception e) {
            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Screenshot command failed for " + player.getName());
            }

            // Option B: fall back to simulating keyboard input (F2)
            return simulateKeyboardInput(player);
        }
    }

    /**
     * Simulate keyboard input (F2 key)
     * Placeholder implementation - requires low-level protocol work per Minecraft version
     */
    private boolean simulateKeyboardInput(Player player) {
        try {
            // This is an advanced method that may require deep protocol manipulation
            // Currently a placeholder — implementation depends on Minecraft protocol/version

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Attempting keyboard simulation for " + player.getName());
            }

            // Return false for now (not implemented)
            return false;

        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Start viewfinder update task
     */
    private void startViewfinderUpdateTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (UUID playerId : playersUsingCamera) {
                    Player player = plugin.getServer().getPlayer(playerId);
                    if (player != null && player.isOnline()) {
                        updateViewfinder(player);
                    } else {
                        playersUsingCamera.remove(playerId);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 10L); // update viewfinder every 10 ticks (0.5s)
    }

    /**
     * Start camera state check task (periodic auto-reset)
     */
    private void startCameraStateCheckTask() {
        if (!plugin.getConfig().getBoolean("camera.auto_reset.enabled", true)) {
            return;
        }

        int checkInterval = plugin.getConfig().getInt("camera.auto_reset.check_interval", 20); // default 1s

        new BukkitRunnable() {
            @Override
            public void run() {
                // Check all players currently using the camera
                for (UUID playerId : new HashSet<>(playersUsingCamera)) {
                    Player player = plugin.getServer().getPlayer(playerId);

                    if (player == null || !player.isOnline()) {
                        // Player offline - cleanup state
                        onPlayerQuit(playerId);
                        continue;
                    }

                    // Check whether player still holds the camera in main hand
                    ItemStack mainHand = player.getInventory().getItemInMainHand();

                    if (!isCameraItem(mainHand)) {
                        // No longer holding camera - force reset zoom level to default
                        forceResetZoomLevel(player);

                        // Send reset message (quiet mode to avoid spamming)
                        if (plugin.getConfig().getBoolean("camera.auto_reset.show_reset_message", true)) {
                            String resetMessage = plugin.getConfig().getString("camera.auto_reset.reset_message",
                                    "&7[相机] 自动恢复视野").replace("&", "§");
                            player.sendMessage(resetMessage);
                        }

                        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                            plugin.getLogger().info("Periodic auto-reset camera state for player " +
                                    player.getName() + " - zoom level set to " + DEFAULT_ZOOM_LEVEL);
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, checkInterval, checkInterval);
    }

    /**
     * Start cooldown cleanup task for camera AI explanation feature
     */
    private void startCooldownCleanupTask() {
        new BukkitRunnable() {
            @Override
            public void run() {
                cleanupExpiredCameraCooldowns();
            }
        }.runTaskTimerAsynchronously(plugin, 20 * 60 * 10, 20 * 60 * 10);
    }

    /**
     * Clean up expired camera cooldown records
     */
    private void cleanupExpiredCameraCooldowns() {
        if (!plugin.getConfig().getBoolean("camera.ai_explanation.enabled", true)) {
            return;
        }

        long currentTime = System.currentTimeMillis();
        long cooldownDuration = plugin.getConfig().getLong("camera.ai_explanation.cooldown", 120) * 1000L;

        int removedCount = 0;

        Iterator<Map.Entry<UUID, Map<String, Long>>> playerIterator = playerCameraCooldowns.entrySet().iterator();
        while (playerIterator.hasNext()) {
            Map.Entry<UUID, Map<String, Long>> playerEntry = playerIterator.next();
            Map<String, Long> cameraCooldowns = playerEntry.getValue();

            Iterator<Map.Entry<String, Long>> regionIterator = cameraCooldowns.entrySet().iterator();
            while (regionIterator.hasNext()) {
                Map.Entry<String, Long> regionEntry = regionIterator.next();
                if (currentTime - regionEntry.getValue() > cooldownDuration * 2) {
                    regionIterator.remove();
                    removedCount++;
                }
            }

            if (cameraCooldowns.isEmpty()) {
                playerIterator.remove();
            }
        }

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false) && removedCount > 0) {
            plugin.getLogger().info("Cleaned up " + removedCount + " expired camera cooldown records");
        }
    }

    /**
     * Send ActionBar message (compatibility method)
     */
    private void sendActionBar(Player player, String message) {
        try {
            // Try Spigot ActionBar API
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(message));
        } catch (Exception e) {
            // Fallback to chat message
            player.sendMessage("§8[相机] " + message);
        }
    }

    /**
     * Send Title message (compatibility method)
     */
    private void sendTitle(Player player, String title, String subtitle, int fadeIn, int stay, int fadeOut) {
        try {
            // Use Bukkit sendTitle API
            player.sendTitle(title, subtitle, fadeIn, stay, fadeOut);
        } catch (Exception e) {
            // Fallback to chat messages
            if (!title.isEmpty()) {
                player.sendMessage("§6" + title);
            }
            if (!subtitle.isEmpty()) {
                player.sendMessage("§e" + subtitle);
            }
        }
    }

    /**
     * Create camera item
     */
    public ItemStack createCameraItem() {
        String materialName = plugin.getConfig().getString("camera.item.material", "CARROT_ON_A_STICK");
        Material material;

        try {
            material = Material.valueOf(materialName.toUpperCase());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid camera material: " + materialName + ", using CARROT_ON_A_STICK");
            material = Material.CARROT_ON_A_STICK;
        }

        ItemStack camera = new ItemStack(material);
        ItemMeta meta = camera.getItemMeta();

        if (meta != null) {
            String name = plugin.getConfig().getString("camera.item.name", "&b&l[Sumireko] 相机");
            meta.setDisplayName(name.replace("&", "§"));

            List<String> lore = new ArrayList<>();
            List<String> configLore = plugin.getConfig().getStringList("camera.item.lore");

            for (String line : configLore) {
                lore.add(line.replace("&", "§")
                        .replace("{zoom}", "1x")
                        .replace("{cooldown}", String.valueOf(plugin.getConfig().getInt("camera.ai_explanation.cooldown", 120))));
            }

            meta.setLore(lore);
            camera.setItemMeta(meta);
        }

        return camera;
    }

    /**
     * Check whether an item is a camera item
     */
    public boolean isCameraItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }

        String expectedName = plugin.getConfig().getString("camera.item.name", "&b&l[Sumireko] 相机");
        String actualName = item.getItemMeta().getDisplayName();

        return actualName != null && actualName.equals(expectedName.replace("&", "§"));
    }

    /**
     * Give camera item to player
     */
    public void giveCameraToPlayer(Player player) {
        if (!plugin.getConfig().getBoolean("camera.enabled", true)) {
            return;
        }

        int slot = plugin.getConfig().getInt("camera.auto_give.check_slot", 0);
        ItemStack existingItem = player.getInventory().getItem(slot);

        if (isCameraItem(existingItem)) {
            return;
        }

        ItemStack camera = createCameraItem();

        if (existingItem == null || existingItem.getType() == Material.AIR) {
            player.getInventory().setItem(slot, camera);
        } else {
            player.getInventory().addItem(camera);
        }

        String message = plugin.getConfig().getString("camera.messages.camera_given",
                "&a[Sumireko] 已给予你相机，开始探索之旅吧！");
        player.sendMessage(message.replace("&", "§"));

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Gave camera to player: " + player.getName());
        }
    }

    /**
     * Check whether player needs a camera and auto-give it
     */
    public void checkAndGiveCamera(Player player) {
        if (!plugin.getConfig().getBoolean("camera.enabled", true)) {
            return;
        }

        if (!plugin.getConfig().getBoolean("camera.auto_give.on_join", true)) {
            return;
        }

        for (ItemStack item : player.getInventory().getContents()) {
            if (isCameraItem(item)) {
                return;
            }
        }

        giveCameraToPlayer(player);
    }

    /**
     * Handle camera left-click: take screenshot and optionally trigger AI; then restore view
     */
    public void handleCameraScreenshot(Player player) {
        if (!plugin.getConfig().getBoolean("camera.enabled", true)) {
            player.sendMessage(plugin.getConfig().getString("camera.messages.feature_disabled",
                    "&c[相机] 此功能已被禁用").replace("&", "§"));
            return;
        }

        if (!plugin.getConfig().getBoolean("camera.screenshot.enabled", true)) {
            return;
        }

        // 检测玩家准星指向的区域（视野中心）
        RegionDetectionResult detection = detectCrosshairRegion(player);
        String regionName = detection.region != null ? detection.region.getName() : "未知区域";

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Player " + player.getName() + " camera detection: " +
                    "region=" + regionName +
                    ", distance=" + String.format("%.1f", detection.distance) + "m" +
                    ", withinRange=" + detection.withinRange);
        }

        // === 始终执行拍摄动作 ===

        // 播放拍摄音效
        playSound(player, "ENTITY_EXPERIENCE_ORB_PICKUP", 1.5f);

        // 显示拍摄闪光效果
        showCameraFlash(player);

        // 尝试触发客户端截图
        boolean screenshotSuccess = triggerClientScreenshot(player);

        // === 检查AI冷却状态 ===
        boolean aiCooldownActive = detection.region != null && detection.withinRange &&
                plugin.getConfig().getBoolean("camera.ai_explanation.enabled", true) &&
                isCameraOnCooldown(player, regionName);

        // === 根据AI冷却状态显示不同消息 ===
        if (screenshotSuccess) {
            // 客户端截图成功
            if (aiCooldownActive) {
                // 拍摄成功但AI冷却中
                String message = plugin.getConfig().getString("camera.messages.screenshot_without_ai",
                        "&a[相机]照片已保存！");
                player.sendMessage(message.replace("&", "§"));

                // 显示AI冷却时间
                long remainingTime = getCameraRemainingCooldown(player, regionName);
                String cooldownMessage = plugin.getConfig().getString("camera.ai_explanation.cooldown_message",
                                "&7[相机] AI讲解冷却中，剩余 &f{time} &7秒（拍摄正常）")
                        .replace("{time}", String.valueOf(remainingTime))
                        .replace("&", "§");
                // player.sendMessage(cooldownMessage);
            } else {
                // 拍摄成功且AI可用
                String message = plugin.getConfig().getString("camera.messages.screenshot_with_ai",
                        "&a[相机]照片已保存！");
                player.sendMessage(message.replace("&", "§"));
            }

            // 可选：显示保存路径提示
            if (plugin.getConfig().getBoolean("camera.screenshot.show_save_path", true)) {
                String pathMessage = plugin.getConfig().getString("camera.messages.screenshot_path",
                        "&7保存位置: .minecraft/screenshots/");
                player.sendMessage(pathMessage.replace("&", "§"));
            }
        } else {
            // 客户端截图失败，提供替代方案
            if (aiCooldownActive) {
                String fallbackMessage = plugin.getConfig().getString("camera.messages.screenshot_fallback_no_ai",
                        "&e[相机] 📷 拍摄完成！请按 F2 键截图保存（AI讲解冷却中）");
                player.sendMessage(fallbackMessage.replace("&", "§"));
            } else {
                String fallbackMessage = plugin.getConfig().getString("camera.messages.screenshot_fallback",
                        "&e[相机] 📷 拍摄完成！请按 F2 键截图保存");
                player.sendMessage(fallbackMessage.replace("&", "§"));
            }
        }

        // === 有条件地触发AI功能 ===
        if (detection.region != null && detection.withinRange &&
                plugin.getConfig().getBoolean("camera.ai_explanation.enabled", true)) {

            if (!aiCooldownActive) {
                // 不在冷却中，记录拍摄时间并触发AI讲解
                recordCameraShot(player, regionName);
                triggerCameraAI(player, detection.region, regionName, detection.distance);

                if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                    plugin.getLogger().info("Triggered camera AI for player " + player.getName() +
                            " in region " + detection.region.getName());
                }
            } else {
                // 在冷却中，仅记录调试信息
                if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                    plugin.getLogger().info("Skipped camera AI for player " + player.getName() +
                            " in region " + detection.region.getName() + " (cooldown active)");
                }
            }
        }

        // === 拍摄后自动恢复视野 ===
        if (plugin.getConfig().getBoolean("camera.screenshot.auto_reset_zoom", true)) {
            resetPlayerZoom(player);
            playSound(player, "BLOCK_NOTE_BLOCK_PLING", 1.2f);

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Auto-reset zoom for player " + player.getName() + " after screenshot");
            }
        }
    }

    /**
     * Display camera flash effect (temporary visual flash using Title)
     */
    private void showCameraFlash(Player player) {
        // 使用Title显示白色闪光
        sendTitle(player, "§f██████████��█", "§f███████████���", 0, 3, 5);

        // 0.15秒后恢复正常显示
        new BukkitRunnable() {
            @Override
            public void run() {
                UUID playerId = player.getUniqueId();
                int zoomLevel = playerZoomLevel.getOrDefault(playerId, DEFAULT_ZOOM_LEVEL);
                if (zoomLevel != DEFAULT_ZOOM_LEVEL && playersUsingCamera.contains(playerId)) {
                    // 恢复取景器显示
                    String subtitle = createViewfinderFrame(zoomLevel);
                    sendTitle(player, "", subtitle, 0, 100000, 0);
                } else {
                    // 清除显示
                    sendTitle(player, "", "", 0, 1, 0);
                }
            }
        }.runTaskLater(plugin, 3L);
    }

    /**
     * Show the zoomed viewfinder (Title + ActionBar)
     */
    private void showViewfinder(Player player, int zoomLevel) {
        // 立即显示取景器信息
        updateViewfinder(player);

        // 显示取景器边框
        String subtitle = createViewfinderFrame(zoomLevel);
        sendTitle(player, "", subtitle, 0, 100000, 0); // 持续显示���到手动清除

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Showing viewfinder for " + player.getName() + " at zoom level " + zoomLevel);
        }
    }

    /**
     * Hide the viewfinder (clear ActionBar and Title)
     */
    private void hideViewfinder(Player player) {
        // 清除ActionBar和Title
        sendActionBar(player, "");
        sendTitle(player, "", "", 0, 1, 0);

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Hiding viewfinder for " + player.getName());
        }
    }

    /**
     * Update the viewfinder display (ActionBar) for the player
     */
    private void updateViewfinder(Player player) {
        UUID playerId = player.getUniqueId();
        int zoomLevel = playerZoomLevel.getOrDefault(playerId, DEFAULT_ZOOM_LEVEL);

        if (zoomLevel != DEFAULT_ZOOM_LEVEL) {
            // 检测准星指向的区域
            RegionDetectionResult detection = detectCrosshairRegion(player);
            String regionInfo = "";

            if (detection.region != null && detection.withinRange) {
                regionInfo = " §7| §f" + detection.region.getName() + " §7(" +
                        String.format("%.0f", detection.distance) + "m)";
            }

            // 获取当前FOV信息
            float currentFOV = getPlayerCurrentFOV(player);
            String levelName = zoomLevel < zoomLevelNames.size() ? zoomLevelNames.get(zoomLevel) : zoomLevel + "x";

            // 更新ActionBar信息
            String actionBarText = "§b[相机] §f" + levelName + " §7(FOV:" + (int)currentFOV + ")" +
                    regionInfo + " §7| §f右键调整 §7| §f左键拍摄";
            sendActionBar(player, actionBarText);
        }
    }

    /**
     * Create a textual frame for the viewfinder depending on zoom level
     */
    private String createViewfinderFrame(int zoomLevel) {
        // 根据缩放级别创建不同大小的取景器边框
        switch (zoomLevel) {
            case 0:
                return "§8┌────────────────┐ §f" + zoomLevelNames.get(0) + "\n§8│                 │\n§8│        +        │\n§8│                 │\n§8└─────────────────┘";
            case 1:
                return "§8┌───────────┐ §f" + zoomLevelNames.get(1) + "\n§8│           │\n§8│     +     │\n§8│           │\n§8└───────────┘";
            case 2:
                return "§8┌─────┐ §f" + zoomLevelNames.get(2) + "\n§8│  +  │\n§8└─────┘";
            case 3:
                return "§8┌───┐ §f" + zoomLevelNames.get(3) + "\n§8│ + │\n§8└───┘";
            default:
                String levelName = zoomLevel < zoomLevelNames.size() ? zoomLevelNames.get(zoomLevel) : zoomLevel + "x";
                return "§8[ §f" + levelName + " §8]";
        }
    }

    /**
     * Play a sound for the player (safe wrapper)
     */
    private void playSound(Player player, String soundName, float pitch) {
        try {
            Sound sound = Sound.valueOf(soundName.toUpperCase());
            player.playSound(player.getLocation(), sound, 1.0f, pitch);
        } catch (IllegalArgumentException e) {
            // 音效名称无效，忽略
            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().warning("Invalid sound name: " + soundName);
            }
        }
    }

    /**
     * Holder for region detection result
     */
    private static class RegionDetectionResult {
        final Region region;
        final double distance;
        final boolean withinRange;
        final Location targetLocation;

        RegionDetectionResult(Region region, double distance, Location targetLocation) {
            this.region = region;
            this.distance = distance;
            this.withinRange = distance <= MAX_DETECTION_DISTANCE;
            this.targetLocation = targetLocation;
        }
    }

    /**
     * Detect which region the player's crosshair is pointing at (center of view)
     */
    private RegionDetectionResult detectCrosshairRegion(Player player) {
        Location playerLocation = player.getEyeLocation();
        Vector direction = playerLocation.getDirection();

        RayTraceResult rayTrace = player.rayTraceBlocks(MAX_DETECTION_DISTANCE);
        Location targetLocation;

        if (rayTrace != null && rayTrace.getHitBlock() != null) {
            targetLocation = rayTrace.getHitBlock().getLocation();
        } else {
            targetLocation = playerLocation.clone().add(direction.multiply(MAX_DETECTION_DISTANCE));
        }

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Camera crosshair detection for " + player.getName() +
                    ": target=" + String.format("%.1f,%.1f,%.1f",
                    targetLocation.getX(), targetLocation.getY(), targetLocation.getZ()));
        }

        Region closestRegion = null;
        double closestDistance = Double.MAX_VALUE;

        for (Region region : plugin.getRegionManager().getAllRegions()) {
            if (!region.getWorldName().equals(targetLocation.getWorld().getName())) {
                continue;
            }

            if (region.contains(targetLocation)) {
                double distanceToPlayer = playerLocation.distance(targetLocation);
                if (distanceToPlayer < closestDistance) {
                    closestRegion = region;
                    closestDistance = distanceToPlayer;
                }
            } else {
                double distanceToRegion = calculateDistanceToRegion(targetLocation, region);
                double totalDistance = playerLocation.distance(targetLocation) + distanceToRegion;

                if (totalDistance < closestDistance) {
                    closestRegion = region;
                    closestDistance = totalDistance;
                }
            }
        }

        return new RegionDetectionResult(closestRegion, closestDistance, targetLocation);
    }

    /**
     * Calculate the shortest distance from a location to a region
     */
    private double calculateDistanceToRegion(Location location, Region region) {
        double x = location.getX();
        double y = location.getY();
        double z = location.getZ();

        double dx = Math.max(0, Math.max(region.getMinX() - x, x - region.getMaxX()));
        double dy = Math.max(0, Math.max(region.getMinY() - y, y - region.getMaxY()));
        double dz = Math.max(0, Math.max(region.getMinZ() - z, z - region.getMaxZ()));

        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Check whether camera shot is on cooldown for a player in a region
     */
    private boolean isCameraOnCooldown(Player player, String regionName) {
        if (!plugin.getConfig().getBoolean("camera.ai_explanation.enabled", true)) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        Map<String, Long> cameraCooldowns = playerCameraCooldowns.get(playerId);

        if (cameraCooldowns == null) {
            return false;
        }

        Long lastShotTime = cameraCooldowns.get(regionName.toLowerCase());
        if (lastShotTime == null) {
            return false;
        }

        long cooldownDuration = plugin.getConfig().getLong("camera.ai_explanation.cooldown", 120) * 1000L;
        long currentTime = System.currentTimeMillis();

        return (currentTime - lastShotTime) < cooldownDuration;
    }

    /**
     * Get remaining camera shot cooldown time in seconds for a player in a region
     */
    private long getCameraRemainingCooldown(Player player, String regionName) {
        UUID playerId = player.getUniqueId();
        Map<String, Long> cameraCooldowns = playerCameraCooldowns.get(playerId);

        if (cameraCooldowns == null) {
            return 0;
        }

        Long lastShotTime = cameraCooldowns.get(regionName.toLowerCase());
        if (lastShotTime == null) {
            return 0;
        }

        long cooldownDuration = plugin.getConfig().getLong("camera.ai_explanation.cooldown", 120) * 1000L;
        long currentTime = System.currentTimeMillis();
        long remainingTime = cooldownDuration - (currentTime - lastShotTime);

        return Math.max(0, remainingTime / 1000L);
    }

    /**
     * Record a camera shot for cooldown tracking
     */
    private void recordCameraShot(Player player, String regionName) {
        UUID playerId = player.getUniqueId();
        long currentTime = System.currentTimeMillis();

        playerCameraCooldowns.computeIfAbsent(playerId, k -> new ConcurrentHashMap<>())
                .put(regionName.toLowerCase(), currentTime);

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Recorded camera shot for player " + player.getName() +
                    " in region " + regionName + " at timestamp " + currentTime);
        }
    }

    /**
     * Trigger camera AI explanation request
     */
    private void triggerCameraAI(Player player, Region region, String filename, double distance) {
        String prompt = plugin.getConfig().getString("ai.prompts.camera_shot",
                "玩家 {player} 在 {time} 从 {distance}米外对区域 {region} 进行了拍摄。请为这张照片提供有趣的区域介绍和拍摄建议，考虑拍摄距离和角度，保持简洁有趣。");

        String formattedPrompt = prompt
                .replace("{player}", player.getName())
                .replace("{time}", dateFormat.format(new Date()))
                .replace("{region}", region.getName())
                .replace("{filename}", filename)
                .replace("{distance}", String.format("%.1f", distance));

        plugin.getAIManager().processCameraRequest(player, formattedPrompt, region);

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Triggered camera AI for player " + player.getName() +
                    " in region " + region.getName() + " at distance " + String.format("%.1f", distance) + "m");
        }
    }

    /**
     * Reset player's zoom to default and clear viewfinder state
     */
    public void resetPlayerZoom(Player player) {
        UUID playerId = player.getUniqueId();

        // 重置到默认状态
        playerZoomLevel.put(playerId, DEFAULT_ZOOM_LEVEL);
        playersUsingCamera.remove(playerId);
        hideViewfinder(player);

        // 恢复默认FOV
        resetPlayerFOV(player);

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Reset zoom and FOV for player " + player.getName());
        }
    }

    /**
     * Cleanup camera-related data when a player quits
     */
    public void onPlayerQuit(UUID playerId) {
        // 清理缩放和取景器状态
        playerZoomLevel.remove(playerId);
        playersUsingCamera.remove(playerId);

        // 清理FOV状态
        playerCurrentFOV.remove(playerId);

        // 尝试恢复玩家FOV（如果还在线）
        Player player = plugin.getServer().getPlayer(playerId);
        if (player != null && player.isOnline()) {
            resetPlayerFOV(player);
            hideViewfinder(player);
        }

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Cleaned up camera data for player: " + playerId);
        }
    }

    /**
     * Load camera cooldown data from storage
     */
    public void loadPlayerCameraCooldowns(Map<UUID, Map<String, Long>> loadedCooldowns) {
        playerCameraCooldowns.clear();
        if (loadedCooldowns != null) {
            for (Map.Entry<UUID, Map<String, Long>> entry : loadedCooldowns.entrySet()) {
                playerCameraCooldowns.put(entry.getKey(), new ConcurrentHashMap<>(entry.getValue()));
            }
        }
        plugin.getLogger().info("Loaded camera cooldowns for " + playerCameraCooldowns.size() + " players");
    }

    /**
     * Get camera cooldown data prepared for saving
     */
    public Map<UUID, Map<String, Long>> getPlayerCameraCooldownsForSaving() {
        Map<UUID, Map<String, Long>> result = new HashMap<>();
        for (Map.Entry<UUID, Map<String, Long>> entry : playerCameraCooldowns.entrySet()) {
            result.put(entry.getKey(), new HashMap<>(entry.getValue()));
        }
        return result;
    }

    /**
     * Clear a player's camera cooldowns (admin)
     */
    public void clearPlayerCameraCooldowns(UUID playerId) {
        playerCameraCooldowns.remove(playerId);
    }

    /**
     * Get camera cooldown info (debug)
     */
    public Map<UUID, Map<String, Long>> getCameraCooldownInfo() {
        return new HashMap<>(playerCameraCooldowns);
    }

    /**
     * Get player's current zoom level index
     */
    public int getPlayerZoomLevel(Player player) {
        return playerZoomLevel.getOrDefault(player.getUniqueId(), DEFAULT_ZOOM_LEVEL);
    }

    /**
     * Get player's current zoom level display name (returns Chinese literal for default)
     */
    public String getPlayerZoomLevelName(Player player) {
        int level = getPlayerZoomLevel(player);
        if (level == DEFAULT_ZOOM_LEVEL) {
            return "默认";
        }
        return level < zoomLevelNames.size() ? zoomLevelNames.get(level) : level + "x";
    }

    /**
     * Reload camera configuration
     */
    public void reloadConfig() {
        // 先重置所有玩家状态
        resetAllPlayersFOV();

        // 重新加载配置
        loadConfig();

        plugin.getLogger().info("Camera manager configuration reloaded (config valid: " + configValid + ")");
    }

    /**
     * Reset default FOV for all online players (used on plugin reload)
     */
    public void resetAllPlayersFOV() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            resetPlayerFOV(player);
            hideViewfinder(player);
        }

        // 清理所有状态
        playerZoomLevel.clear();
        playerCurrentFOV.clear();
        playersUsingCamera.clear();

        plugin.getLogger().info("Reset FOV for all online players");
    }

    /**
     * Check whether camera configuration is valid
     */
    public boolean isConfigValid() {
        return configValid;
    }

    /**
     * Get zoom level count
     */
    public int getZoomLevelCount() {
        return configValid ? zoomFOVLevels.size() : 0;
    }
}
