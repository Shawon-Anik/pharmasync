package com.pharmasync.head.core;

import java.time.Instant;
import java.util.Map;

/** Result types for the conflict rules (FR5) and the recall report (FR7). */
public final class Reports {
    private Reports() { }

    /** Sale made at an old price after a central price change; the sale stands. */
    public record PriceDifference(String opId, String branchId, String medicineId,
                                  long soldPriceMinor, long centralPriceMinor, long quantity) { }

    /** Sale made after the recall time (the branch was offline when the recall was issued). */
    public record RecallSaleFlag(String opId, String branchId, String batchId, long quantity, Instant occurredAt) { }

    /** Safety violation: a sale dated after the batch expiry. The target is zero of these. */
    public record ExpiredSaleFlag(String opId, String branchId, String batchId, long quantity) { }

    /** Created when stock at a branch goes negative after sync. */
    public record CountTask(String branchId, String batchId, long systemStock) { }

    public record RecallReport(String batchId, Instant recalledAt,
                               Map<String, Long> onHandByBranch, long unitsSoldAfterRecall) { }
}
