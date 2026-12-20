package com.pharmasync.common.medicine;

import com.pharmasync.common.pack.PackNode;

/**
 * Catalogue entry (FR1). Quantities are always stored in the smallest unit of the pack
 * hierarchy; {@link #toBaseUnits(String, long)} converts from any pack level.
 */
public record Medicine(
        String id,
        String genericName,
        String brand,
        String strength,
        DosageForm form,
        PackNode pack,
        boolean prescriptionOnly) {

    public Medicine {
        requireText(id, "id");
        requireText(genericName, "genericName");
        requireText(brand, "brand");
        requireText(strength, "strength");
        if (form == null) {
            throw new IllegalArgumentException("form must not be null");
        }
        if (pack == null) {
            throw new IllegalArgumentException("pack must not be null");
        }
    }

    /** Converts {@code count} units of the named pack level (box, strip...) to base units. */
    public long toBaseUnits(String levelName, long count) {
        if (count < 0) {
            throw new IllegalArgumentException("count must not be negative");
        }
        PackNode level = pack.find(levelName)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown pack level '" + levelName + "' for medicine " + id));
        return Math.multiplyExact(count, level.baseUnits());
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
