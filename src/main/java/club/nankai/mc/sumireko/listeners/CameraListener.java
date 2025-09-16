package club.nankai.mc.sumireko.listeners;

import club.nankai.mc.sumireko.SumirekoPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Camera feature event listener
 */
public class CameraListener implements Listener {

    private final SumirekoPlugin plugin;

    // Default zoom level constant
    private static final int DEFAULT_ZOOM_LEVEL = -1;

    public CameraListener(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Handle player join event - check and give camera
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Delay check to ensure player is fully loaded
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.getCameraManager().checkAndGiveCamera(player);
            }
        }, 20L); // delay 1 second
    }

    /**
     * Handle player respawn event - give camera
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (!plugin.getConfig().getBoolean("camera.auto_give.on_respawn", true)) {
            return;
        }

        Player player = event.getPlayer();

        // Delay giving to ensure respawn is complete
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.getCameraManager().giveCameraToPlayer(player);
            }
        }, 5L); // delay 0.25 seconds
    }

    /**
     * Handle player quit event - cleanup data
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.getCameraManager().onPlayerQuit(player.getUniqueId());
    }

    /**
     * Handle camera interaction events
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // Check if the player is holding the camera
        if (!plugin.getCameraManager().isCameraItem(item)) {
            return;
        }

        Action action = event.getAction();

        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            // Right click - zoom
            event.setCancelled(true);
            plugin.getCameraManager().handleCameraZoom(player);

        } else if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            // Left click - take screenshot
            event.setCancelled(true);
            plugin.getCameraManager().handleCameraScreenshot(player);
        }
    }

    /**
     * Handle item held switch event - auto reset camera state
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerItemHeld(PlayerItemHeldEvent event) {
        if (!plugin.getConfig().getBoolean("camera.auto_reset.enabled", true)) {
            return;
        }

        Player player = event.getPlayer();

        // Delay check to ensure the item switch is completed
        new BukkitRunnable() {
            @Override
            public void run() {
                if (player.isOnline()) {
                    checkAndResetCameraState(player, "item_switch");
                }
            }
        }.runTaskLater(plugin, 1L); // delay 1 tick

        if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
            plugin.getLogger().info("Player " + player.getName() + " switched item slot from " +
                    event.getPreviousSlot() + " to " + event.getNewSlot());
        }
    }

    /**
     * Handle inventory click events - detect camera item movement
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!plugin.getConfig().getBoolean("camera.auto_reset.enabled", true)) {
            return;
        }

        if (!(event.getWhoClicked() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getWhoClicked();

        // Only handle player's own inventory
        if (!event.getInventory().equals(player.getInventory())) {
            return;
        }

        // Check whether the main hand slot is involved (slot 36 is the main hand index in PlayerInventory)
        boolean involvesMainHand = event.getSlot() == player.getInventory().getHeldItemSlot() ||
                event.getSlot() == 36;

        if (involvesMainHand) {
            // Delay check to ensure item move is finished
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (player.isOnline()) {
                        checkAndResetCameraState(player, "inventory_click");
                    }
                }
            }.runTaskLater(plugin, 1L);

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Player " + player.getName() + " moved item in slot " + event.getSlot());
            }
        }
    }

    /**
     * Handle item drop events - detect camera item being dropped
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (!plugin.getConfig().getBoolean("camera.auto_reset.enabled", true)) {
            return;
        }

        Player player = event.getPlayer();
        ItemStack droppedItem = event.getItemDrop().getItemStack();

        // Check whether the dropped item is a camera
        if (plugin.getCameraManager().isCameraItem(droppedItem)) {
            // Delay check to ensure the item drop is complete
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (player.isOnline()) {
                        checkAndResetCameraState(player, "item_drop");
                    }
                }
            }.runTaskLater(plugin, 1L);

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Player " + player.getName() + " dropped camera item");
            }
        }
    }

    /**
     * Check and reset camera state for a player
     */
    private void checkAndResetCameraState(Player player, String reason) {
        // Check if player is still zoomed using the camera
        if (plugin.getCameraManager().getPlayerZoomLevel(player) == DEFAULT_ZOOM_LEVEL) {
            return; // already default, no reset needed
        }

        // Check whether the main hand still holds the camera
        ItemStack mainHand = player.getInventory().getItemInMainHand();

        if (!plugin.getCameraManager().isCameraItem(mainHand)) {
            // Not holding the camera anymore, force reset zoom level to -1
            plugin.getCameraManager().forceResetZoomLevel(player);

            // Send reset message if enabled
            if (plugin.getConfig().getBoolean("camera.auto_reset.show_reset_message", true)) {
                String resetMessage = plugin.getConfig().getString("camera.auto_reset.reset_message",
                        "&7[相机] 自动恢复视野").replace("&", "§");
                player.sendMessage(resetMessage);
            }

            // Play reset sound if enabled
            if (plugin.getConfig().getBoolean("camera.auto_reset.play_reset_sound", true)) {
                try {
                    player.playSound(player.getLocation(),
                            org.bukkit.Sound.valueOf("BLOCK_NOTE_BLOCK_PLING"), 0.5f, 1.2f);
                } catch (Exception e) {
                    // Ignore sound playback failures
                }
            }

            if (plugin.getConfig().getBoolean("debug.log_camera_actions", false)) {
                plugin.getLogger().info("Auto-reset camera state for player " + player.getName() +
                        " (reason: " + reason + ") - zoom level set to " + DEFAULT_ZOOM_LEVEL);
            }
        }
    }
}