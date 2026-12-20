package com.pharmasync.common.batch;

/**
 * State pattern for the batch life cycle (FR2, FR7): active, quarantined, recalled, expired.
 * Each transition returns the next state or throws IllegalStateException if it is not allowed.
 */
public interface BatchState {

    String name();

    /** Only the active state allows sales. */
    boolean allowsSale();

    BatchState recall();

    BatchState quarantine();

    BatchState release();

    BatchState expire();
}
