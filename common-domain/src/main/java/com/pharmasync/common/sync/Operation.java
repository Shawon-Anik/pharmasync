package com.pharmasync.common.sync;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Command pattern (FR4): one immutable record of something that happened at a branch.
 * Sequence numbers are per branch and contiguous (1, 2, 3...), the Lamport value gives a
 * logical order across branches, and opId is the idempotency key.
 * For ADJUST the quantity is the signed change; for every other type it is positive.
 */
public record Operation(
        String opId,
        String branchId,
        long sequence,
        long lamport,
        OperationType type,
        String medicineId,
        String batchId,
        String batchNumber,
        LocalDate expiryDate,
        long quantity,
        long unitPriceMinor,
        long priceVersion,
        Instant occurredAt,
        String counterpartBranchId,
        PrescriptionRecord prescription) {

    public Operation {
        requireText(opId, "opId");
        requireText(branchId, "branchId");
        requireText(medicineId, "medicineId");
        requireText(batchId, "batchId");
        requireText(batchNumber, "batchNumber");
        if (sequence < 1) throw new IllegalArgumentException("sequence must be >= 1");
        if (lamport < 1) throw new IllegalArgumentException("lamport must be >= 1");
        if (type == null) throw new IllegalArgumentException("type must not be null");
        if (expiryDate == null) throw new IllegalArgumentException("expiryDate must not be null");
        if (occurredAt == null) throw new IllegalArgumentException("occurredAt must not be null");
        if (unitPriceMinor < 0) throw new IllegalArgumentException("price must not be negative");
        if (type == OperationType.ADJUST) {
            if (quantity == 0) throw new IllegalArgumentException("adjustment must not be zero");
        } else if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
    }

    /** Effect of this operation on the stock of its batch at its branch. */
    public long stockDelta() {
        return switch (type) {
            case RECEIVE, RETURN, TRANSFER_IN, ADJUST -> quantity;
            case SALE, TRANSFER_OUT -> -quantity;
        };
    }

    private static void requireText(String v, String field) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException(field + " must not be blank");
    }
}
