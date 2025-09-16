package club.nankai.mc.sumireko.data;

import org.bukkit.Location;

import java.util.Objects;

/**
 * Represents a 3D region in the world with AI question binding
 */
public class Region {
    private final String name;
    private final String worldName;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private final long createdTime;
    private final String createdBy;
    private String question;

    public Region(String name, String worldName, Location pos1, Location pos2, String question, String createdBy) {
        this.name = name;
        this.worldName = worldName;
        this.question = question;
        this.createdBy = createdBy;
        this.createdTime = System.currentTimeMillis();

        // Calculate min/max coordinates
        this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        this.minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());

        this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        this.maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());
    }

    /**
     * Check if a location is within this region
     */
    public boolean contains(Location location) {
        if (!Objects.requireNonNull(location.getWorld()).getName().equals(worldName)) {
            return false;
        }

        int x = location.getBlockX();
        int y = location.getBlockY();
        int z = location.getBlockZ();

        return x >= minX && x <= maxX &&
                y >= minY && y <= maxY &&
                z >= minZ && z <= maxZ;
    }

    /**
     * Get the volume of this region
     */
    public long getVolume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    // Getters and setters
    public String getName() {
        return name;
    }

    public String getWorldName() {
        return worldName;
    }

    public int getMinX() {
        return minX;
    }

    public int getMinY() {
        return minY;
    }

    public int getMinZ() {
        return minZ;
    }

    public int getMaxX() {
        return maxX;
    }

    public int getMaxY() {
        return maxY;
    }

    public int getMaxZ() {
        return maxZ;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public long getCreatedTime() {
        return createdTime;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    @Override
    public String toString() {
        return String.format("Region{name='%s', world='%s', pos1=(%d,%d,%d), pos2=(%d,%d,%d), question='%s'}",
                name, worldName, minX, minY, minZ, maxX, maxY, maxZ, question);
    }
}