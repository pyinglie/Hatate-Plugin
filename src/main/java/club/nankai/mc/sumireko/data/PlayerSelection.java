package club.nankai.mc.sumireko.data;

import org.bukkit.Location;

import java.util.Objects;

/**
 * Represents a player's region selection (two points)
 */
public class PlayerSelection {
    private Location pos1;
    private Location pos2;

    public PlayerSelection() {
    }

    /**
     * Check if both positions are set
     */
    public boolean isComplete() {
        return pos1 != null && pos2 != null;
    }

    /**
     * Check if both positions are in the same world
     */
    public boolean isValid() {
        return isComplete() && Objects.equals(pos1.getWorld(), pos2.getWorld());
    }

    // Getters and setters
    public Location getPos1() {
        return pos1;
    }

    public void setPos1(Location pos1) {
        this.pos1 = pos1;
    }

    public Location getPos2() {
        return pos2;
    }

    public void setPos2(Location pos2) {
        this.pos2 = pos2;
    }

}