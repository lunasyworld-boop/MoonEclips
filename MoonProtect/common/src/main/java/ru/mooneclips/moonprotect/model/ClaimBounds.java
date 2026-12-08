package ru.mooneclips.moonprotect.model;

import java.util.UUID;

/** Inclusive axis-aligned cube around the placed claim block. */
public final class ClaimBounds {
    private final UUID worldId;
    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;

    private ClaimBounds(UUID worldId, int minX, int minY, int minZ,
                        int maxX, int maxY, int maxZ) {
        if (worldId == null) {
            throw new IllegalArgumentException("worldId cannot be null");
        }
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            throw new IllegalArgumentException("Minimum coordinates must not exceed maximum coordinates");
        }
        this.worldId = worldId;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public static ClaimBounds aroundBlock(UUID worldId, int x, int y, int z, int size) {
        if (size < 1) {
            throw new IllegalArgumentException("size must be positive");
        }
        // For even dimensions the anchor occupies the lower of the two middle positions.
        int minX = x - ((size - 1) / 2);
        int minY = y - ((size - 1) / 2);
        int minZ = z - ((size - 1) / 2);
        return new ClaimBounds(worldId, minX, minY, minZ,
                minX + size - 1, minY + size - 1, minZ + size - 1);
    }

    public boolean contains(UUID candidateWorld, int x, int y, int z) {
        return worldId.equals(candidateWorld)
                && x >= minX && x <= maxX
                && y >= minY && y <= maxY
                && z >= minZ && z <= maxZ;
    }

    /** Face/edge-adjacent claims are allowed; only shared blocks count as overlap. */
    public boolean intersects(ClaimBounds other) {
        if (other == null || !worldId.equals(other.worldId)) {
            return false;
        }
        return minX <= other.maxX && maxX >= other.minX
                && minY <= other.maxY && maxY >= other.minY
                && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public UUID getWorldId() { return worldId; }
    public int getMinX() { return minX; }
    public int getMinY() { return minY; }
    public int getMinZ() { return minZ; }
    public int getMaxX() { return maxX; }
    public int getMaxY() { return maxY; }
    public int getMaxZ() { return maxZ; }
}
