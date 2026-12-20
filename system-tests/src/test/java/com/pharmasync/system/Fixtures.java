package com.pharmasync.system;

import com.pharmasync.common.medicine.DosageForm;
import com.pharmasync.common.medicine.Medicine;
import com.pharmasync.common.pack.PackNode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

final class Fixtures {
    private Fixtures() { }

    static final LocalDate START = LocalDate.of(2026, 12, 1);

    static List<Medicine> catalogue() {
        PackNode pack = PackNode.boxStripTablet(10, 10);
        return List.of(
                new Medicine("m-para", "Paracetamol", "Napa", "500mg", DosageForm.TABLET, pack, false),
                new Medicine("m-amox", "Amoxicillin", "Moxacil", "250mg", DosageForm.CAPSULE, pack, true));
    }

    static Instant at(LocalDate day, int hour) {
        return day.atTime(hour, 0).toInstant(ZoneOffset.UTC);
    }
}
