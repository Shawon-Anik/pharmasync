package com.pharmasync.branch.core;

import com.pharmasync.common.batch.Allocation;
import com.pharmasync.common.batch.Batch;
import com.pharmasync.common.batch.BatchPickingStrategy;
import com.pharmasync.common.batch.FefoStrategy;
import com.pharmasync.common.batch.InsufficientStockException;
import com.pharmasync.common.medicine.Medicine;
import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.LamportClock;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.common.sync.PrescriptionRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The branch point of sale (FR3). Everything here works with no connection: every change
 * updates local stock and appends an Operation to the log. Synchronisation is a separate step.
 */
public final class BranchNode {

    private record PriceEntry(long priceMinor, long version) { }

    private final String branchId;
    private final Map<String, Medicine> catalogue = new HashMap<>();
    private final Map<String, Batch> batches = new LinkedHashMap<>();
    private final Map<String, PriceEntry> prices = new HashMap<>();
    private final Set<String> recalledBatchIds = new HashSet<>();
    private final LamportClock clock = new LamportClock();
    private final OperationLog log = new OperationLog();
    private final BatchPickingStrategy picking;
    private long updateCursor = 0;

    public BranchNode(String branchId, Collection<Medicine> medicines) {
        this(branchId, medicines, new FefoStrategy());
    }

    public BranchNode(String branchId, Collection<Medicine> medicines, BatchPickingStrategy picking) {
        if (branchId == null || branchId.isBlank()) {
            throw new IllegalArgumentException("branchId must not be blank");
        }
        this.branchId = branchId;
        this.picking = picking;
        medicines.forEach(m -> catalogue.put(m.id(), m));
    }

    public String branchId() { return branchId; }
    public OperationLog log() { return log; }
    public long updateCursor() { return updateCursor; }

    public void setInitialPrice(String medicineId, long priceMinor) {
        requireMedicine(medicineId);
        prices.put(medicineId, new PriceEntry(priceMinor, 0));
    }

    public long priceOf(String medicineId) {
        PriceEntry p = prices.get(medicineId);
        return p == null ? -1 : p.priceMinor();
    }

    public Batch batch(String batchId) { return batches.get(batchId); }

    public List<Medicine> medicines() { return List.copyOf(catalogue.values()); }

    public Collection<Batch> batches() { return Collections.unmodifiableCollection(batches.values()); }

    public long onHand(String batchId) {
        Batch b = batches.get(batchId);
        return b == null ? 0 : b.getQuantityOnHand();
    }

    // ---------------------------------------------------------------- stock in

    public Operation receiveStock(String medicineId, String batchId, String batchNumber,
                                  LocalDate expiryDate, long quantity, Instant now) {
        Batch batch = findOrCreateBatch(medicineId, batchId, batchNumber, expiryDate);
        batch.receive(quantity);
        return record(OperationType.RECEIVE, batch, quantity, 0, 0, now, null, null);
    }

    public Operation transferIn(String medicineId, String batchId, String batchNumber,
                                LocalDate expiryDate, long quantity, String fromBranchId, Instant now) {
        Batch batch = findOrCreateBatch(medicineId, batchId, batchNumber, expiryDate);
        batch.receive(quantity);
        return record(OperationType.TRANSFER_IN, batch, quantity, 0, 0, now, fromBranchId, null);
    }

    public Operation returnItem(String batchId, long quantity, Instant now) {
        Batch batch = requireBatch(batchId);
        batch.receive(quantity);
        return record(OperationType.RETURN, batch, quantity, 0, 0, now, null, null);
    }

    // ---------------------------------------------------------------- stock out

    /**
     * Sells {@code quantity} units. Rules enforced here, with no network needed:
     * prescription-only medicines need a prescription record (FR8), batches are picked
     * first-expiry-first-out and expired, recalled and quarantined batches are never used (FR2, FR7).
     * A sale that spans batches produces one SALE operation per batch.
     */
    public List<Operation> sell(String medicineId, long quantity, Instant now, PrescriptionRecord prescription) {
        Medicine medicine = requireMedicine(medicineId);
        if (medicine.prescriptionOnly() && prescription == null) {
            throw new SaleRejectedException("Prescription details are required for " + medicine.genericName());
        }
        PriceEntry price = prices.get(medicineId);
        if (price == null) {
            throw new SaleRejectedException("No price known for " + medicine.genericName());
        }
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        List<Batch> candidates = batches.values().stream()
                .filter(b -> b.getMedicineId().equals(medicineId))
                .toList();
        candidates.forEach(b -> b.applyExpiry(today));

        List<Allocation> plan;
        try {
            plan = picking.pick(candidates, quantity, today);
        } catch (InsufficientStockException e) {
            throw new SaleRejectedException(e.getMessage());
        }

        List<Operation> created = new ArrayList<>();
        for (Allocation allocation : plan) {
            Batch batch = batches.get(allocation.batchId());
            batch.deduct(allocation.quantity());
            created.add(record(OperationType.SALE, batch, allocation.quantity(),
                    price.priceMinor(), price.version(), now, null, prescription));
        }
        return created;
    }

