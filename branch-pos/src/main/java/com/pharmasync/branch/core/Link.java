package com.pharmasync.branch.core;

/** Models the network between branch and head office so failures can be simulated in tests. */
public interface Link {

    /** Called before a request is sent. Throw LinkDownException if the link is down. */
    default void beforeSend() { }

    /** Called after head office handled a request, before the answer reaches the branch. */
    default void afterReceive() { }

    static Link alwaysUp() {
        return new Link() { };
    }
}
