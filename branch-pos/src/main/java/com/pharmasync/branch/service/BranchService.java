package com.pharmasync.branch.service;

import com.pharmasync.branch.config.BranchProperties;
import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.BranchReports;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.branch.core.SyncResult;
import com.pharmasync.branch.store.OperationStore;
import com.pharmasync.branch.sync.HttpSyncGateway;
import com.pharmasync.common.batch.Batch;
import com.pharmasync.common.medicine.Medicine;
import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.PrescriptionRecord;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.common.sync.SyncGateway;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Glue between the web screen, the in-memory branch logic and the database.
 * Every operation is saved right after it is applied. Note: memory and database are not in
 * one transaction, so a database failure after a sale would leave memory ahead of the store;
 * a restart rebuilds from the store, which is the safe side.
 */
@Service
public class BranchService {

    public record BatchRow(String batchId, String medicine, String batchNumber, LocalDate expiry,
                           long quantity, String state, boolean sellable) { }

    public record OperationRow(long sequence, String type, String batchId, long quantity,
                               String price, Instant at, boolean sent) { }

    public record PriceRow(String medicine, String price) { }

    public record BranchView(String branchId, List<Medicine> medicines, List<BatchRow> batches,
                             List<OperationRow> recent, List<PriceRow> prices, long pending,
                             long acknowledged, long updateCursor, String lastSync) { }

    private final OperationStore store;
    private final HttpSyncGateway http;
    private final SyncClient syncClient = new SyncClient(200);
    private final BranchNode node;
    private final Map<String, Medicine> catalogue = new HashMap<>();
    private String lastSync = "Not synced yet";

    public BranchService(BranchProperties properties, OperationStore store, HttpSyncGateway http) {
        this.store = store;
        this.http = http;
        List<Medicine> medicines = DemoCatalogue.medicines();
        medicines.forEach(m -> catalogue.put(m.id(), m));
        this.node = new BranchNode(properties.id(), medicines);
        DemoCatalogue.initialPrices().forEach(node::setInitialPrice);
        node.restore(store.loadOperations(), store.loadUpdates(), store.loadAcknowledged());
        if (node.log().all().isEmpty()) {
            seedDemoStock();
        }
    }