    public Operation transferOut(String batchId, long quantity, String toBranchId, Instant now) {
        Batch batch = requireBatch(batchId);
        batch.deduct(quantity);
        return record(OperationType.TRANSFER_OUT, batch, quantity, 0, 0, now, toBranchId, null);
    }

    /** Stock count (FR3): corrects the system quantity to what was physically counted. */
    public Operation countStock(String batchId, long countedQuantity, Instant now) {
        if (countedQuantity < 0) {
            throw new IllegalArgumentException("counted quantity must not be negative");
        }
        Batch batch = requireBatch(batchId);
        long delta = countedQuantity - batch.getQuantityOnHand();
        if (delta == 0) {
            return null;
        }
        if (delta > 0) {
            batch.receive(delta);
        } else {
            batch.deduct(-delta);
        }
        return record(OperationType.ADJUST, batch, delta, 0, 0, now, null, null);
    }

    // ---------------------------------------------------------------- central updates

    /** Applies recall and price updates from head office (FR4, FR7). Safe to apply twice. */
    public void applyCentralUpdates(List<CentralUpdate> updates) {
        for (CentralUpdate update : updates) {
            if (update.version() <= updateCursor) {
                continue;
            }
            switch (update) {
                case CentralUpdate.RecallUpdate r -> {
                    recalledBatchIds.add(r.batchId());
                    Batch b = batches.get(r.batchId());
                    if (b != null) {
                        b.recall();
                    }
                }
                case CentralUpdate.PriceUpdate p -> {
                    PriceEntry current = prices.get(p.medicineId());
                    if (current == null || p.version() > current.version()) {
                        prices.put(p.medicineId(), new PriceEntry(p.priceMinor(), p.version()));
                    }
                }
            }
            updateCursor = update.version();
        }
    }

    // ---------------------------------------------------------------- restart

    /**
     * Rebuilds the node after a restart from what was stored: every operation in order, the
     * central updates received so far and the acknowledged position. The node must be new.
     */
    public void restore(List<Operation> operations, List<CentralUpdate> updates, long acknowledgedSequence) {
        if (!log.all().isEmpty()) {
            throw new IllegalStateException("Cannot restore into a node that already has operations");
        }
        for (Operation op : operations) {
            Batch batch = findOrCreateBatch(op.medicineId(), op.batchId(), op.batchNumber(), op.expiryDate());
            long delta = op.stockDelta();
            if (delta > 0) {
                batch.receive(delta);
            } else if (delta < 0) {
                batch.deduct(-delta);
            }
            log.append(op);
            clock.observe(op.lamport());
        }
        applyCentralUpdates(updates);
        log.acknowledge(acknowledgedSequence);
    }

    // ---------------------------------------------------------------- helpers

    private Medicine requireMedicine(String medicineId) {
        Medicine m = catalogue.get(medicineId);
        if (m == null) {
            throw new IllegalArgumentException("Unknown medicine " + medicineId);
        }
        return m;
    }

    private Batch requireBatch(String batchId) {
        Batch b = batches.get(batchId);
        if (b == null) {
            throw new IllegalArgumentException("Unknown batch " + batchId);
        }
        return b;
    }

    private Batch findOrCreateBatch(String medicineId, String batchId, String batchNumber, LocalDate expiry) {
        requireMedicine(medicineId);
        Batch existing = batches.get(batchId);
        if (existing != null) {
            if (!existing.getBatchNumber().equals(batchNumber) || !existing.getExpiryDate().equals(expiry)
                    || !existing.getMedicineId().equals(medicineId)) {
                throw new IllegalArgumentException("Batch " + batchId + " already exists with different details");
            }
            return existing;
        }
        Batch created = new Batch(batchId, medicineId, batchNumber, expiry, 0);
        if (recalledBatchIds.contains(batchId)) {
            created.recall();
        }
        batches.put(batchId, created);
        return created;
    }

    private Operation record(OperationType type, Batch batch, long quantity, long unitPrice, long priceVersion,
                             Instant now, String counterpart, PrescriptionRecord prescription) {
        long sequence = log.nextSequence();
        Operation op = new Operation(
                branchId + "-" + sequence, branchId, sequence, clock.tick(), type,
                batch.getMedicineId(), batch.getId(), batch.getBatchNumber(), batch.getExpiryDate(),
                quantity, unitPrice, priceVersion, now, counterpart, prescription);
        log.append(op);
        return op;
    }
}
