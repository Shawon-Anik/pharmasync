package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.head.core.HeadOfficeLedger;
import com.pharmasync.head.core.Reports;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** FR5: the three documented conflict rules produce deterministic, reported outcomes. */
class ConflictRulesTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);

    @Test
    void saleAtOldPriceStandsAndTheDifferenceIsReported() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode b = new BranchNode("BR1", Fixtures.catalogue());
        b.setInitialPrice("m-para", 500);
        b.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 100, Fixtures.at(DAY, 8));

        head.publishPrice("m-para", 600, Fixtures.at(DAY, 9));              // central change at 09:00
        b.sell("m-para", 2, Fixtures.at(DAY, 10), null);                    // branch is offline: still 500

        new SyncClient(50).sync(b, head, Link.alwaysUp());

        assertEquals(98L, head.stockOf("B-1", "BR1"));                      // the sale stands
        List<Reports.PriceDifference> diffs = head.priceDifferences();
        assertEquals(1, diffs.size());
        assertEquals(500L, diffs.get(0).soldPriceMinor());
        assertEquals(600L, diffs.get(0).centralPriceMinor());
        assertEquals(600L, b.priceOf("m-para"));                            // branch now has the new price
    }

    @Test
    void saleAfterAnOfflineRecallIsFlaggedInTheRecallReport() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode b = new BranchNode("BR1", Fixtures.catalogue());
        b.setInitialPrice("m-para", 500);
        b.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 100, Fixtures.at(DAY, 8));

        b.sell("m-para", 3, Fixtures.at(DAY, 9), null);                     // before the recall: fine
        head.publishRecall("B-1", Fixtures.at(DAY, 10));
        b.sell("m-para", 4, Fixtures.at(DAY, 11), null);                    // after the recall, branch offline

        new SyncClient(50).sync(b, head, Link.alwaysUp());

        assertEquals(1, head.recallSaleFlags().size());
        Reports.RecallReport report = head.recallReport("B-1");
        assertEquals(4L, report.unitsSoldAfterRecall());
        assertEquals(93L, report.onHandByBranch().get("BR1").longValue());
    }

    @Test
    void negativeStockAfterSyncCreatesACountTaskInsteadOfBeingHidden() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        Instant t = Fixtures.at(DAY, 9);
        // A branch whose log starts with a sale of stock that head office never saw arrive.
        Operation sale = new Operation("BR9-1", "BR9", 1, 1, OperationType.SALE, "m-para", "B-X", "LOT-X",
                DAY.plusDays(50), 5, 500, 0, t, null, null);
        head.receive(new com.pharmasync.common.sync.SyncBatch("BR9", List.of(sale)));

        assertEquals(-5L, head.stockOf("B-X", "BR9"));                      // not silently corrected
        assertEquals(1, head.countTasks().size());
        assertEquals("BR9", head.countTasks().get(0).branchId());
    }

    @Test
    void headOfficeFlagsAnySaleDatedAfterExpiry() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        Operation sale = new Operation("BR9-1", "BR9", 1, 1, OperationType.SALE, "m-para", "B-X", "LOT-X",
                DAY.minusDays(1), 1, 500, 0, Fixtures.at(DAY, 9), null, null);
        head.receive(new com.pharmasync.common.sync.SyncBatch("BR9", List.of(sale)));
        assertEquals(1, head.expiredSaleFlags().size());
    }

    @Test
    void duplicateAndOutOfOrderOperationsStillGiveTheSameStock() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode b = new BranchNode("BR1", Fixtures.catalogue());
        b.setInitialPrice("m-para", 500);
        b.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 100, Fixtures.at(DAY, 8));
        b.sell("m-para", 1, Fixtures.at(DAY, 9), null);
        b.sell("m-para", 2, Fixtures.at(DAY, 10), null);
        List<Operation> ops = b.log().all();

        // Send operation 3 first (a gap), then 1-2, then everything again.
        var ack1 = head.receive(new com.pharmasync.common.sync.SyncBatch("BR1", List.of(ops.get(2))));
        assertEquals(0L, ack1.contiguousSequence());                        // gap: 1 and 2 are missing
        var ack2 = head.receive(new com.pharmasync.common.sync.SyncBatch("BR1", List.of(ops.get(0), ops.get(1))));
        assertEquals(3L, ack2.contiguousSequence());
        head.receive(new com.pharmasync.common.sync.SyncBatch("BR1", ops));

        assertEquals(97L, head.stockOf("B-1", "BR1"));
        assertEquals(3L, head.duplicatesIgnored());
    }
}
