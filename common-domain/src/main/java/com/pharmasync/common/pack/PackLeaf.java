package com.pharmasync.common.pack;

import java.util.Optional;

/** The smallest sellable unit, for example one tablet. */
public record PackLeaf(String name) implements PackNode {

    public PackLeaf {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
    }

    @Override
    public long baseUnits() {
        return 1;
    }

    @Override
    public Optional<PackNode> find(String levelName) {
        return name.equals(levelName) ? Optional.of(this) : Optional.empty();
    }
}
