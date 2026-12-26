package com.pharmasync.branch.core;

import com.pharmasync.common.batch.Batch;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/** Read-only branch reports: expiry (FR2), prescription register (FR8), reorder (FR9). */
public final class BranchReports {

    public static final int EXPIRY_DAYS = 90;
    public static final int VELOCITY_DAYS = 30;

    private BranchReports() { }

    public static List<Batch> expiringSoon(Collection<Batch> batches, LocalDate today) {
        return batches.stream()
                .filter(b -> b.getQuantityOnHand() > 0 && b.expiresWithin(today, EXPIRY_DAYS))
                .sorted(Comparator.comparing(Batch::getExpiryDate))
                .toList();
    }

    public static List<Operation> prescriptionRegister(List<Operation> operations) {
        return operations.stream()
                .filter(o -> o.type() == OperationType.SALE && o.prescription() != null)
                .toList();
    }

    public static long soldSince(List<Operation> operations, String medicineId, Instant now) {
        Instant from = now.minus(Duration.ofDays(VELOCITY_DAYS));
        return operations.stream()
                .filter(o -> o.type() == OperationType.SALE && o.medicineId().equals(medicineId))
                .filter(o -> !o.occurredAt().isBefore(from))
                .mapToLong(Operation::quantity)
                .sum();
    }

    public static long sellableStock(Collection<Batch> batches, String medicineId, Instant now) {
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        return batches.stream()
                .filter(b -> b.getMedicineId().equals(medicineId) && b.isSellableOn(today))
                .mapToLong(Batch::getQuantityOnHand)
                .sum();
    }

    /** Units of a batch that were sold and not yet returned; a return may not exceed this. */
    public static long returnable(List<Operation> operations, String batchId) {
        return operations.stream()
                .filter(o -> o.batchId().equals(batchId))
                .mapToLong(o -> o.type() == OperationType.SALE ? o.quantity()
                        : o.type() == OperationType.RETURN ? -o.quantity() : 0)
                .sum();
    }

    /** Demand during the supplier lead time, plus safety stock, minus what can be sold now. */
    public static long suggestedOrder(long sold, long sellable, int leadDays, long safetyStock) {
        long leadDemand = (sold * leadDays + VELOCITY_DAYS - 1) / VELOCITY_DAYS;
        return Math.max(0, leadDemand + safetyStock - sellable);
    }
}
