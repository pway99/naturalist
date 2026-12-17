package com.naturalist.ecology.journal;

import java.time.ZoneId;

/** Constants the journal's api, core and console agree on. */
public final class JournalSettings {

    /** The time zone of the garden, which decides what date an instant falls on. */
    public static final String GARDEN_ZONE_ID = "America/Los_Angeles";

    /** The garden's time zone. */
    public static final ZoneId GARDEN = ZoneId.of(GARDEN_ZONE_ID);

    /**
     * The image-store space that held journal photos before they moved to the photo store. Nothing writes it now: the
     * photo migration reads the old files from it.
     */
    public static final String IMAGE_SPACE = "ecology";

    /**
     * The image-store space an identification request's photo waits in until its answer settles it; the request page
     * serves its tile from here to the request's owner.
     */
    public static final String PENDING_PHOTO_SPACE = "identification-pending";

    private JournalSettings() {
    }
}
