package ru.mooneclips.moonprotect.storage;

import ru.mooneclips.moonprotect.model.ClaimBounds;
import ru.mooneclips.moonprotect.model.ClaimPermission;
import ru.mooneclips.moonprotect.model.ClaimRecord;
import ru.mooneclips.moonprotect.model.ProtectionTier;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Small dependency-free repository shared by both server adapters.
 * The file is rewritten through a temporary file so a shutdown during save
 * is much less likely to leave a partially-written claims database.
 */
public final class FlatFileClaimRepository implements ClaimRepository {
    private final File file;
    private final Map<UUID, ClaimRecord> records = new LinkedHashMap<UUID, ClaimRecord>();

    public FlatFileClaimRepository(File file) {
        if (file == null) throw new IllegalArgumentException("file cannot be null");
        this.file = file;
    }

    @Override
    public synchronized Collection<ClaimRecord> loadAll() throws IOException {
        records.clear();
        if (!file.exists()) return new ArrayList<ClaimRecord>();
        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.trim().isEmpty() || line.startsWith("#")) continue;
                try {
                    ClaimRecord claim = decode(line);
                    records.put(claim.getId(), claim);
                } catch (RuntimeException ex) {
                    throw new IOException("Invalid claim record at line " + lineNumber, ex);
                }
            }
        }
        return new ArrayList<ClaimRecord>(records.values());
    }

    @Override
    public synchronized void save(ClaimRecord claim) throws IOException {
        if (claim == null) throw new IllegalArgumentException("claim cannot be null");
        records.put(claim.getId(), claim);
        flush();
    }

    @Override
    public synchronized void delete(UUID claimId) throws IOException {
        if (claimId == null) return;
        records.remove(claimId);
        flush();
    }

    private ClaimRecord decode(String line) {
        String[] p = line.split("\\t", -1);
        if (p.length != 13) throw new IllegalArgumentException("Expected 13 columns");
        UUID id = UUID.fromString(p[0]);
        UUID owner = UUID.fromString(p[1]);
        ProtectionTier tier = ProtectionTier.valueOf(p[2]);
        UUID world = UUID.fromString(p[3]);
        int x = Integer.parseInt(p[4]);
        int y = Integer.parseInt(p[5]);
        int z = Integer.parseInt(p[6]);
        ClaimRecord claim = new ClaimRecord(id, owner, tier,
                ClaimBounds.aroundBlock(world, x, y, z, tier.getSize()),
                x, y, z, Long.parseLong(p[7]));
        claim.setBlastDurability(Integer.parseInt(p[8]));
        claim.setProtectedUntil(Long.parseLong(p[9]));
        claim.setDecayStartedAt(Long.parseLong(p[10]));
        if (!p[11].isEmpty()) {
            String members = new String(Base64.getUrlDecoder().decode(p[11]), StandardCharsets.UTF_8);
            for (String member : members.split(";")) {
                if (member.isEmpty()) continue;
                String[] pair = member.split(":", 2);
                if (pair.length != 2) continue;
                java.util.EnumSet<ClaimPermission> permissions =
                        java.util.EnumSet.noneOf(ClaimPermission.class);
                if (!pair[1].isEmpty()) {
                    for (String name : pair[1].split(",")) {
                        if (!name.isEmpty()) permissions.add(ClaimPermission.valueOf(name));
                    }
                }
                claim.grant(UUID.fromString(pair[0]), permissions);
            }
        }
        // Column 12 stores optional maintenance history; "1" is the legacy format marker.
        if (!p[12].isEmpty() && !p[12].equals("1")) {
            String history = new String(Base64.getUrlDecoder().decode(p[12]), StandardCharsets.UTF_8);
            for (String entry : history.split("\\n")) if (!entry.isBlank()) claim.recordMaintenance(entry);
        }
        return claim;
    }

    private String encode(ClaimRecord claim) {
        StringBuilder members = new StringBuilder();
        for (Map.Entry<UUID, java.util.EnumSet<ClaimPermission>> entry
                : claim.getMembersSnapshot().entrySet()) {
            if (members.length() > 0) members.append(';');
            members.append(entry.getKey()).append(':');
            boolean first = true;
            for (ClaimPermission permission : entry.getValue()) {
                if (!first) members.append(',');
                members.append(permission.name());
                first = false;
            }
        }
        String encodedMembers = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(members.toString().getBytes(StandardCharsets.UTF_8));
        return claim.getId() + "\t" + claim.getOwnerId() + "\t" + claim.getTier().name()
                + "\t" + claim.getBounds().getWorldId()
                + "\t" + claim.getAnchorX() + "\t" + claim.getAnchorY() + "\t" + claim.getAnchorZ()
                + "\t" + claim.getCreatedAt() + "\t" + claim.getBlastDurability()
                + "\t" + claim.getProtectedUntil() + "\t" + claim.getDecayStartedAt()
                + "\t" + encodedMembers + "\t"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(
                        String.join("\n", claim.getMaintenanceHistorySnapshot()).getBytes(StandardCharsets.UTF_8));
    }

    private void flush() throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create data directory: " + parent);
        }
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(temp.toPath(), StandardCharsets.UTF_8)) {
            writer.write("# MoonProtect claims data v1");
            writer.newLine();
            for (ClaimRecord claim : records.values()) {
                writer.write(encode(claim));
                writer.newLine();
            }
        }
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}