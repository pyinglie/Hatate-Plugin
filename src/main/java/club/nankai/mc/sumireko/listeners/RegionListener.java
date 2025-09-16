package club.nankai.mc.sumireko.listeners;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.data.Region;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Objects;

/**
 * Handles region-related events
 */
public class RegionListener implements Listener {

    private final SumirekoPlugin plugin;

    public RegionListener(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Handle player movement for region detection
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();

        // Only check if player moved to a different block
        assert event.getTo() != null;
        if (event.getFrom().getBlockX() == event.getTo().getBlockX() &&
                event.getFrom().getBlockY() == event.getTo().getBlockY() &&
                event.getFrom().getBlockZ() == event.getTo().getBlockZ()) {
            return;
        }

        // Check if player has permission to trigger AI
        if (!player.hasPermission("sumireko.use")) {
            return;
        }

        // Check for region change
        Region enteredRegion = plugin.getRegionManager().checkRegionChange(player, event.getTo());
        if (enteredRegion != null) {
            // Player entered a new region, trigger AI
            if (plugin.getConfig().getBoolean("debug.enabled", false)) {
                plugin.getLogger().info("Player " + player.getName() + " entered region: " + enteredRegion.getName());
            }

            plugin.getAIManager().sendRegionMessage(player, enteredRegion.getName(), enteredRegion.getQuestion());
        }
    }

    /**
     * Handle selection tool interactions
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        // Check if player has admin permission
        if (!player.hasPermission("sumireko.admin")) {
            return;
        }

        // Check if item is selection tool
        if (!isSelectionTool(item)) {
            return;
        }

        // Check if player clicked a block
        if (event.getClickedBlock() == null) {
            return;
        }

        Action action = event.getAction();

        if (action == Action.LEFT_CLICK_BLOCK) {
            // Set position 1
            event.setCancelled(true);
            plugin.getRegionManager().setPosition1(player, event.getClickedBlock().getLocation());

        } else if (action == Action.RIGHT_CLICK_BLOCK) {
            // Set position 2
            event.setCancelled(true);
            plugin.getRegionManager().setPosition2(player, event.getClickedBlock().getLocation());
        }
    }

    /**
     * Check if item is a selection tool
     */
    private boolean isSelectionTool(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }

        String toolMaterial = plugin.getConfig().getString("regions.selection_tool", "WOODEN_AXE");
        Material expectedMaterial;

        try {
            expectedMaterial = Material.valueOf(toolMaterial.toUpperCase());
        } catch (IllegalArgumentException e) {
            expectedMaterial = Material.WOODEN_AXE;
        }

        if (item.getType() != expectedMaterial) {
            return false;
        }

        String displayName = Objects.requireNonNull(item.getItemMeta()).getDisplayName();
        return displayName.contains("[Sumireko]") && displayName.contains("区域选择工具");
    }
}