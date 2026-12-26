package com.naturalist.identification;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

/**
 * The port-level refusal of a rank photo's move. A move to an EOL page can also be refused with
 * {@link IdentificationRefused}, for the page itself.
 */
public final class RankPhotoRefused extends RuntimeException {

    /**
     * Why the move was refused. Nothing is moved, no rank is created and nothing is cited, with one exception: a
     * {@link #SAME_RANK} found only once an EOL page has landed on the old rank comes after the page's catalogue
     * write and its citations.
     */
    public enum Reason {
        /**
         * The photo is on neither the old rank nor the new one, or the caller may not move it: a journal photo, or
         * another naturalist's. The two are not told apart.
         */
        NOT_FOUND,
        /** The target is the rank the photo is to be moved from. */
        SAME_RANK,
        /** The chosen organism is not in the catalogue. */
        NOT_CATALOGUED,
        /** The photo has a sighting, and nothing is said of the day it was seen. */
        DAY_MISSING,
        /** The sighting is said to be on a day that has not come yet. */
        DAY_TO_COME
    }

    private static final Observer observer = Observer.forClass(RankPhotoRefused.class);

    private final Reason reason;

    public RankPhotoRefused(Reason reason) {
        super("Rank photo move refused: " + named(reason));
        this.reason = reason;
    }

    /** The reason for the message, or words in its place: an exception's constructor never throws. */
    private static String named(Reason reason) {
        return observer.arguments("named", i -> i.notNull(reason, "reason"))
                .observe(Level.WARN)
                .whenValid(() -> reason.name())
                .otherwise(() -> "no reason given");
    }

    public Reason reason() {
        return reason;
    }
}
