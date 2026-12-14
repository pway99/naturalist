package com.naturalist.ecology.log;

import java.time.ZoneId;

/** Constants the log's api, core and console agree on. */
public final class LogSettings {

    /** The time zone of the garden, which decides what date an instant falls on. */
    public static final String GARDEN_ZONE_ID = "America/Los_Angeles";

    /** The garden's time zone. */
    public static final ZoneId GARDEN = ZoneId.of(GARDEN_ZONE_ID);

    /** The image-store space holding ecology photos. */
    public static final String IMAGE_SPACE = "ecology";

    private LogSettings() {
    }
}
