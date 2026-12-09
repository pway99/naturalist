package com.naturalist.clades;

import java.util.UUID;

/**
 * Hardcoded clade names and reference ids for deterministic clades repository test authoring. Clades nest only by
 * their placement on EOL's tree, which the record does not hold as a parent name, so the clades stay flat; a clade's
 * references nest inside it.
 */
public class TestCladesIdentifiers {

    private TestCladesIdentifiers() {
    }

    public static class Clades {

        private Clades() {
        }

        public static class NotFound {
            public static final CladeName name = CladeName.of("unobtainium-oids");
            public static final CladeReferenceId reference =
                    CladeReferenceId.of(UUID.fromString("01a2573d-d600-7c1a-8d00-0000000000ff"));
        }

        /** A bookmark on EOL's Rosids (47107717), the upper boundary of Fabids and Malvids. */
        public static class Rosids {
            public static final CladeName name = CladeName.of("rosids");
        }

        /** A bookmark on EOL's Anthophila (95037). */
        public static class Anthophila {
            public static final CladeName name = CladeName.of("anthophila");
        }

        /** Between Rosids and Fabales, Fagales, Rosales: not in EOL's tree. */
        public static class Fabids {
            public static final CladeName name = CladeName.of("fabids");

            public static class References {
                /** Fabids recognised by APG IV. */
                public static final CladeReferenceId ApgIv =
                        CladeReferenceId.of(UUID.fromString("01a2573d-d600-7c1a-8d00-000000000001"));
            }
        }

        /** Between Rosids and Brassicales, Malvales, Sapindales: not in EOL's tree. */
        public static class Malvids {
            public static final CladeName name = CladeName.of("malvids");

            public static class References {
                /** Malvids recognised by APG IV. */
                public static final CladeReferenceId ApgIv =
                        CladeReferenceId.of(UUID.fromString("01a2573d-d600-7c1a-8d00-000000000002"));
            }
        }

        /** Between Drosophilidae and Drosophila: not in EOL's tree. */
        public static class Drosophilinae {
            public static final CladeName name = CladeName.of("drosophilinae");
        }

        /** Between Drosophila and its Sophophora subgenus: not in EOL's tree. */
        public static class Sophophora {
            public static final CladeName name = CladeName.of("sophophora");
        }

        /** Between Drosophila and D. funebris, beside Sophophora under the same upper node: not in EOL's tree. */
        public static class DrosophilaSensuStricto {
            public static final CladeName name = CladeName.of("drosophila-sensu-stricto");
        }
    }
}