    private void seedDemoStock() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant now = now();
        save(node.receiveStock("m-para", "B-P1", "P-2026-01", today.plusDays(400), 5000, now));
        save(node.receiveStock("m-para", "B-P2", "P-2026-02", today.plusDays(120), 3000, now));
        save(node.receiveStock("m-amox", "B-A1", "A-2026-01", today.plusDays(300), 2000, now));
    }

    // ---------------------------------------------------------------- actions

    public synchronized String sell(String medicineId, long quantity, String prescriber,
                                    String patient, LocalDate prescriptionDate) {
        PrescriptionRecord rx = null;
        if (prescriber != null && !prescriber.isBlank()) {
            rx = new PrescriptionRecord(prescriber, patient, prescriptionDate);
        }
        List<Operation> ops = node.sell(medicineId, quantity, now(), rx);
        ops.forEach(this::save);
        long total = ops.stream().mapToLong(o -> o.unitPriceMinor() * o.quantity()).sum();
        return "Sold " + quantity + " units of " + catalogue.get(medicineId).genericName()
                + ", total " + money(total);
    }

    public synchronized String receive(String medicineId, String batchId, String batchNumber,
                                       LocalDate expiry, long quantity) {
        save(node.receiveStock(medicineId, batchId, batchNumber, expiry, quantity, now()));
        return "Received " + quantity + " units into batch " + batchId;
    }

    public synchronized String count(String batchId, long counted) {
        Operation op = node.countStock(batchId, counted, now());
        if (op == null) {
            return "Count matches the system, nothing to adjust";
        }
        save(op);
        return "Stock of " + batchId + " adjusted by " + op.quantity();
    }

    public synchronized String returnSale(String batchId, long quantity) {
        long max = BranchReports.returnable(node.log().all(), batchId);
        if (quantity <= 0 || quantity > max) {
            throw new IllegalArgumentException("Return must be between 1 and " + max + " for batch " + batchId);
        }
        save(node.returnItem(batchId, quantity, now()));
        return "Returned " + quantity + " units to batch " + batchId;
    }

    public synchronized String transferOut(String batchId, long quantity, String toBranchId) {
        String to = toBranchId.trim();
        if (to.isEmpty() || to.equalsIgnoreCase(node.branchId())) {
            throw new IllegalArgumentException("Choose a different destination branch");
        }
        Batch batch = node.batch(batchId);
        if (batch == null || !batch.isSellableOn(LocalDate.now(ZoneOffset.UTC))) {
            throw new IllegalArgumentException("Batch " + batchId + " is unknown, empty, expired or blocked");
        }
        save(node.transferOut(batchId, quantity, to, now()));
        return "Dispatched " + quantity + " units of " + batchId + " to " + to;
    }

    public synchronized String transferIn(String medicineId, String batchId, String batchNumber,
                                          LocalDate expiry, long quantity, String fromBranchId) {
        save(node.transferIn(medicineId, batchId, batchNumber, expiry, quantity, fromBranchId.trim(), now()));
        return "Received transfer of " + quantity + " units of " + batchId + " from " + fromBranchId;
    }

    /** Pushes pending operations to head office and pulls recalls and price changes. */
    public synchronized String sync() {
        SyncGateway recording = new SyncGateway() {
            @Override
            public SyncAck receive(SyncBatch batch) {
                return http.receive(batch);
            }

            @Override
            public List<CentralUpdate> updatesSince(long version) {
                List<CentralUpdate> updates = http.updatesSince(version);
                store.saveUpdates(updates);
                return updates;
            }
        };
        SyncResult result = syncClient.sync(node, recording, Link.alwaysUp());
        store.saveAcknowledged(node.log().acknowledgedSequence());
        lastSync = result.completed()
                ? "Synced at " + now() + ": sent " + result.operationsSent() + " operations"
                : "Head office not reachable. " + node.log().pendingCount() + " operations still waiting";
        return lastSync;
    }

    // ---------------------------------------------------------------- screen data

    public synchronized BranchView snapshot() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        List<BatchRow> batches = node.batches().stream()
                .sorted(Comparator.comparing(Batch::getMedicineId).thenComparing(Batch::getExpiryDate))
                .map(b -> new BatchRow(b.getId(), nameOf(b.getMedicineId()), b.getBatchNumber(),
                        b.getExpiryDate(), b.getQuantityOnHand(), stateLabel(b, today), b.isSellableOn(today)))
                .toList();

        List<Operation> all = node.log().all();
        long acknowledged = node.log().acknowledgedSequence();
        List<OperationRow> recent = all.stream()
                .skip(Math.max(0, all.size() - 15))
                .map(o -> new OperationRow(o.sequence(), o.type().name(), o.batchId(), o.quantity(),
                        o.unitPriceMinor() == 0 ? "-" : money(o.unitPriceMinor()), o.occurredAt(),
                        o.sequence() <= acknowledged))
                .sorted(Comparator.comparingLong(OperationRow::sequence).reversed())
                .toList();

        List<PriceRow> prices = node.medicines().stream()
                .sorted(Comparator.comparing(Medicine::genericName))
                .map(m -> new PriceRow(m.genericName() + " " + m.strength(), money(node.priceOf(m.id())) + " per unit"))
                .toList();

        List<Medicine> medicines = node.medicines().stream()
                .sorted(Comparator.comparing(Medicine::genericName))
                .toList();
        return new BranchView(node.branchId(), medicines, batches, recent, prices,
                node.log().pendingCount(), acknowledged, node.updateCursor(), lastSync);
    }

    public record ExpiringRow(String batchId, String medicine, LocalDate expiry, long quantity) { }

    public record RegisterRow(Instant at, String medicine, String batchId, long quantity,
                              String prescriber, String patient, LocalDate prescriptionDate) { }

    public record ReorderRow(String medicine, long sold, long sellable, long suggested) { }

    public record ReportView(List<ExpiringRow> expiring, List<RegisterRow> register,
                             List<ReorderRow> reorder) { }

    /** Demo assumptions for FR9: one supplier lead time and one safety stock for all products. */
    private static final int LEAD_DAYS = 7;
    private static final long SAFETY_STOCK = 500;

    public synchronized ReportView reports() {
        Instant now = now();
        List<Operation> all = node.log().all();
        var expiring = BranchReports.expiringSoon(node.batches(), LocalDate.ofInstant(now, ZoneOffset.UTC))
                .stream()
                .map(b -> new ExpiringRow(b.getId(), nameOf(b.getMedicineId()), b.getExpiryDate(),
                        b.getQuantityOnHand()))
                .toList();
        var register = BranchReports.prescriptionRegister(all).stream()
                .map(o -> new RegisterRow(o.occurredAt(), nameOf(o.medicineId()), o.batchId(), o.quantity(),
                        o.prescription().prescriberRegistrationNumber(), o.prescription().patientName(),
                        o.prescription().prescriptionDate()))
                .toList();
        var reorder = node.medicines().stream()
                .sorted(Comparator.comparing(Medicine::genericName))
                .map(m -> {
                    long sold = BranchReports.soldSince(all, m.id(), now);
                    long sellable = BranchReports.sellableStock(node.batches(), m.id(), now);
                    return new ReorderRow(nameOf(m.id()), sold, sellable,
                            BranchReports.suggestedOrder(sold, sellable, LEAD_DAYS, SAFETY_STOCK));
                })
                .toList();
        return new ReportView(expiring, register, reorder);
    }

    // ---------------------------------------------------------------- helpers

    private void save(Operation op) {
        store.append(op);
    }

    private String nameOf(String medicineId) {
        Medicine m = catalogue.get(medicineId);
        return m == null ? medicineId : m.genericName() + " " + m.strength();
    }

    private static String stateLabel(Batch b, LocalDate today) {
        if (!b.getState().name().equals("RECALLED") && b.isExpiredOn(today)) {
            return "EXPIRED";
        }
        return b.getState().name();
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    private static String money(long minor) {
        return String.format(Locale.ROOT, "%.2f", minor / 100.0);
    }
}
