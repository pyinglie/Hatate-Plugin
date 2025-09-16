package club.nankai.mc.sumireko.listeners;

import club.nankai.mc.sumireko.SumirekoPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Handles player join/quit events
 */
public class PlayerListener implements Listener {

    private final SumirekoPlugin plugin;

    public PlayerListener(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Handle player join - send welcome message
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Check if player has permission to use AI features
        if (!player.hasPermission("sumireko.use")) {
            return;
        }

        // Check if AI is properly configured
        if (plugin.getAIManager().isConfigured()) {
            if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                plugin.getLogger().warning("AI not configured, skipping welcome message for " + player.getName());
            }
            return;
        }

        // Delay welcome message slightly to ensure player is fully loaded
        new BukkitRunnable() {
            @Override
            public void run() {
                // Double-check player is still online
                if (player.isOnline()) {
                    plugin.getAIManager().sendWelcomeMessage(player);

                    if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                        plugin.getLogger().info("Sent welcome message to " + player.getName());
                    }
                }
            }
        }.runTaskLater(plugin, 40L); // Wait 2 seconds (40 ticks)
    }

    /**
     * Handle player quit - cleanup data
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Clean up player data from managers
        plugin.getRegionManager().onPlayerQuit(player.getUniqueId());
        plugin.getPlayerModeManager().onPlayerQuit(player.getUniqueId());

        if (plugin.getConfig().getBoolean("debug.enabled", false)) {
            plugin.getLogger().info("Cleaned up data for player: " + player.getName());
        }
    }
}