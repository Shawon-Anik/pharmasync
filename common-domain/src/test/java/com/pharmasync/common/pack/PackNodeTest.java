package com.pharmasync.common.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.common.medicine.DosageForm;
import com.pharmasync.common.medicine.Medicine;
import org.junit.jupiter.api.Test;

class PackNodeTest {

    private final PackNode pack = PackNode.boxStripTablet(10, 10);

    @Test
    void boxHoldsOneHundredTablets() {
        assertEquals(100, pack.baseUnits());
    }

    @Test
    void findsEveryLevel() {
        assertTrue(pack.find("box").isPresent());
        assertTrue(pack.find("strip").isPresent());
        assertTrue(pack.find("tablet").isPresent());
        assertTrue(pack.find("bottle").isEmpty());
    }

    @Test
    void medicineConvertsPackLevelsToTablets() {
        Medicine m = new Medicine("m1", "Paracetamol", "Napa", "500mg",
                DosageForm.TABLET, pack, false);
        assertEquals(300, m.toBaseUnits("box", 3));
        assertEquals(30, m.toBaseUnits("strip", 3));
        assertEquals(3, m.toBaseUnits("tablet", 3));
    }

    @Test
    void unknownLevelIsRejected() {
        Medicine m = new Medicine("m1", "Paracetamol", "Napa", "500mg",
                DosageForm.TABLET, pack, false);
        assertThrows(IllegalArgumentException.class, () -> m.toBaseUnits("bottle", 1));
    }
}
