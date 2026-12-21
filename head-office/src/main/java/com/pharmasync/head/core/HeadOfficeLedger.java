package com.pharmasync.head.core;

import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.common.sync.SyncGateway;
import com.pharmasync.head.core.Reports.CountTask;
import com.pharmasync.head.core.Reports.ExpiredSaleFlag;
import com.pharmasync.head.core.Reports.PriceDifference;
import com.pharmasync.head.core.Reports.RecallReport;
import com.pharmasync.head.core.Reports.RecallSaleFlag;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Head office's side of synchronisation (FR4, FR5, FR7). It is idempotent: an operation is
 * applied once however many times it is sent. Stock per branch and batch is the sum of the
 * stock deltas of the operations received, so the result does not depend on arrival order.
 */
public final class HeadOfficeLedger implements SyncGateway {

    private static final class BranchCursor {
        private final Set<Long> received = new HashSet<>();
        private long contiguous = 0;

        void markReceived(long sequence) {
            received.add(sequence);
            while (received.contains(contiguous + 1)) {
                contiguous++;
            }
        }
    }

    /** What head office knows about a batch, taken from the operations it received. */
    public record BatchInfo(String medicineId, String batchNumber, LocalDate expiryDate) { }

    private final Map<String, BatchInfo> batchInfo = new HashMap<>();
    private final Set<String> seenOpIds = new HashSet<>();
    private final Map<String, BranchCursor> cursors = new HashMap<>();
    private final Map<String, Map<String, Long>> stock = new TreeMap<>();
    private final Map<OperationType, Long> operationCounts = new EnumMap<>(OperationType.class);
    private final Map<String, Long> transferOut = new HashMap<>();
    private final Map<String, Long> transferIn = new HashMap<>();
    private final List<CentralUpdate> updates = new ArrayList<>();
    private final Map<String, Instant> recalledAt = new HashMap<>();
    private final Map<String, List<CentralUpdate.PriceUpdate>> priceHistory = new HashMap<>();
    private final List<PriceDifference> priceDifferences = new ArrayList<>();
    private final List<RecallSaleFlag> recallSaleFlags = new ArrayList<>();
    private final List<ExpiredSaleFlag> expiredSaleFlags = new ArrayList<>();
    private final List<CountTask> countTasks = new ArrayList<>();
    private final Set<String> openCountTasks = new HashSet<>();
    private final List<Operation> prescriptionRegister = new ArrayList<>();
    private long duplicatesIgnored = 0;

    // ------------------------------------------------------------ branch to head office

    @Override
    public SyncAck receive(SyncBatch batch) {
        BranchCursor cursor = cursors.computeIfAbsent(batch.branchId(), k -> new BranchCursor());
        int accepted = 0;
        int duplicates = 0;
        Set<String> touched = new LinkedHashSet<>();
        for (Operation op : batch.operations()) {
            if (!op.branchId().equals(batch.branchId())) {
                throw new IllegalArgumentException("Operation " + op.opId() + " does not belong to " + batch.branchId());
            }
            if (!seenOpIds.add(op.opId())) {
                duplicates++;
                duplicatesIgnored++;
                continue;
            }
            apply(op);
            cursor.markReceived(op.sequence());
            accepted++;
            touched.add(op.batchId());
        }
        for (String batchId : touched) {
            checkNegativeStock(batch.branchId(), batchId);
        }
        return new SyncAck(batch.branchId(), cursor.contiguous, accepted, duplicates);
    }

    private void apply(Operation op) {
        stock.computeIfAbsent(op.batchId(), k -> new TreeMap<>()).merge(op.branchId(), op.stockDelta(), Long::sum);
        operationCounts.merge(op.type(), 1L, Long::sum);
        batchInfo.putIfAbsent(op.batchId(), new BatchInfo(op.medicineId(), op.batchNumber(), op.expiryDate()));

        switch (op.type()) {
            case TRANSFER_OUT -> transferOut.merge(op.batchId(), op.quantity(), Long::sum);
            case TRANSFER_IN -> transferIn.merge(op.batchId(), op.quantity(), Long::sum);
            case SALE -> checkSale(op);
            default -> { }
        }
        if (op.prescription() != null) {
            prescriptionRegister.add(op);
        }
    }

    private void checkSale(Operation op) {
        // Conflict rule: sale after a recall that the branch had not yet received is flagged.
        Instant recall = recalledAt.get(op.batchId());
        if (recall != null && !op.occurredAt().isBefore(recall)) {
            recallSaleFlags.add(new RecallSaleFlag(op.opId(), op.branchId(), op.batchId(), op.quantity(), op.occurredAt()));
        }
        // Safety check: no sale may be dated after the batch expiry.
        if (LocalDate.ofInstant(op.occurredAt(), ZoneOffset.UTC).isAfter(op.expiryDate())) {
            expiredSaleFlags.add(new ExpiredSaleFlag(op.opId(), op.branchId(), op.batchId(), op.quantity()));
        }
        // Conflict rule: sale at an old price stands; the difference is reported.
        Long centralPrice = centralPriceAt(op.medicineId(), op.occurredAt());
        if (centralPrice != null && centralPrice != op.unitPriceMinor()) {
            priceDifferences.add(new PriceDifference(op.opId(), op.branchId(), op.medicineId(),
                    op.unitPriceMinor(), centralPrice, op.quantity()));
        }
    }

