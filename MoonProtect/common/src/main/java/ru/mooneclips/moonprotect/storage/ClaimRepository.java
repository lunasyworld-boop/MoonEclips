package ru.mooneclips.moonprotect.storage;

import ru.mooneclips.moonprotect.model.ClaimRecord;

import java.util.Collection;
import java.util.UUID;

/** Persistence boundary; SQLite implementation will be supplied by the platform adapter. */
public interface ClaimRepository {
    Collection<ClaimRecord> loadAll() throws Exception;
    void save(ClaimRecord claim) throws Exception;
    void delete(UUID claimId) throws Exception;
}
