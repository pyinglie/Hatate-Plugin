package club.nankai.mc.sumireko.managers;

import club.nankai.mc.sumireko.SumirekoPlugin;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages player chat modes (public/private)
 */
public class PlayerModeManager {

    private final SumirekoPlugin plugin;
    private final Map<UUID, Boolean> playerModes; // true = public, false = private

    public PlayerModeManager(SumirekoPlugin plugin) {
        this.plugin = plugin;
        this.playerModes = new ConcurrentHashMap<>();
    }

    /**
     * Toggle player's public mode
     */
    public boolean togglePublicMode(Player player) {
        UUID playerId = player.getUniqueId();
        boolean defaultMode = plugin.getConfig().getBoolean("chat.default_public_mode", false);
        boolean currentMode = playerModes.getOrDefault(playerId, defaultMode);
        boolean newMode = !currentMode;

        playerModes.put(playerId, newMode);

        String messageKey = newMode ? "chat.messages.public_mode_enabled" : "chat.messages.public_mode_disabled";
        String message = plugin.getConfig().getString(messageKey,
                newMode ? "&a[Sumireko] 公开聊天模式已启用" : "&c[Sumireko] 私密聊天模式已启用");

        player.sendMessage(message.replace("&", "§"));

        plugin.getLogger().info("Player " + player.getName() + " toggled public mode to: " + newMode);

        return newMode;
    }

    /**
     * Check if player is in public mode
     */
    public boolean isPublicMode(Player player) {
        boolean defaultMode = plugin.getConfig().getBoolean("chat.default_public_mode", false);
        return playerModes.getOrDefault(player.getUniqueId(), defaultMode);
    }

    /**
     * Set player's public mode
     */
    public void setPublicMode(Player player, boolean publicMode) {
        playerModes.put(player.getUniqueId(), publicMode);
    }

    /**
     * Get current mode status string
     */
    public String getModeStatus(Player player) {
        return isPublicMode(player) ? "公开模式" : "私密模式";
    }

    /**
     * Clear player data when they leave
     */
    public void onPlayerQuit(UUID playerId) {
        playerModes.remove(playerId);
    }

    /**
     * Get all player modes for saving
     */
    public Map<UUID, Boolean> getPlayerModesForSaving() {
        return new ConcurrentHashMap<>(playerModes);
    }

    /**
     * Load player modes from data
     */
    public void loadPlayerModes(Map<UUID, Boolean> loadedModes) {
        playerModes.clear();
        playerModes.putAll(loadedModes);
        plugin.getLogger().info("Loaded chat modes for " + playerModes.size() + " players");
    }
}