    private void checkNegativeStock(String branchId, String batchId) {
        long current = stockOf(batchId, branchId);
        String key = branchId + "|" + batchId;
        if (current < 0 && openCountTasks.add(key)) {
            countTasks.add(new CountTask(branchId, batchId, current));
        }
    }

    private Long centralPriceAt(String medicineId, Instant when) {
        List<CentralUpdate.PriceUpdate> history = priceHistory.get(medicineId);
        if (history == null) {
            return null;
        }
        CentralUpdate.PriceUpdate best = null;
        for (CentralUpdate.PriceUpdate p : history) {
            if (!p.effectiveAt().isAfter(when) && (best == null || p.version() > best.version())) {
                best = p;
            }
        }
        return best == null ? null : best.priceMinor();
    }

    // ------------------------------------------------------------ head office to branches

    public CentralUpdate.RecallUpdate publishRecall(String batchId, Instant at) {
        var update = new CentralUpdate.RecallUpdate(nextVersion(), batchId, at);
        updates.add(update);
        recalledAt.putIfAbsent(batchId, at);
        return update;
    }

    public CentralUpdate.PriceUpdate publishPrice(String medicineId, long priceMinor, Instant effectiveAt) {
        var update = new CentralUpdate.PriceUpdate(nextVersion(), medicineId, priceMinor, effectiveAt);
        updates.add(update);
        priceHistory.computeIfAbsent(medicineId, k -> new ArrayList<>()).add(update);
        return update;
    }

    @Override
    public List<CentralUpdate> updatesSince(long version) {
        return updates.stream().filter(u -> u.version() > version).toList();
    }

    private long nextVersion() { return updates.size() + 1L; }

    // ------------------------------------------------------------ queries and reports

    public long stockOf(String batchId, String branchId) {
        return stock.getOrDefault(batchId, Map.of()).getOrDefault(branchId, 0L);
    }

    public long totalStock(String batchId) {
        return stock.getOrDefault(batchId, Map.of()).values().stream().mapToLong(Long::longValue).sum();
    }

    public long countOperations(OperationType type) {
        return operationCounts.getOrDefault(type, 0L);
    }

    public long operationsReceived() { return seenOpIds.size(); }

    public Optional<BatchInfo> batchInfo(String batchId) { return Optional.ofNullable(batchInfo.get(batchId)); }

    public boolean isRecalled(String batchId) { return recalledAt.containsKey(batchId); }

    /** Copy of stock per batch and branch, for dashboards. */
    public Map<String, Map<String, Long>> stockSnapshot() {
        Map<String, Map<String, Long>> copy = new TreeMap<>();
        stock.forEach((batchId, byBranch) -> copy.put(batchId, new TreeMap<>(byBranch)));
        return copy;
    }

    public Map<String, Long> contiguousSequences() {
        Map<String, Long> copy = new TreeMap<>();
        cursors.forEach((branch, cursor) -> copy.put(branch, cursor.contiguous));
        return copy;
    }

    public long duplicatesIgnored() { return duplicatesIgnored; }

    public long contiguousSequence(String branchId) {
        BranchCursor c = cursors.get(branchId);
        return c == null ? 0 : c.contiguous;
    }

    /** Units sent out minus units received for a batch; zero when every transfer is complete. */
    public long transferDifference(String batchId) {
        return transferOut.getOrDefault(batchId, 0L) - transferIn.getOrDefault(batchId, 0L);
    }

    public List<PriceDifference> priceDifferences() { return Collections.unmodifiableList(priceDifferences); }

    public List<RecallSaleFlag> recallSaleFlags() { return Collections.unmodifiableList(recallSaleFlags); }

    public List<ExpiredSaleFlag> expiredSaleFlags() { return Collections.unmodifiableList(expiredSaleFlags); }

    public List<CountTask> countTasks() { return Collections.unmodifiableList(countTasks); }

    public List<Operation> prescriptionRegister() { return Collections.unmodifiableList(prescriptionRegister); }

    public RecallReport recallReport(String batchId) {
        Instant at = recalledAt.get(batchId);
        if (at == null) {
            throw new IllegalArgumentException("Batch " + batchId + " has not been recalled");
        }
        long soldAfter = recallSaleFlags.stream()
                .filter(f -> f.batchId().equals(batchId))
                .mapToLong(RecallSaleFlag::quantity)
                .sum();
        return new RecallReport(batchId, at, new LinkedHashMap<>(stock.getOrDefault(batchId, Map.of())), soldAfter);
    }
}
