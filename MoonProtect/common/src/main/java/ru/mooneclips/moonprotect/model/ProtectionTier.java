package ru.mooneclips.moonprotect.model;

/** Claim block tiers shared by all server-version adapters. */
public enum ProtectionTier {
    IRON("IRON_BLOCK", "IRON_BLOCK", 5, 0),
    GOLD("GOLD_BLOCK", "GOLD_BLOCK", 7, 0),
    DIAMOND("DIAMOND_BLOCK", "DIAMOND_BLOCK", 10, 0),
    EMERALD("EMERALD_BLOCK", "EMERALD_BLOCK", 15, 10),
    // Netherite does not exist in 1.12.2; emerald ore is its legacy-tier substitute.
    NETHERITE("NETHERITE_BLOCK", "EMERALD_ORE", 20, -1);

    private final String modernMaterialName;
    private final String legacyMaterialName;
    private final int size;
    private final int initialBlastDurability;

    ProtectionTier(String modernMaterialName, String legacyMaterialName,
                   int size, int initialBlastDurability) {
        this.modernMaterialName = modernMaterialName;
        this.legacyMaterialName = legacyMaterialName;
        this.size = size;
        this.initialBlastDurability = initialBlastDurability;
    }

    /** Material name used by the modern Paper adapter. */
    public String getMaterialName() {
        return modernMaterialName;
    }

    /** Material name used by the 1.12.2 adapter. */
    public String getLegacyMaterialName() {
        return legacyMaterialName;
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
            if (tier.modernMaterialName.equalsIgnoreCase(materialName)
                    || tier.legacyMaterialName.equalsIgnoreCase(materialName)) {
                return tier;
            }
        }
        return null;
    }
}
