package com.naturalist.vision;

import com.naturalist.authority.eol.EolPageId;

/**
 * The organisms {@link VisionServiceMock} can identify, each by its EOL page and the target words that ask for it. The
 * pages are those of EOL's mock hierarchy and the organism catalogues.
 */
public class TestVisionIdentifiers {

    private TestVisionIdentifiers() {
    }

    /** Misumena vatia, which the model wrongly calls an insect: EOL places it in Arachnida. */
    public static class CrabSpider {
        public static final EolPageId page = EolPageId.of("1253632");
        public static final String target = "the white spider on the goldenrod";
    }

    /** Apis mellifera, which the insects catalogue holds. */
    public static class HoneyBee {
        public static final EolPageId page = EolPageId.of("1045608");
        public static final String target = "the bee on the lavender";
    }

    /** Danaus plexippus. */
    public static class Monarch {
        public static final EolPageId page = EolPageId.of("2682739");
        public static final String target = "the orange butterfly on the milkweed";
    }

    /** Quercus agrifolia, which the plants catalogue does not hold. */
    public static class CoastLiveOak {
        public static final EolPageId page = EolPageId.of("1151806");
        public static final String target = "the oak behind the geranium bed";
    }

    /** No catalogued sighting has this page or these words. */
    public static class NotFound {
        public static final EolPageId page = EolPageId.of("999999999");
        public static final String target = "the unicorn by the pond";
    }
}
