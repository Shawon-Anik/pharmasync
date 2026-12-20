package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.SaleRejectedException;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.PrescriptionRecord;
import com.pharmasync.head.core.HeadOfficeLedger;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** QA4: no expired sale, no sale of a recalled batch after sync, no prescription sale without a record. */
class SafetyTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);
    private final Instant noon = Fixtures.at(DAY, 12);

    private BranchNode branch() {
        BranchNode b = new BranchNode("BR1", Fixtures.catalogue());
        b.setInitialPrice("m-para", 500);
        b.setInitialPrice("m-amox", 1200);
        return b;
    }

    @Test
    void expiredBatchIsNeverSold() {
        BranchNode b = branch();
        b.receiveStock("m-para", "B-OLD", "LOT-OLD", DAY.minusDays(1), 100, Fixtures.at(DAY.minusDays(30), 9));
        SaleRejectedException e = assertThrows(SaleRejectedException.class, () -> b.sell("m-para", 1, noon, null));
        assertTrue(e.getMessage().contains("0 sellable"));
    }

    @Test
    void saleSkipsExpiredStockAndUsesTheNextBatch() {
        BranchNode b = branch();
        b.receiveStock("m-para", "B-OLD", "LOT-OLD", DAY.minusDays(1), 100, Fixtures.at(DAY.minusDays(30), 9));
        b.receiveStock("m-para", "B-NEW", "LOT-NEW", DAY.plusDays(200), 100, Fixtures.at(DAY.minusDays(10), 9));
        List<Operation> ops = b.sell("m-para", 10, noon, null);
        assertEquals(1, ops.size());
        assertEquals("B-NEW", ops.get(0).batchId());
    }

    @Test
    void recalledBatchIsBlockedOnceTheBranchHasSyncedTheRecall() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode b = branch();
        b.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 100, Fixtures.at(DAY, 8));
        b.receiveStock("m-para", "B-2", "LOT-2", DAY.plusDays(300), 100, Fixtures.at(DAY, 8));

        head.publishRecall("B-1", Fixtures.at(DAY, 10));
        // Offline: the branch does not know yet, so it still sells the earliest-expiring batch B-1.
        List<Operation> beforeSync = b.sell("m-para", 5, noon, null);
        assertEquals("B-1", beforeSync.get(0).batchId());

        new SyncClient(100).sync(b, head, Link.alwaysUp());

        List<Operation> afterSync = b.sell("m-para", 5, noon.plusSeconds(60), null);
        assertEquals("B-2", afterSync.get(0).batchId());
        assertEquals("RECALLED", b.batch("B-1").getState().name());
    }

    @Test
    void prescriptionOnlySaleNeedsARecordAndAppearsInTheRegister() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode b = branch();
        b.receiveStock("m-amox", "B-A", "LOT-A", DAY.plusDays(100), 50, Fixtures.at(DAY, 8));

        assertThrows(SaleRejectedException.class, () -> b.sell("m-amox", 1, noon, null));
        assertThrows(IllegalArgumentException.class, () -> new PrescriptionRecord("", "Rahim", DAY));

        PrescriptionRecord rx = new PrescriptionRecord("BMDC-A-12345", "Rahim Uddin", DAY.minusDays(1));
        b.sell("m-amox", 2, noon, rx);
        new SyncClient(100).sync(b, head, Link.alwaysUp());

        assertEquals(1, head.prescriptionRegister().size());
        assertEquals("BMDC-A-12345", head.prescriptionRegister().get(0).prescription().prescriberRegistrationNumber());
    }

    @Test
    void salesAreRejectedWhenStockIsInsufficient() {
        BranchNode b = branch();
        b.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 5, Fixtures.at(DAY, 8));
        assertThrows(SaleRejectedException.class, () -> b.sell("m-para", 6, noon, null));
        assertEquals(5, b.onHand("B-1"));      // a rejected sale changes nothing
    }
}
