package com.pharmasync.head.store;

import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.common.sync.PrescriptionRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Repository for head office. It keeps every received operation and every central update, and
 * the ledger is rebuilt from them at start-up. The same tables will move to PostgreSQL later.
 */
@Repository
public class LedgerStore {

    private final JdbcTemplate jdbc;

    public LedgerStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Saves an operation; one that is already stored is silently skipped (idempotent). */
    public void appendIgnoringDuplicates(Operation op) {
        PrescriptionRecord rx = op.prescription();
        try {
            jdbc.update("""
                    INSERT INTO received_operation (op_id, branch_id, seq_no, lamport, type, medicine_id, batch_id,
                      batch_number, expiry_date, quantity, unit_price_minor, price_version, occurred_at_ms,
                      counterpart_branch_id, rx_prescriber, rx_patient, rx_date)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    op.opId(), op.branchId(), op.sequence(), op.lamport(), op.type().name(), op.medicineId(),
                    op.batchId(), op.batchNumber(), op.expiryDate(), op.quantity(), op.unitPriceMinor(),
                    op.priceVersion(), op.occurredAt().toEpochMilli(), op.counterpartBranchId(),
                    rx == null ? null : rx.prescriberRegistrationNumber(),
                    rx == null ? null : rx.patientName(),
                    rx == null ? null : rx.prescriptionDate());
        } catch (DuplicateKeyException e) {
            // already stored, nothing to do
        }
    }

    public List<Operation> loadOperations() {
        return jdbc.query("SELECT * FROM received_operation ORDER BY branch_id, seq_no", (rs, rowNum) -> {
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

    public void appendUpdate(CentralUpdate update) {
        switch (update) {
            case CentralUpdate.RecallUpdate r -> jdbc.update(
                    "INSERT INTO central_update (version, type, batch_id, medicine_id, price_minor, at_ms) VALUES (?, ?, ?, ?, ?, ?)",
                    r.version(), "RECALL", r.batchId(), null, 0L, r.recalledAt().toEpochMilli());
            case CentralUpdate.PriceUpdate p -> jdbc.update(
                    "INSERT INTO central_update (version, type, batch_id, medicine_id, price_minor, at_ms) VALUES (?, ?, ?, ?, ?, ?)",
                    p.version(), "PRICE", null, p.medicineId(), p.priceMinor(), p.effectiveAt().toEpochMilli());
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
}
