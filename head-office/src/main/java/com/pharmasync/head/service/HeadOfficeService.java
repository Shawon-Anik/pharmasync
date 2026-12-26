package com.pharmasync.head.service;

import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.CentralUpdateDto;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.head.core.HeadOfficeLedger;
import com.pharmasync.head.core.Reports;
import com.pharmasync.head.store.LedgerStore;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Wraps the ledger with the database. On start-up the ledger is rebuilt: central updates first,
 * then the received operations, so recall and price reports come out the same as before.
 */
@Service
public class HeadOfficeService {

    public record StockRow(String batchId, String medicineId, String batchNumber, LocalDate expiry,
                           String branchId, long quantity, boolean recalled) { }

    public record BranchStatus(String branchId, long acknowledgedSequence) { }

    public record DashboardView(List<StockRow> stock, List<BranchStatus> branches,
                                List<Reports.RecallSaleFlag> recallSales,
                                List<Reports.PriceDifference> priceDifferences,
                                List<Reports.CountTask> countTasks,
                                List<Reports.ExpiredSaleFlag> expiredSales,
                                int prescriptionSales, long operationsReceived,
                                long duplicatesIgnored, long updatesPublished) { }

    private final HeadOfficeLedger ledger = new HeadOfficeLedger();
    private final LedgerStore store;

    public HeadOfficeService(LedgerStore store) {
        this.store = store;
        for (CentralUpdate update : store.loadUpdates()) {
            switch (update) {
                case CentralUpdate.RecallUpdate r -> ledger.publishRecall(r.batchId(), r.recalledAt());
                case CentralUpdate.PriceUpdate p -> ledger.publishPrice(p.medicineId(), p.priceMinor(), p.effectiveAt());
            }
        }
        Map<String, List<Operation>> byBranch = new LinkedHashMap<>();
        for (Operation op : store.loadOperations()) {
            byBranch.computeIfAbsent(op.branchId(), k -> new ArrayList<>()).add(op);
        }
        byBranch.forEach((branchId, ops) -> ledger.receive(new SyncBatch(branchId, ops)));
    }

    // ---------------------------------------------------------------- branch to head office

    public synchronized SyncAck receive(SyncBatch batch) {
        SyncAck ack = ledger.receive(batch);
        batch.operations().forEach(store::appendIgnoringDuplicates);
        return ack;
    }

    public synchronized List<CentralUpdateDto> updatesSince(long version) {
        return ledger.updatesSince(version).stream().map(CentralUpdateDto::from).toList();
    }

    // ---------------------------------------------------------------- head office actions

    public synchronized String publishRecall(String batchId) {
        if (ledger.batchInfo(batchId).isEmpty()) {
            throw new IllegalArgumentException("Unknown batch " + batchId + " (no branch has reported it yet)");
        }
        if (ledger.isRecalled(batchId)) {
            throw new IllegalArgumentException("Batch " + batchId + " is already recalled");
        }
        CentralUpdate update = ledger.publishRecall(batchId, now());
        store.appendUpdate(update);
        return "Recall published for batch " + batchId + ". Branches block it on their next sync.";
    }

    public synchronized String publishPrice(String medicineId, long priceMinor) {
        if (medicineId == null || medicineId.isBlank()) {
            throw new IllegalArgumentException("Medicine id is required");
        }
        if (priceMinor <= 0) {
            throw new IllegalArgumentException("Price must be positive");
        }
        CentralUpdate update = ledger.publishPrice(medicineId, priceMinor, now());
        store.appendUpdate(update);
        return "New price " + priceMinor + " paisa per unit published for " + medicineId;
    }

    // ---------------------------------------------------------------- dashboard

    public synchronized DashboardView snapshot() {
        List<StockRow> stock = new ArrayList<>();
        ledger.stockSnapshot().forEach((batchId, byBranch) -> {
            var info = ledger.batchInfo(batchId).orElse(null);
            byBranch.forEach((branchId, quantity) -> stock.add(new StockRow(
                    batchId,
                    info == null ? "?" : info.medicineId(),
                    info == null ? "?" : info.batchNumber(),
                    info == null ? null : info.expiryDate(),
                    branchId, quantity, ledger.isRecalled(batchId))));
        });
        List<BranchStatus> branches = new ArrayList<>();
        ledger.contiguousSequences().forEach((branchId, seq) -> branches.add(new BranchStatus(branchId, seq)));
        return new DashboardView(stock, branches, ledger.recallSaleFlags(), ledger.priceDifferences(),
                ledger.countTasks(), ledger.expiredSaleFlags(), ledger.prescriptionRegister().size(),
                ledger.operationsReceived(), ledger.duplicatesIgnored(), ledger.updatesSince(0).size());
    }

    /** FR7: one report per recalled batch. */
    public synchronized List<Reports.RecallReport> recallReports() {
        return ledger.stockSnapshot().keySet().stream()
                .filter(ledger::isRecalled)
                .sorted()
                .map(ledger::recallReport)
                .toList();
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
