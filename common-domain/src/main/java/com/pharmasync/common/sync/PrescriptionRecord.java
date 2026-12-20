package com.pharmasync.common.sync;

import java.time.LocalDate;

/** FR8: details that must be recorded for every prescription-only sale. */
public record PrescriptionRecord(String prescriberRegistrationNumber,
                                 String patientName,
                                 LocalDate prescriptionDate) {
    public PrescriptionRecord {
        if (prescriberRegistrationNumber == null || prescriberRegistrationNumber.isBlank()) {
            throw new IllegalArgumentException("prescriber registration number is required");
        }
        if (patientName == null || patientName.isBlank()) {
            throw new IllegalArgumentException("patient name is required");
        }
        if (prescriptionDate == null) {
            throw new IllegalArgumentException("prescription date is required");
        }
    }
}
