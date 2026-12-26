package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pharmasync.branch.core.BranchReports;
import com.pharmasync.common.batch.Batch;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class BranchReportsTest {

    @Test
    void expiryReportIncludesDay90ButNotDay91OrExpired() {
        LocalDate today = LocalDate.of(2026, 12, 26);
        List<Batch> batches = List.of(
                new Batch("in", "m", "1", today.plusDays(90), 10),
                new Batch("later", "m", "2", today.plusDays(91), 10),
                new Batch("expired", "m", "3", today.minusDays(1), 10));
        assertEquals(List.of("in"),
                BranchReports.expiringSoon(batches, today).stream().map(Batch::getId).toList());
    }

    @Test
    void reorderCoversLeadTimeDemandPlusSafetyStock() {
        assertEquals(570, BranchReports.suggestedOrder(300, 0, 7, 500));
        assertEquals(0, BranchReports.suggestedOrder(300, 5000, 7, 500));
    }
}
