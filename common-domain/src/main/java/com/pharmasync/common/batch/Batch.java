package com.pharmasync.common.batch;

import java.time.LocalDate;

/**
 * Stock of one medicine that shares a batch number and an expiry date (FR2).
 * The expiry date is the last day on which the batch may be sold.
 * Quantity is in base units (for example tablets).
 */
public final class Batch {

    private final String id;
    private final String medicineId;
    private final String batchNumber;
    private final LocalDate expiryDate;
    private long quantityOnHand;
    private BatchState state = ActiveState.INSTANCE;

    public Batch(String id, String medicineId, String batchNumber,
                 LocalDate expiryDate, long quantityOnHand) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (medicineId == null || medicineId.isBlank()) {
            throw new IllegalArgumentException("medicineId must not be blank");
        }
        if (batchNumber == null || batchNumber.isBlank()) {
            throw new IllegalArgumentException("batchNumber must not be blank");
        }
        if (expiryDate == null) {
            throw new IllegalArgumentException("expiryDate must not be null");
        }
        if (quantityOnHand < 0) {
            throw new IllegalArgumentException("quantityOnHand must not be negative");
        }
        this.id = id;
        this.medicineId = medicineId;
        this.batchNumber = batchNumber;
        this.expiryDate = expiryDate;
        this.quantityOnHand = quantityOnHand;
    }

    public String getId() { return id; }
    public String getMedicineId() { return medicineId; }
    public String getBatchNumber() { return batchNumber; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public long getQuantityOnHand() { return quantityOnHand; }
    public BatchState getState() { return state; }

    public boolean isExpiredOn(LocalDate today) {
        return today.isAfter(expiryDate);
    }

    /**
     * The single safety rule (QA4): a batch is sellable only if it has stock, is in a state
     * that allows sales, and its expiry date has not passed. The date is checked here
     * as well as in the state, so an out-of-date state can never allow an expired sale.
     */
    public boolean isSellableOn(LocalDate today) {
        return quantityOnHand > 0 && state.allowsSale() && !isExpiredOn(today);
    }

    /** True if the batch is still valid today but expires within the next {@code days} days. */
    public boolean expiresWithin(LocalDate today, int days) {
        return !isExpiredOn(today) && !expiryDate.isAfter(today.plusDays(days));
    }

    public void receive(long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        quantityOnHand = Math.addExact(quantityOnHand, quantity);
    }

    public void deduct(long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        if (quantity > quantityOnHand) {
            throw new IllegalArgumentException(
                    "Cannot deduct " + quantity + " from " + quantityOnHand + " on hand");
        }
        quantityOnHand -= quantity;
    }

    public void recall() { state = state.recall(); }

    public void quarantine() { state = state.quarantine(); }

    public void release() { state = state.release(); }

    /** Moves the batch to the expired state if its expiry date has passed. */
    public void applyExpiry(LocalDate today) {
        if (isExpiredOn(today)) {
            state = state.expire();
        }
    }
}
