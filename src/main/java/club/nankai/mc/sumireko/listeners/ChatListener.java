package club.nankai.mc.sumireko.listeners;

import club.nankai.mc.sumireko.SumirekoPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

/**
 * Handles chat events for AI interaction
 */
public class ChatListener implements Listener {

    private final SumirekoPlugin plugin;

    public ChatListener(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Handle player chat messages
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage();

        // Check if player has permission to use AI features
        if (!player.hasPermission("sumireko.use")) {
            return;
        }

        // Check if AI is properly configured
        if (plugin.getAIManager().isConfigured()) {
            return;
        }

        // Get player's chat mode
        boolean isPublicMode = plugin.getPlayerModeManager().isPublicMode(player);
        String triggerKeyword = plugin.getConfig().getString("chat.trigger_keyword", "南姬");

        boolean shouldTriggerAI = false;

        if (isPublicMode) {
            // In public mode, only trigger AI if message contains keyword
            if (message.contains(triggerKeyword)) {
                shouldTriggerAI = true;
                // Don't cancel the event, let the message broadcast normally
            }
        } else {
            // In private mode, always trigger AI and cancel broadcast
            shouldTriggerAI = true;
            event.setCancelled(true);

            // Send the message only to the player as confirmation
            player.sendMessage("§7[私密模式] §f<" + player.getDisplayName() + "§f> " + message);
        }

        if (shouldTriggerAI) {
            // Log player message if debug enabled
            if (plugin.getConfig().getBoolean("debug.log_player_messages", false)) {
                plugin.getLogger().info("Processing chat message from " + player.getName() + " (mode: " + (isPublicMode ? "public" : "private") + "): " + message);
            }

            // Process message with AI (async)
            plugin.getServer().getScheduler().runTask(plugin, () -> plugin.getAIManager().processChatMessage(player, message, isPublicMode));
        }
    }
}