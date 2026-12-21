package com.pharmasync.branch.service;

import com.pharmasync.common.medicine.DosageForm;
import com.pharmasync.common.medicine.Medicine;
import com.pharmasync.common.pack.PackNode;
import java.util.List;
import java.util.Map;

/** A small built-in catalogue so the branch can be tried without head-office catalogue sync. */
final class DemoCatalogue {
    private DemoCatalogue() { }

    static List<Medicine> medicines() {
        PackNode pack = PackNode.boxStripTablet(10, 10);
        return List.of(
                new Medicine("m-para", "Paracetamol", "Napa", "500mg", DosageForm.TABLET, pack, false),
                new Medicine("m-amox", "Amoxicillin", "Moxacil", "250mg", DosageForm.CAPSULE, pack, true));
    }

    /** Price per smallest unit in paisa. */
    static Map<String, Long> initialPrices() {
        return Map.of("m-para", 500L, "m-amox", 1200L);
    }
}
