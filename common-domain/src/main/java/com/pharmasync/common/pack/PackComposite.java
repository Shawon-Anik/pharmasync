package com.pharmasync.common.pack;

import java.util.Optional;

/** A pack level that holds {@code count} units of the next level down. */
public record PackComposite(String name, int count, PackNode child) implements PackNode {

    public PackComposite {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (count <= 0) {
            throw new IllegalArgumentException("count must be positive");
        }
        if (child == null) {
            throw new IllegalArgumentException("child must not be null");
        }
    }

    @Override
    public long baseUnits() {
        return Math.multiplyExact((long) count, child.baseUnits());
    }

    @Override
    public Optional<PackNode> find(String levelName) {
        if (name.equals(levelName)) {
            return Optional.of(this);
        }
        return child.find(levelName);
    }
}
