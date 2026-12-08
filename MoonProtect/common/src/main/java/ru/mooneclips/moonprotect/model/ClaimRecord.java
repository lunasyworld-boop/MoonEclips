package ru.mooneclips.moonprotect.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

/** Version-independent claim data. Bukkit objects must never be stored here. */
public final class ClaimRecord {
    private final UUID id;
    private final UUID ownerId;
    private final ProtectionTier tier;
    private final ClaimBounds bounds;
    private final int anchorX;
    private final int anchorY;
    private final int anchorZ;
    private final long createdAt;
    private final Map<UUID, EnumSet<ClaimPermission>> members = new HashMap<UUID, EnumSet<ClaimPermission>>();
    private int blastDurability;
    private long protectedUntil;
    private long decayStartedAt;
    private final List<String> maintenanceHistory = new ArrayList<>();

    public ClaimRecord(UUID id, UUID ownerId, ProtectionTier tier, ClaimBounds bounds,
                       int anchorX, int anchorY, int anchorZ, long createdAt) {
        if (id == null || ownerId == null || tier == null || bounds == null) {
            throw new IllegalArgumentException("Claim identity, owner, tier and bounds are required");
        }
        this.id = id;
        this.ownerId = ownerId;
        this.tier = tier;
        this.bounds = bounds;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.createdAt = createdAt;
        this.blastDurability = tier.getInitialBlastDurability();
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public ProtectionTier getTier() { return tier; }
    public ClaimBounds getBounds() { return bounds; }

    /** Active protection shrinks by one tier every ten minutes after maintenance expires. */
    public ClaimBounds getEffectiveBounds() {
        if (tier != ProtectionTier.NETHERITE || decayStartedAt <= 0L) return bounds;
        long elapsed = Math.max(0L, System.currentTimeMillis() - decayStartedAt);
        int step = (int) (elapsed / 600_000L);
        int[] sizes = {20, 15, 10, 7, 5, 3, 1};
        if (step >= sizes.length) return ClaimBounds.aroundBlock(bounds.getWorldId(),
                anchorX, anchorY, anchorZ, 1);
        return ClaimBounds.aroundBlock(bounds.getWorldId(), anchorX, anchorY, anchorZ, sizes[step]);
    }
    public int getAnchorX() { return anchorX; }
    public int getAnchorY() { return anchorY; }
    public int getAnchorZ() { return anchorZ; }
    public long getCreatedAt() { return createdAt; }
    public int getBlastDurability() { return blastDurability; }
    public void setBlastDurability(int value) { blastDurability = Math.max(0, value); }
    public long getProtectedUntil() { return protectedUntil; }
    public void setProtectedUntil(long value) { protectedUntil = Math.max(0L, value); }
    public long getDecayStartedAt() { return decayStartedAt; }
    public void setDecayStartedAt(long value) { decayStartedAt = Math.max(0L, value); }

    public synchronized void recordMaintenance(String entry) {
        if (entry == null || entry.isBlank()) return;
        maintenanceHistory.add(entry);
        while (maintenanceHistory.size() > 10) maintenanceHistory.remove(0);
    }

    public synchronized List<String> getMaintenanceHistorySnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(maintenanceHistory));
    }

    public synchronized void grant(UUID playerId, EnumSet<ClaimPermission> permissions) {
        if (playerId == null || permissions == null) {
            throw new IllegalArgumentException("Player and permissions are required");
        }
        members.put(playerId, permissions.isEmpty()
                ? EnumSet.noneOf(ClaimPermission.class) : EnumSet.copyOf(permissions));
    }

    public synchronized void revoke(UUID playerId) {
        members.remove(playerId);
    }

    public synchronized boolean hasPermission(UUID playerId, ClaimPermission permission) {
        EnumSet<ClaimPermission> granted = members.get(playerId);
        return granted != null && granted.contains(permission);
    }

    public synchronized Map<UUID, EnumSet<ClaimPermission>> getMembersSnapshot() {
        Map<UUID, EnumSet<ClaimPermission>> copy = new HashMap<UUID, EnumSet<ClaimPermission>>();
        for (Map.Entry<UUID, EnumSet<ClaimPermission>> entry : members.entrySet()) {
            copy.put(entry.getKey(), EnumSet.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }
}
