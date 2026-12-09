package com.naturalist.authority.eol.hierarchy;

/** Asks where the DH is published whether a newer release than the live one exists, and keeps the answer. */
public interface EolReleaseCheckCommand {

    /**
     * Checks once and answers the new status. Never throws: a failed check answers {@code UNKNOWN} and keeps the
     * last good published release.
     */
    EolReleaseStatus check();
}
