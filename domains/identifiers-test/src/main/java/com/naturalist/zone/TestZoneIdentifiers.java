package com.naturalist.zone;

import com.naturalist.zone.subzone.SubZoneName;

/**
 * Hardcoded EntityName constants for deterministic zone repository test authoring. Every entity type
 * defines two known names and a {@code NotFound} scope holding a fictitious name that appears in no
 * catalog. The names match the fixture JSON exactly and the zones the garden and soil fixtures already
 * name: {@code backyard} and {@code box-1}, and the back yard's crop rows.
 */
public final class TestZoneIdentifiers {

    private TestZoneIdentifiers() {
    }

    public static final class Zone {

        private Zone() {
        }

        /** Fictitious identifier for the {@code ZoneInfo} scope — guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final ZoneName name = ZoneName.of("unobtainium-bed");
        }

        public static final class Backyard {
            public static final ZoneName name = ZoneName.of("backyard");
        }

        public static final class Box1 {
            public static final ZoneName name = ZoneName.of("box-1");
        }
    }

    public static final class SubZone {

        private SubZone() {
        }

        /** Fictitious identifier for the {@code SubZone} scope — guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final SubZoneName name = SubZoneName.of("unobtainium-row");
        }

        public static final class BackyardNorth {
            public static final SubZoneName name = SubZoneName.of("backyard-north");
        }

        public static final class BackyardSouth {
            public static final SubZoneName name = SubZoneName.of("backyard-south");
        }
    }
}
