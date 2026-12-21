package com.pharmasync.common.sync;

import java.time.Instant;

/**
 * Flat form of a central update for JSON, so no type information is needed on the wire.
 * type is RECALL or PRICE; fields that do not apply to a type are null or zero.
 */
public record CentralUpdateDto(long version, String type, String batchId, String medicineId,
                               long priceMinor, Instant at) {

    public static CentralUpdateDto from(CentralUpdate update) {
        return switch (update) {
            case CentralUpdate.RecallUpdate r ->
                    new CentralUpdateDto(r.version(), "RECALL", r.batchId(), null, 0, r.recalledAt());
            case CentralUpdate.PriceUpdate p ->
                    new CentralUpdateDto(p.version(), "PRICE", null, p.medicineId(), p.priceMinor(), p.effectiveAt());
        };
    }

    public CentralUpdate toUpdate() {
        return switch (type) {
            case "RECALL" -> new CentralUpdate.RecallUpdate(version, batchId, at);
            case "PRICE" -> new CentralUpdate.PriceUpdate(version, medicineId, priceMinor, at);
            default -> throw new IllegalArgumentException("Unknown update type " + type);
        };
    }
}
