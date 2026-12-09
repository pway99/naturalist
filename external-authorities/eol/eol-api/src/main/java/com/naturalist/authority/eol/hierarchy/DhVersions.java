package com.naturalist.authority.eol.hierarchy;

import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DH version numbers as Zenodo titles carry them ({@code EOL Dynamic Hierarchy version 3.2}): read out of a title,
 * and compared numerically segment by segment, so {@code 3.10} is above {@code 3.2}.
 */
final class DhVersions {

    private static final Observer observer = Observer.forClass(DhVersions.class);
    private static final Pattern IN_TITLE = Pattern.compile("version (\\d+(?:\\.\\d+)*)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSION = Pattern.compile("\\d+(?:\\.\\d+)*");

    private DhVersions() {
    }

    /**
     * The version a title names after the word {@code version}; null when it names none, or for a null title. It
     * observes nothing: {@code PublishedRelease.of} hands its result on as given (C1), and the record's own
     * {@code invariants()} must not count on the producer's behalf.
     */
    static @Nullable String versionIn(@Nullable String title) {
        if (title == null) {
            return null;
        }
        Matcher matcher = IN_TITLE.matcher(title);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** True when {@code version} is dot-separated numbers, the only form {@link #compare} takes. */
    static boolean isVersion(@Nullable String version) {
        return version != null && VERSION.matcher(version).matches();
    }

    /** Negative, zero or positive as {@code a} is below, equal to or above {@code b}; a missing segment counts as 0. */
    static int compare(String a, String b) {
        observer.arguments("compare", i -> i
                .isTrue(isVersion(a), "a")
                .isTrue(isVersion(b), "b"))
                .throwWhenInvalid();
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int segment = 0; segment < Math.max(left.length, right.length); segment++) {
            int order = segmentOf(left, segment).compareTo(segmentOf(right, segment));
            if (order != 0) {
                return order;
            }
        }
        return 0;
    }

    private static BigInteger segmentOf(String[] segments, int segment) {
        return segment < segments.length ? new BigInteger(segments[segment]) : BigInteger.ZERO;
    }
}
