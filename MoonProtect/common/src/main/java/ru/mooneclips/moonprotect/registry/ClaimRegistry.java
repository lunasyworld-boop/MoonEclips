package ru.mooneclips.moonprotect.registry;

import ru.mooneclips.moonprotect.model.ClaimBounds;
import ru.mooneclips.moonprotect.model.ClaimRecord;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** In-memory domain registry. Production adapters must persist changes via ClaimRepository. */
public final class ClaimRegistry {
    public static final int MAX_CLAIMS_PER_PLAYER = 5;
    private final Map<UUID, ClaimRecord> claims = new LinkedHashMap<UUID, ClaimRecord>();

    public synchronized boolean add(ClaimRecord claim) {
        if (claim == null || claims.containsKey(claim.getId())) {
            return false;
        }
        if (countOwnedBy(claim.getOwnerId()) >= MAX_CLAIMS_PER_PLAYER) {
            return false;
        }
        for (ClaimRecord existing : claims.values()) {
            if (existing.getBounds().intersects(claim.getBounds())) {
                return false;
            }
        }
        claims.put(claim.getId(), claim);
        return true;
    }

    public synchronized ClaimRecord remove(UUID claimId) {
        return claims.remove(claimId);
    }

    public synchronized int countOwnedBy(UUID ownerId) {
        int count = 0;
        for (ClaimRecord claim : claims.values()) {
            if (claim.getOwnerId().equals(ownerId)) {
                count++;
            }
        }
        return count;
    }

    public synchronized ClaimRecord findAt(UUID worldId, int x, int y, int z) {
        for (ClaimRecord claim : claims.values()) {
            if (claim.getEffectiveBounds().contains(worldId, x, y, z)) {
                return claim;
            }
        }
        return null;
    }

    public synchronized Collection<ClaimRecord> snapshot() {
        return Collections.unmodifiableList(new ArrayList<ClaimRecord>(claims.values()));
    }
}
