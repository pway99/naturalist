package com.naturalist.zone;

import com.naturalist.zone.subzone.SubZoneName;

import java.util.UUID;

/**
 * Hardcoded identifier constants for deterministic zone repository test authoring. Every entity type
 * defines two known identifiers and a {@code NotFound} scope holding a fictitious one that appears in no
 * catalog. The zone ids match the fixture JSON exactly and the zones the garden, soil, sensors and ecology
 * fixtures already hold: the back yard ({@code Backyard}) and the raised {@code Box 1}; the sub-zones are the
 * back yard's crop rows.
 */
public final class TestZoneIdentifiers {

    private TestZoneIdentifiers() {
    }

    public static final class Zone {

        private Zone() {
        }

        /** Fictitious identifier for the {@code ZoneInfo} scope — guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final ZoneId id = ZoneId.of(UUID.fromString("019b1beb-d902-7337-8ec9-b5342b8c8941"));
        }

        public static final class Backyard {
            public static final ZoneId id = ZoneId.of(UUID.fromString("019b1beb-d900-7886-8348-4914a9e51501"));
        }

        public static final class Box1 {
            public static final ZoneId id = ZoneId.of(UUID.fromString("019b1beb-d901-7ad3-b8dc-75b4353ceaf1"));
        }

        /** Delia's private pond. */
        public static final class DeliaPond {
            public static final ZoneId id = ZoneId.of(UUID.fromString("019b1beb-d903-7c4a-9f21-6b0e3d5a7c12"));
        }
    }

    /**
     * The gallery fixtures: three photos of the back yard (two taken the same day, the second added later) and one of
     * Box 1.
     */
    public static final class Photo {

        private Photo() {
        }

        /** Fictitious identifier for the {@code ZonePhoto} scope — guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final ZonePhotoId id = ZonePhotoId.of(UUID.fromString("019b1bec-0009-7000-8000-000000000009"));
        }

        /** The back yard in early April. */
        public static final class BackyardApril {
            public static final ZonePhotoId id = ZonePhotoId.of(UUID.fromString("019b1bec-0001-7000-8000-000000000001"));
        }

        /** The back yard in mid May, added first. */
        public static final class BackyardMayMorning {
            public static final ZonePhotoId id = ZonePhotoId.of(UUID.fromString("019b1bec-0002-7000-8000-000000000002"));
        }

        /** The back yard the same day in mid May, added later. */
        public static final class BackyardMayEvening {
            public static final ZonePhotoId id = ZonePhotoId.of(UUID.fromString("019b1bec-0003-7000-8000-000000000003"));
        }

        public static final class Box1May {
            public static final ZonePhotoId id = ZonePhotoId.of(UUID.fromString("019b1bec-0004-7000-8000-000000000004"));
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
