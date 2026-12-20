package com.pharmasync.common.sync;

import java.time.Instant;

/** Changes pushed from head office down to branches (FR1, FR4, FR7). Versions increase by one. */
public sealed interface CentralUpdate permits CentralUpdate.RecallUpdate, CentralUpdate.PriceUpdate {

    long version();

    record RecallUpdate(long version, String batchId, Instant recalledAt) implements CentralUpdate { }

    record PriceUpdate(long version, String medicineId, long priceMinor, Instant effectiveAt)
            implements CentralUpdate { }
}
