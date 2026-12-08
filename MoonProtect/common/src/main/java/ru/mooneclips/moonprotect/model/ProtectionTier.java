package ru.mooneclips.moonprotect.model;

/** Claim block tiers shared by all server-version adapters. */
public enum ProtectionTier {
    IRON("IRON_BLOCK", 5, 0),
    GOLD("GOLD_BLOCK", 7, 0),
    DIAMOND("DIAMOND_BLOCK", 10, 0),
    EMERALD("EMERALD_BLOCK", 15, 10),
    NETHERITE("NETHERITE_BLOCK", 20, -1);

    private final String materialName;
    private final int size;
    private final int initialBlastDurability;

    ProtectionTier(String materialName, int size, int initialBlastDurability) {
        this.materialName = materialName;
        this.size = size;
        this.initialBlastDurability = initialBlastDurability;
    }

    public String getMaterialName() {
        return materialName;
    }

    public int getSize() {
        return size;
    }

    /** Zero means ordinary creeper destruction; -1 means explosion-proof. */
    public int getInitialBlastDurability() {
        return initialBlastDurability;
    }

    public static ProtectionTier fromMaterialName(String materialName) {
        if (materialName == null) {
            return null;
        }
        for (ProtectionTier tier : values()) {
            if (tier.materialName.equalsIgnoreCase(materialName)) {
                return tier;
            }
        }
        return null;
    }
}
