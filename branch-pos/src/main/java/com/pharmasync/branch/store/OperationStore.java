package com.pharmasync.branch.store;

import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.common.sync.PrescriptionRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository for the branch's embedded database (ADR-3). The operation log is the source of
 * truth: stock is rebuilt from it at start-up, so nothing else needs to be stored.
 */
@Repository
public class OperationStore {

    private final JdbcTemplate jdbc;

    public OperationStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void append(Operation op) {
        PrescriptionRecord rx = op.prescription();
        jdbc.update("""
                INSERT INTO operation_log (seq_no, op_id, branch_id, lamport, type, medicine_id, batch_id,
                  batch_number, expiry_date, quantity, unit_price_minor, price_version, occurred_at_ms,
                  counterpart_branch_id, rx_prescriber, rx_patient, rx_date)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                op.sequence(), op.opId(), op.branchId(), op.lamport(), op.type().name(), op.medicineId(),
                op.batchId(), op.batchNumber(), op.expiryDate(), op.quantity(), op.unitPriceMinor(),
                op.priceVersion(), op.occurredAt().toEpochMilli(), op.counterpartBranchId(),
                rx == null ? null : rx.prescriberRegistrationNumber(),
                rx == null ? null : rx.patientName(),
                rx == null ? null : rx.prescriptionDate());
    }

    public List<Operation> loadOperations() {
        return jdbc.query("SELECT * FROM operation_log ORDER BY seq_no", (rs, rowNum) -> {
            String prescriber = rs.getString("rx_prescriber");
            PrescriptionRecord rx = prescriber == null ? null : new PrescriptionRecord(
                    prescriber, rs.getString("rx_patient"), rs.getObject("rx_date", LocalDate.class));
            return new Operation(
                    rs.getString("op_id"), rs.getString("branch_id"), rs.getLong("seq_no"), rs.getLong("lamport"),
                    OperationType.valueOf(rs.getString("type")), rs.getString("medicine_id"),
                    rs.getString("batch_id"), rs.getString("batch_number"),
                    rs.getObject("expiry_date", LocalDate.class), rs.getLong("quantity"),
                    rs.getLong("unit_price_minor"), rs.getLong("price_version"),
                    Instant.ofEpochMilli(rs.getLong("occurred_at_ms")),
                    rs.getString("counterpart_branch_id"), rx);
        });
    }

    public void saveUpdates(List<CentralUpdate> updates) {
        for (CentralUpdate update : updates) {
            Integer existing = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM central_update WHERE version = ?", Integer.class, update.version());
            if (existing != null && existing > 0) {
                continue;
            }
            switch (update) {
                case CentralUpdate.RecallUpdate r -> jdbc.update(
                        "INSERT INTO central_update (version, type, batch_id, medicine_id, price_minor, at_ms) VALUES (?, ?, ?, ?, ?, ?)",
                        r.version(), "RECALL", r.batchId(), null, 0L, r.recalledAt().toEpochMilli());
                case CentralUpdate.PriceUpdate p -> jdbc.update(
                        "INSERT INTO central_update (version, type, batch_id, medicine_id, price_minor, at_ms) VALUES (?, ?, ?, ?, ?, ?)",
                        p.version(), "PRICE", null, p.medicineId(), p.priceMinor(), p.effectiveAt().toEpochMilli());
            }
        }
    }

    public List<CentralUpdate> loadUpdates() {
        return jdbc.query("SELECT * FROM central_update ORDER BY version", (rs, rowNum) -> {
            long version = rs.getLong("version");
            Instant at = Instant.ofEpochMilli(rs.getLong("at_ms"));
            if ("RECALL".equals(rs.getString("type"))) {
                return (CentralUpdate) new CentralUpdate.RecallUpdate(version, rs.getString("batch_id"), at);
            }
            return (CentralUpdate) new CentralUpdate.PriceUpdate(
                    version, rs.getString("medicine_id"), rs.getLong("price_minor"), at);
        });
    }

    public void saveAcknowledged(long sequence) {
        int changed = jdbc.update("UPDATE sync_state SET acknowledged_sequence = ? WHERE id = 1", sequence);
        if (changed == 0) {
            jdbc.update("INSERT INTO sync_state (id, acknowledged_sequence) VALUES (1, ?)", sequence);
        }
    }

    public long loadAcknowledged() {
        List<Long> rows = jdbc.query("SELECT acknowledged_sequence FROM sync_state WHERE id = 1",
                (rs, rowNum) -> rs.getLong(1));
        return rows.isEmpty() ? 0L : rows.get(0);
    }
}
