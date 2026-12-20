package com.pharmasync.common.pack;

import java.util.Optional;

/**
 * Composite pattern: a pack level (box, strip, tablet) is either a leaf (the smallest
 * sellable unit) or a composite that holds a number of the next level down.
 * Serves FR1 (pack hierarchy with unit conversion).
 */
public sealed interface PackNode permits PackLeaf, PackComposite {

    String name();

    /** How many smallest units (for example tablets) this level contains. */
    long baseUnits();

    /** Finds a level by name in this node or below it. */
    Optional<PackNode> find(String levelName);

    /** Convenience factory: box contains strips, strip contains tablets. */
    static PackNode boxStripTablet(int stripsPerBox, int tabletsPerStrip) {
        return new PackComposite("box", stripsPerBox,
                new PackComposite("strip", tabletsPerStrip,
                        new PackLeaf("tablet")));
    }
}
