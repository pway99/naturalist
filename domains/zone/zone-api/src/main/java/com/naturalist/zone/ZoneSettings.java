package com.naturalist.zone;

/** Constants the zone's api, core and console agree on. */
public final class ZoneSettings {

    /**
     * The image-store space that held zone photos before they moved to the photo store. Nothing writes it now: the
     * photo migration reads the old files from it.
     */
    public static final String IMAGE_SPACE = "zone";

    private ZoneSettings() {
    }
}
