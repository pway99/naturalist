package com.naturalist.sensors;

import java.util.UUID;

/**
 * Hardcoded {@code EntityName} / {@code EntityId} constants for deterministic sensors repository test
 * authoring. Names and ids match the synthetic fixture JSON exactly. {@code Sensors} are the two probes;
 * {@code Readings} are two known readings, the {@code backyard} 29.3 C peak and one {@code box-1} reading.
 */
public final class TestSensorsIdentifiers {

    private TestSensorsIdentifiers() {
    }

    public static final class Sensors {

        private Sensors() {
        }

        /** Fictitious identifier, guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final SensorName name = SensorName.of("unobtainium-probe");
        }

        /** The WH52 in {@code backyard}, at 10 inches. */
        public static final class BackyardEc {
            public static final SensorName name = SensorName.of("backyard-ec");
        }

        /** The WH51 in {@code box-1}. */
        public static final class Box1Shallow {
            public static final SensorName name = SensorName.of("box1-shallow");
        }
    }

    public static final class Readings {

        private Readings() {
        }

        /** Fictitious identifier, guaranteed absent from any catalog. */
        public static final class NotFound {
            public static final SensorReadingId id =
                    SensorReadingId.of(UUID.fromString("0267a000-ffff-7000-8000-5e500000ffff"));
        }

        /** The {@code backyard} reading of 2026-04-06T20:00Z (13:00 PDT): the 29.3 C (84.8 F) peak. */
        public static final class BackyardPeak {
            public static final SensorReadingId id =
                    SensorReadingId.of(UUID.fromString("0267a000-001e-7000-8000-5e500000001e"));
        }

        /** The first {@code box-1} reading, 2026-04-02T00:00Z (17:00 PDT on 1 April). */
        public static final class Box1First {
            public static final SensorReadingId id =
                    SensorReadingId.of(UUID.fromString("0267a000-0037-7000-8000-5e5000000037"));
        }
    }
}
